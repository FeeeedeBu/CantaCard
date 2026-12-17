package dev.cantacard.barcode

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.GenericMultipleBarcodeReader
import dev.cantacard.data.CodeFormat

/** Codice letto da fotocamera o immagine. */
data class ScannedCode(val text: String, val format: CodeFormat)

/** Riquadro in pixel (estremi compresi a sinistra e in alto, esclusi a destra e in basso). */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Un codice trovato in una foto con più tessere, con i punti in cui ZXing l'ha visto (per i codici
 * a barre due punti alle estremità di una riga, per i QR gli angoli).
 */
data class FoundCode(
    val code: ScannedCode,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    internal val centerX: Float get() = (minX + maxX) / 2
    internal val centerY: Float get() = (minY + maxY) / 2

    /**
     * La parte della foto in cui probabilmente c'è la tessera di questo codice, per riconoscerla:
     * attorno al codice, più larga che alta come una tessera (alta se il codice è in verticale),
     * dentro l'immagine [width]×[height]. Il codice di solito è largo circa metà della tessera.
     */
    fun cardRegion(width: Int, height: Int): Box {
        val size = maxOf(maxX - minX, maxY - minY, 40f)
        val vertical = maxY - minY > maxX - minX
        val long = size * 2.2f
        val short = size * 1.5f
        val w = (if (vertical) short else long).coerceAtMost(width.toFloat())
        val h = (if (vertical) long else short).coerceAtMost(height.toFloat())
        val left = (centerX - w / 2).coerceIn(0f, width - w).toInt()
        val top = (centerY - h / 2).coerceIn(0f, height - h).toInt()
        return Box(left, top, (left + w.toInt()).coerceAtMost(width), (top + h.toInt()).coerceAtMost(height))
    }
}

/** Lettura dei codici con ZXing (JVM puro, testabile senza Android). */
object BarcodeDecoder {

    private val formats: List<BarcodeFormat> = CodeFormat.entries.map { BarcodeFormat.valueOf(it.name) }

    /**
     * Lettore riutilizzabile, non thread-safe. [tryHarder] è più lento: va bene per una singola
     * immagine, non per i frame della fotocamera.
     */
    fun newReader(tryHarder: Boolean): MultiFormatReader = MultiFormatReader().apply {
        val hints = HashMap<DecodeHintType, Any>()
        hints[DecodeHintType.POSSIBLE_FORMATS] = formats
        if (tryHarder) hints[DecodeHintType.TRY_HARDER] = true
        setHints(hints)
    }

    fun decode(reader: MultiFormatReader, source: LuminanceSource): ScannedCode? = try {
        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        val format = CodeFormat.fromName(result.barcodeFormat.name)
        if (format != null && !result.text.isNullOrEmpty()) asEan13(ScannedCode(result.text, format)) else null
    } catch (e: ReaderException) {
        null
    } finally {
        reader.reset()
    }

    /**
     * ZXing restituisce un EAN-13 che comincia con `0` come UPC-A, senza lo `0`: le barre sono le
     * stesse. Lo si riporta a EAN-13, così il numero resta quello stampato sulla tessera e il
     * controllo dei doppioni lo riconosce uguale a quello scritto a mano. Le tessere già salvate
     * come UPC-A restano come sono (scelta dell'utente): in cassa si leggono uguali.
     */
    internal fun asEan13(code: ScannedCode): ScannedCode =
        if (code.format == CodeFormat.UPC_A && code.text.length == 12) {
            ScannedCode("0" + code.text, CodeFormat.EAN_13)
        } else {
            code
        }

    /**
     * Tutti i codici di un'immagine ARGB (es. foto di più tessere sul tavolo), ciascuno una volta,
     * in ordine di lettura (dall'alto in basso, poi da sinistra a destra). Con TRY_HARDER ZXing
     * prova anche i codici a barre in verticale. Se non ne trova nessuno così, prova la lettura di
     * un codice solo ([decodeImage]), senza posizione: tutta l'immagine.
     */
    fun decodeAll(pixels: IntArray, width: Int, height: Int): List<FoundCode> {
        val hints = HashMap<DecodeHintType, Any>()
        hints[DecodeHintType.POSSIBLE_FORMATS] = formats
        hints[DecodeHintType.TRY_HARDER] = true
        val results = try {
            GenericMultipleBarcodeReader(MultiFormatReader())
                .decodeMultiple(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))), hints)
                .toList()
        } catch (e: ReaderException) {
            emptyList()
        }
        val found = LinkedHashMap<ScannedCode, FoundCode>()
        for (result in results) {
            val format = CodeFormat.fromName(result.barcodeFormat.name) ?: continue
            if (result.text.isNullOrEmpty()) continue
            val points = result.resultPoints?.filterNotNull().orEmpty()
            if (points.isEmpty()) continue
            val code = asEan13(ScannedCode(result.text, format))
            if (code in found) continue
            found[code] = FoundCode(
                code = code,
                minX = points.minOf { it.x },
                minY = points.minOf { it.y },
                maxX = points.maxOf { it.x },
                maxY = points.maxOf { it.y },
            )
        }
        if (found.isEmpty()) {
            val single = decodeImage(pixels, width, height) ?: return emptyList()
            return listOf(FoundCode(single, 0f, 0f, width.toFloat(), height.toFloat()))
        }
        return readingOrder(found.values.toList(), height)
    }

    /**
     * In ordine di lettura, come le tessere sul tavolo: a righe dall'alto, ogni riga da sinistra.
     * Un codice sta nella stessa riga del primo se il suo centro è al massimo [height]/8 più in basso.
     */
    internal fun readingOrder(codes: List<FoundCode>, height: Int): List<FoundCode> {
        val gap = height / 8f
        val rows = mutableListOf<MutableList<FoundCode>>()
        for (code in codes.sortedBy { it.centerY }) {
            val row = rows.lastOrNull()
            if (row != null && code.centerY - row.first().centerY <= gap) row += code else rows += mutableListOf(code)
        }
        return rows.flatMap { row -> row.sortedBy { it.centerX } }
    }

    /**
     * Cerca un codice in un'immagine ARGB (foto o screenshot), provando anche ruotata di 90°:
     * i lettori 1D di ZXing leggono solo barre verticali.
     */
    fun decodeImage(pixels: IntArray, width: Int, height: Int): ScannedCode? {
        val reader = newReader(tryHarder = true)
        decode(reader, RGBLuminanceSource(width, height, pixels))?.let { return it }
        val rotated = IntArray(pixels.size)
        // Rotazione oraria: (x, y) -> (height - 1 - y, x) in un'immagine larga height.
        for (y in 0 until height) {
            for (x in 0 until width) {
                rotated[x * height + (height - 1 - y)] = pixels[y * width + x]
            }
        }
        return decode(reader, RGBLuminanceSource(height, width, rotated))
    }
}
