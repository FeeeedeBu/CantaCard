package dev.cantacard

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.cantacard.barcode.BarcodeDecoder
import dev.cantacard.barcode.ScannedCode
import dev.cantacard.data.CodeFormat
import dev.cantacard.data.SharedCard
import dev.cantacard.image.Bitmaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Riceve un'immagine condivisa da un'altra app (`ACTION_SEND image/...`), senza interfaccia:
 * la copia tra i file provvisori, prova a leggerci un codice e apre il modulo di una nuova
 * tessera con l'immagine da ritagliare. Se il codice è il QR di una tessera condivisa da un'altra
 * persona, apre invece il modulo con quella tessera. Se nella foto ci sono due o più codici, passa
 * a «Più tessere da una foto» ([MultiAddActivity]), che propone un modulo per ogni codice.
 */
class ShareImageActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val uri = sharedUri()
        if (uri == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { prepare(uri) }
            if (result != null && result.third.size >= 2) {
                File(result.first).delete()
                startActivity(MultiAddActivity.fromItems(this@ShareImageActivity, result.third))
                finish()
                return@launch
            }
            // Screenshot del QR di una tessera condivisa: si aggiunge quella tessera, senza immagine.
            val shared = result?.second?.takeIf { it.format == CodeFormat.QR_CODE }?.let { SharedCard.parse(it.text) }
            if (result == null) {
                Toast.makeText(this@ShareImageActivity, R.string.share_unreadable, Toast.LENGTH_SHORT).show()
            } else if (shared != null) {
                File(result.first).delete()
                startActivity(EditCardActivity.addShared(this@ShareImageActivity, shared))
            } else {
                startActivity(EditCardActivity.addFromImage(this@ShareImageActivity, result.first, result.second))
            }
            finish()
        }
    }

    /**
     * Percorso del file provvisorio, codice letto (se c'è) e tutti i codici trovati, con il loro pezzo
     * di foto; `null` se l'immagine non si apre.
     */
    private fun prepare(uri: Uri): Triple<String, ScannedCode?, List<MultiAddActivity.Item>>? {
        val bitmap = Bitmaps.decode(this, uri) ?: return null
        val file = app.images.newTemp("jpg")
        try {
            Bitmaps.writeJpeg(bitmap, file)
        } catch (e: IOException) {
            return null
        }
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val single = BarcodeDecoder.decodeImage(pixels, bitmap.width, bitmap.height)
        // Il QR di una tessera condivisa resta una tessera sola, anche con altri codici attorno.
        if (single?.format == CodeFormat.QR_CODE && SharedCard.parse(single.text) != null) {
            return Triple(file.path, single, emptyList())
        }
        return Triple(file.path, single, MultiAddActivity.items(this, bitmap))
    }

    private fun sharedUri(): Uri? {
        if (intent?.action != Intent.ACTION_SEND) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }
}
