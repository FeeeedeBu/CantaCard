package dev.cantacard

import android.content.Intent
import android.graphics.Bitmap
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
import dev.cantacard.image.PdfCodes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Riceve un'immagine o un PDF da un'altra app, senza interfaccia: un'immagine condivisa
 * (`ACTION_SEND image/...`), un PDF condiviso (`ACTION_SEND application/pdf`) o aperto con "Apri
 * con" (`ACTION_VIEW application/pdf`). Copia l'immagine (per il PDF la pagina col codice, se no la
 * prima) tra i file provvisori, prova a leggerci un codice e apre il modulo di una nuova tessera
 * con l'immagine da ritagliare. Se il codice è il QR di una tessera condivisa da un'altra persona,
 * apre invece il modulo con quella tessera. Se in un'immagine ci sono due o più codici, passa a
 * «Più tessere da una foto» ([MultiAddActivity]), che propone un modulo per ogni codice.
 */
class ShareImageActivity : ComponentActivity() {

    private sealed interface Prepared {
        class Ready(val path: String, val code: ScannedCode?) : Prepared
        class Several(val items: List<MultiAddActivity.Item>) : Prepared
        data object Unreadable : Prepared
        data object Locked : Prepared
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val uri = incomingUri()
        if (uri == null) {
            finish()
            return
        }
        val pdf = isPdf(uri)
        // Un PDF senza codice richiede qualche secondo: si dice subito che si sta lavorando.
        if (pdf) Toast.makeText(this, R.string.share_pdf_reading, Toast.LENGTH_LONG).show()
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { if (pdf) preparePdf(uri) else prepareImage(uri) }
            when (result) {
                Prepared.Locked -> toast(R.string.share_pdf_locked)
                Prepared.Unreadable -> toast(if (pdf) R.string.share_pdf_unreadable else R.string.share_unreadable)
                is Prepared.Several -> startActivity(MultiAddActivity.fromItems(this@ShareImageActivity, result.items))
                is Prepared.Ready -> {
                    // Screenshot (o PDF) del QR di tessere condivise: si aggiungono quelle, senza immagine.
                    val link = sharedLink(result.code)
                    if (link != null) {
                        File(result.path).delete()
                        OpenLinkActivity.openShared(this@ShareImageActivity, link)
                    } else {
                        if (pdf && result.code == null) toast(R.string.share_pdf_no_code)
                        startActivity(EditCardActivity.addFromImage(this@ShareImageActivity, result.path, result.code))
                    }
                }
            }
            finish()
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun prepareImage(uri: Uri): Prepared {
        val bitmap = Bitmaps.decode(this, uri) ?: return Prepared.Unreadable
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val code = BarcodeDecoder.decodeImage(pixels, bitmap.width, bitmap.height)
        // Il QR di tessere condivise vale da solo, anche con altri codici attorno.
        if (sharedLink(code) == null) {
            val items = MultiAddActivity.items(this, bitmap)
            if (items.size >= 2) return Prepared.Several(items)
        }
        val path = saveTemp(bitmap) ?: return Prepared.Unreadable
        return Prepared.Ready(path, code)
    }

    private fun preparePdf(uri: Uri): Prepared = when (val read = PdfCodes.read(this, uri)) {
        PdfCodes.Result.Locked -> Prepared.Locked
        PdfCodes.Result.Unreadable -> Prepared.Unreadable
        is PdfCodes.Result.Page -> {
            val path = saveTemp(read.bitmap)
            read.bitmap.recycle()
            path?.let { Prepared.Ready(it, read.code) } ?: Prepared.Unreadable
        }
    }

    /** Il link se [code] è il QR di tessere condivise, altrimenti `null`. */
    private fun sharedLink(code: ScannedCode?): String? =
        code?.takeIf { it.format == CodeFormat.QR_CODE }?.text?.takeIf { SharedCard.parseAll(it) != null }

    /** Percorso del JPEG provvisorio da ritagliare nel modulo; `null` se non si scrive. */
    private fun saveTemp(bitmap: Bitmap): String? {
        val file = app.images.newTemp("jpg")
        return try {
            Bitmaps.writeJpeg(bitmap, file)
            file.path
        } catch (e: IOException) {
            null
        }
    }

    private fun isPdf(uri: Uri): Boolean {
        val type = intent.type ?: try {
            contentResolver.getType(uri)
        } catch (e: RuntimeException) {
            null
        }
        return type.equals(PDF, ignoreCase = true) || (type == null && uri.path.orEmpty().endsWith(".pdf", ignoreCase = true))
    }

    private fun incomingUri(): Uri? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        else -> null
    }

    private companion object {
        const val PDF = "application/pdf"
    }
}
