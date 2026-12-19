package dev.cantacard.image

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import dev.cantacard.barcode.BarcodeDecoder
import dev.cantacard.barcode.ScannedCode
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Codice di una tessera dentro un PDF (tessere e biglietti mandati per email, condivisi o aperti
 * con "Apri con"). Le pagine si disegnano con il `PdfRenderer` del framework, nessuna libreria;
 * tutto resta sul telefono.
 */
object PdfCodes {

    /**
     * Pagine guardate: una tessera sta quasi sempre nella prima o nella seconda. Ogni pagina senza
     * codice costa circa un secondo (misurato sull'emulatore), quindi poche.
     */
    const val MAX_PAGES = 3

    /** Lato lungo della pagina disegnata: basta per i codici normali ed è l'immagine da ritagliare. */
    const val PAGE_SIDE = 2048

    /** Secondo tentativo più grande, per un codice piccolo su un foglio A4 (solo la prima pagina). */
    const val LARGE_SIDE = 2800
    const val LARGE_PAGES = 1

    sealed interface Result {
        /** Pagina da ritagliare (quella col codice, altrimenti la prima) e codice letto, se c'è. */
        class Page(val bitmap: Bitmap, val code: ScannedCode?) : Result

        /** PDF protetto da password: il `PdfRenderer` non lo apre. */
        data object Locked : Result

        /** File che non si apre o non è un PDF. */
        data object Unreadable : Result
    }

    fun read(context: Context, uri: Uri): Result {
        val descriptor = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (e: IOException) {
            null
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        } ?: return Result.Unreadable
        val renderer = try {
            PdfRenderer(descriptor)
        } catch (e: SecurityException) {
            descriptor.close()
            return Result.Locked
        } catch (e: IOException) {
            descriptor.close()
            return Result.Unreadable
        } catch (e: RuntimeException) {
            descriptor.close()
            return Result.Unreadable
        }
        // Il renderer chiude anche il descrittore.
        return try {
            renderer.use { scan(it) }
        } catch (e: RuntimeException) {
            // Pagina rovinata o PDF che il renderer non sa disegnare.
            Result.Unreadable
        }
    }

    private fun scan(renderer: PdfRenderer): Result {
        val pages = min(renderer.pageCount, MAX_PAGES)
        if (pages <= 0) return Result.Unreadable
        var first: Bitmap? = null
        for (index in 0 until pages) {
            val bitmap = render(renderer, index, PAGE_SIDE) ?: continue
            val code = decode(bitmap)
            if (code != null) {
                first?.takeIf { it !== bitmap }?.recycle()
                return Result.Page(bitmap, code)
            }
            if (first == null) first = bitmap else bitmap.recycle()
        }
        for (index in 0 until min(pages, LARGE_PAGES)) {
            val large = render(renderer, index, LARGE_SIDE) ?: continue
            val code = decode(large)
            if (code != null) {
                first?.recycle()
                // Da ritagliare basta la misura normale.
                val page = render(renderer, index, PAGE_SIDE) ?: large
                if (page !== large) large.recycle()
                return Result.Page(page, code)
            }
            large.recycle()
        }
        return first?.let { Result.Page(it, null) } ?: Result.Unreadable
    }

    /** Pagina disegnata su fondo bianco (il PDF è trasparente dove non c'è niente). */
    private fun render(renderer: PdfRenderer, index: Int, longSide: Int): Bitmap? =
        renderer.openPage(index).use { page ->
            if (page.width <= 0 || page.height <= 0) return null
            val scale = longSide.toFloat() / max(page.width, page.height)
            val width = (page.width * scale).roundToInt().coerceAtLeast(1)
            val height = (page.height * scale).roundToInt().coerceAtLeast(1)
            val bitmap = try {
                Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            } catch (e: OutOfMemoryError) {
                return null
            }
            bitmap.eraseColor(Color.WHITE)
            // Senza trasformazione il renderer adatta la pagina a tutta la bitmap.
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bitmap
        }

    private fun decode(bitmap: Bitmap): ScannedCode? = try {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        BarcodeDecoder.decodeImage(pixels, bitmap.width, bitmap.height)
    } catch (e: OutOfMemoryError) {
        null
    }
}
