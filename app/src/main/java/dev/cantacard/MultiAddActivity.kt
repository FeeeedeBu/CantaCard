package dev.cantacard

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import dev.cantacard.barcode.BarcodeDecoder
import dev.cantacard.barcode.FoundCode
import dev.cantacard.barcode.ScannedCode
import dev.cantacard.data.CardQuery
import dev.cantacard.data.CodeFormat
import dev.cantacard.data.SharedCard
import dev.cantacard.image.Bitmaps
import dev.cantacard.ui.CantaCardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Più tessere da una sola foto (scelta dalla galleria da «Aggiungi», o condivisa da un'altra app):
 * cerca tutti i codici e apre il modulo di aggiunta per uno alla volta, già compilato, con il pezzo
 * di foto attorno al codice per capire di quale tessera si tratta (scelta dell'utente del
 * 17/12/2026). I codici già tra le tessere si saltano. Chiudendo un modulo senza salvare si chiede
 * se passare alla tessera successiva o smettere.
 */
class MultiAddActivity : ComponentActivity() {

    /** Codici ancora da proporre (già senza doppioni) e posizione attuale. */
    private var items: ArrayList<Item>? = null
    private var index = 0
    private var added = 0
    private var skippedExisting = 0

    private var askNext by mutableStateOf(false)
    private var searching by mutableStateOf(true)

    private val editLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) {
            added++
            next()
        } else if (index + 1 < (items?.size ?: 0)) {
            askNext = true
        } else {
            finishAll()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            @Suppress("DEPRECATION")
            items = savedInstanceState.getParcelableArrayList<Bundle>(STATE_ITEMS)?.mapTo(ArrayList(), Item::from)
            index = savedInstanceState.getInt(STATE_INDEX)
            added = savedInstanceState.getInt(STATE_ADDED)
            askNext = savedInstanceState.getBoolean(STATE_ASK)
            searching = items == null
        }

        setContent {
            CantaCardTheme {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                ) {
                    if (searching) Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.padding(32.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.multi_searching),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (askNext) {
                    val total = items?.size ?: 0
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text(stringResource(R.string.multi_skipped_title, index + 1, total)) },
                        text = { Text(stringResource(R.string.multi_skipped_text)) },
                        confirmButton = {
                            TextButton(onClick = {
                                askNext = false
                                next()
                            }) { Text(stringResource(R.string.multi_next)) }
                        },
                        dismissButton = {
                            TextButton(onClick = {
                                askNext = false
                                finishAll()
                            }) { Text(stringResource(R.string.multi_stop)) }
                        },
                    )
                }
            }
        }

        if (items == null) lifecycleScope.launch { start() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        items?.let { list -> outState.putParcelableArrayList(STATE_ITEMS, list.mapTo(ArrayList()) { it.toBundle() }) }
        outState.putInt(STATE_INDEX, index)
        outState.putInt(STATE_ADDED, added)
        outState.putBoolean(STATE_ASK, askNext)
    }

    private suspend fun start() {
        val found: List<Item>? = intent.getStringArrayExtra(EXTRA_TEXTS)?.let { texts ->
            val formats = intent.getStringArrayExtra(EXTRA_FORMATS).orEmpty()
            val crops = intent.getStringArrayExtra(EXTRA_CROPS).orEmpty()
            texts.indices.mapNotNull { i ->
                val format = CodeFormat.fromName(formats.getOrNull(i)) ?: return@mapNotNull null
                Item(texts[i], format, crops.getOrNull(i)?.takeIf { it.isNotEmpty() })
            }
        } ?: intent.data?.let { uri ->
            withContext(Dispatchers.Default) { read(this@MultiAddActivity, uri) }
        }
        if (found == null) {
            Toast.makeText(this, R.string.photo_error, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        // Il QR di tessere condivise vale da solo, anche con altri codici attorno: non è il numero di una tessera.
        val shared = found.firstOrNull { it.format == CodeFormat.QR_CODE && SharedCard.parseAll(it.text) != null }
        if (shared != null) {
            cacheDir(this).deleteRecursively()
            OpenLinkActivity.openShared(this, shared.text)
            finish()
            return
        }
        // Codici già tra le tessere (qualsiasi negozio): sono le stesse tessere, si saltano.
        val cards = app.cards.cards.filterNotNull().first()
        val existing = cards.mapTo(HashSet()) { key(it.number, it.format) }
        val fresh = found.filter { key(it.text, it.format) !in existing }
        skippedExisting = found.size - fresh.size
        when {
            found.isEmpty() -> {
                Toast.makeText(this, R.string.multi_none, Toast.LENGTH_LONG).show()
                finish()
            }
            fresh.isEmpty() -> {
                Toast.makeText(this, R.string.multi_all_existing, Toast.LENGTH_LONG).show()
                cacheDir(this).deleteRecursively()
                finish()
            }
            else -> {
                if (skippedExisting > 0) {
                    Toast.makeText(
                        this,
                        resources.getQuantityString(R.plurals.multi_some_existing, skippedExisting, skippedExisting),
                        Toast.LENGTH_LONG,
                    ).show()
                }
                items = ArrayList(fresh)
                index = -1
                searching = false
                next()
            }
        }
    }

    private fun next() {
        val list = items ?: return finishAll()
        index++
        if (index >= list.size) return finishAll()
        val item = list[index]
        editLauncher.launch(
            EditCardActivity.addFromMulti(this, ScannedCode(item.text, item.format), item.crop, index + 1, list.size),
        )
    }

    private fun finishAll() {
        if (added > 0) {
            Toast.makeText(this, resources.getQuantityString(R.plurals.multi_added, added, added), Toast.LENGTH_SHORT).show()
        }
        cacheDir(this).deleteRecursively()
        finish()
    }

    /** Un codice trovato, con il pezzo di foto attorno (file nella cache, o `null`). */
    data class Item(val text: String, val format: CodeFormat, val crop: String?) {
        fun toBundle() = Bundle().apply {
            putString("t", text)
            putString("f", format.name)
            putString("c", crop)
        }

        companion object {
            fun from(bundle: Bundle) = Item(
                bundle.getString("t").orEmpty(),
                CodeFormat.fromName(bundle.getString("f")) ?: CodeFormat.QR_CODE,
                bundle.getString("c"),
            )
        }
    }

    companion object {
        private const val EXTRA_TEXTS = "dev.cantacard.extra.MULTI_TEXTS"
        private const val EXTRA_FORMATS = "dev.cantacard.extra.MULTI_FORMATS"
        private const val EXTRA_CROPS = "dev.cantacard.extra.MULTI_CROPS"
        private const val STATE_ITEMS = "items"
        private const val STATE_INDEX = "index"
        private const val STATE_ADDED = "added"
        private const val STATE_ASK = "ask"

        /** Le foto con più tessere si leggono più grandi del solito: i codici sono piccoli. */
        private const val MAX_SIDE = 3072

        /** Lato massimo dei pezzi di foto mostrati nel modulo. */
        private const val CROP_MAX_SIDE = 1024

        /** Foto scelta dalla galleria: la legge questa schermata. */
        fun fromImage(context: Context, uri: Uri): Intent =
            Intent(context, MultiAddActivity::class.java)
                .setData(uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        /** Codici già trovati (immagine condivisa da un'altra app). */
        fun fromItems(context: Context, items: List<Item>): Intent =
            Intent(context, MultiAddActivity::class.java)
                .putExtra(EXTRA_TEXTS, items.map { it.text }.toTypedArray())
                .putExtra(EXTRA_FORMATS, items.map { it.format.name }.toTypedArray())
                .putExtra(EXTRA_CROPS, items.map { it.crop.orEmpty() }.toTypedArray())

        /**
         * Numero da confrontare. Una tessera salvata come UPC-A dalle versioni prima della 0.4.18 è lo
         * stesso codice che ora si legge come EAN-13 con lo zero davanti.
         */
        private fun key(number: String, format: CodeFormat?): String {
            val compact = CardQuery.compactNumber(number)
            return if (format == null) compact else BarcodeDecoder.asEan13(ScannedCode(compact, format)).text
        }

        private fun cacheDir(context: Context) = File(context.cacheDir, "multi-add")

        /** Apre l'immagine e cerca i codici; `null` se l'immagine non si apre. Fuori dal thread principale. */
        fun read(context: Context, uri: Uri): List<Item>? {
            val bitmap = Bitmaps.decode(context, uri, MAX_SIDE) ?: return null
            return items(context, bitmap).also { bitmap.recycle() }
        }

        /** Cerca i codici in [bitmap] e salva un pezzo di foto per ognuno. Fuori dal thread principale. */
        fun items(context: Context, bitmap: Bitmap): List<Item> {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val found = BarcodeDecoder.decodeAll(pixels, bitmap.width, bitmap.height)
            val dir = cacheDir(context)
            dir.deleteRecursively()
            dir.mkdirs()
            // Nomi sempre nuovi: le immagini si tengono in memoria per percorso, e una foto
            // precedente non deve ricomparire.
            val stamp = System.currentTimeMillis()
            return found.mapIndexed { i, code -> Item(code.code.text, code.code.format, crop(bitmap, code, File(dir, "$stamp-$i.webp"))) }
        }

        private fun crop(bitmap: Bitmap, code: FoundCode, file: File): String? {
            val box = code.cardRegion(bitmap.width, bitmap.height)
            if (box.width <= 0 || box.height <= 0) return null
            return try {
                val piece = Bitmap.createBitmap(bitmap, box.left, box.top, box.width, box.height)
                val small = Bitmaps.fit(piece, CROP_MAX_SIDE)
                Bitmaps.writeWebp(small, file, quality = 80)
                if (small !== piece) small.recycle()
                if (piece !== bitmap) piece.recycle()
                file.path
            } catch (e: IOException) {
                null
            } catch (e: RuntimeException) {
                null
            }
        }
    }
}
