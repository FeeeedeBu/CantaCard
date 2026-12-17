package dev.cantacard.barcode

import dev.cantacard.data.CodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Genera un codice, lo "fotografa" come immagine e verifica che venga riletto uguale. */
class BarcodeDecoderTest {

    /** Immagine ARGB del codice con quiet zone, [scale] px per modulo, barre alte [barHeight] px. */
    private fun render(matrix: BarcodeMatrix, scale: Int = 4, barHeight: Int = 120): Triple<IntArray, Int, Int> {
        val quiet = if (matrix.isLinear) 12 else 4
        val w = (matrix.width + 2 * quiet) * scale
        val h = if (matrix.isLinear) barHeight + 2 * quiet * scale else (matrix.height + 2 * quiet) * scale
        val pixels = IntArray(w * h) { WHITE }
        for (y in 0 until h) for (x in 0 until w) {
            val mx = x / scale - quiet
            val my = if (matrix.isLinear) 0 else y / scale - quiet
            val inside = mx in 0 until matrix.width && my in 0 until matrix.height &&
                (!matrix.isLinear || y in quiet * scale until h - quiet * scale)
            if (inside && matrix[mx, my]) pixels[y * w + x] = BLACK
        }
        return Triple(pixels, w, h)
    }

    private fun roundTrip(text: String, format: CodeFormat): ScannedCode? {
        val (pixels, w, h) = render(BarcodeEncoder.encode(text, format)!!)
        return BarcodeDecoder.decodeImage(pixels, w, h)
    }

    @Test
    fun readsBackCommonLoyaltyFormats() {
        listOf(
            CodeFormat.EAN_13 to "8001234567897",
            CodeFormat.EAN_8 to "96385074",
            CodeFormat.CODE_128 to "CARD-0042-xy",
            CodeFormat.CODE_39 to "ABC12345",
            CodeFormat.ITF to "12345678",
            CodeFormat.QR_CODE to "https://example.com/tessera/123",
            CodeFormat.DATA_MATRIX to "123456789",
            CodeFormat.PDF_417 to "123456789",
        ).forEach { (format, text) ->
            assertEquals("$format", ScannedCode(text, format), roundTrip(text, format))
        }
    }

    @Test
    fun readsALinearCodeRotatedByNinetyDegrees() {
        val (pixels, w, h) = render(BarcodeEncoder.encode("4006381333931", CodeFormat.EAN_13)!!)
        // Ruota l'immagine: le barre diventano orizzontali.
        val rotated = IntArray(pixels.size)
        for (y in 0 until h) for (x in 0 until w) rotated[x * h + (h - 1 - y)] = pixels[y * w + x]
        assertEquals(
            ScannedCode("4006381333931", CodeFormat.EAN_13),
            BarcodeDecoder.decodeImage(rotated, h, w),
        )
    }

    /** Copia [src] (largo [sw]) dentro [dst] (largo [dw]) a partire da ([x], [y]). */
    private fun paste(dst: IntArray, dw: Int, src: Triple<IntArray, Int, Int>, x: Int, y: Int) {
        val (pixels, sw, sh) = src
        for (row in 0 until sh) System.arraycopy(pixels, row * sw, dst, (y + row) * dw + x, sw)
    }

    @Test
    fun findsEveryCodeInAPhotoOfSeveralCards() {
        val w = 1400
        val h = 1000
        val image = IntArray(w * h) { WHITE }
        val ean = render(BarcodeEncoder.encode("8001234567897", CodeFormat.EAN_13)!!, scale = 3)
        val qr = render(BarcodeEncoder.encode("TESSERA-QR-0001", CodeFormat.QR_CODE)!!, scale = 6)
        val code128 = render(BarcodeEncoder.encode("CARD-0042-xy", CodeFormat.CODE_128)!!, scale = 3)
        paste(image, w, ean, 60, 80)
        paste(image, w, qr, 900, 60)
        paste(image, w, code128, 120, 640)

        val found = BarcodeDecoder.decodeAll(image, w, h)

        assertEquals(
            // In ordine di lettura: prima la riga in alto (da sinistra), poi quella in basso.
            listOf(
                ScannedCode("8001234567897", CodeFormat.EAN_13),
                ScannedCode("TESSERA-QR-0001", CodeFormat.QR_CODE),
                ScannedCode("CARD-0042-xy", CodeFormat.CODE_128),
            ),
            found.map { it.code },
        )
        val placed = listOf(Triple(ean, 60, 80), Triple(qr, 900, 60), Triple(code128, 120, 640))
        found.zip(placed).forEach { (code, place) ->
            val (img, x, y) = place
            val box = code.cardRegion(w, h)
            // Il pezzo di foto resta dentro l'immagine e contiene il centro del codice.
            assertTrue(box.left >= 0 && box.top >= 0 && box.right <= w && box.bottom <= h)
            val cx = x + img.second / 2
            val cy = y + img.third / 2
            assertTrue("${code.code}: $box", cx in box.left until box.right && cy in box.top until box.bottom)
        }
    }

    @Test
    fun oneCodeAloneIsFoundToo() {
        val (pixels, w, h) = render(BarcodeEncoder.encode("ABC12345", CodeFormat.CODE_39)!!)
        assertEquals(listOf(ScannedCode("ABC12345", CodeFormat.CODE_39)), BarcodeDecoder.decodeAll(pixels, w, h).map { it.code })
    }

    @Test
    fun severalCodesKeepTheLeadingZeroOfAnEan13() {
        val w = 1000
        val h = 900
        val image = IntArray(w * h) { WHITE }
        paste(image, w, render(BarcodeEncoder.encode("0012345678905", CodeFormat.EAN_13)!!, scale = 3), 60, 60)
        paste(image, w, render(BarcodeEncoder.encode("CARD-0042-xy", CodeFormat.CODE_128)!!, scale = 3), 60, 560)
        assertEquals(
            listOf(ScannedCode("0012345678905", CodeFormat.EAN_13), ScannedCode("CARD-0042-xy", CodeFormat.CODE_128)),
            BarcodeDecoder.decodeAll(image, w, h).map { it.code },
        )
    }

    @Test
    fun blankImageHasNoCodes() {
        assertTrue(BarcodeDecoder.decodeAll(IntArray(300 * 200) { WHITE }, 300, 200).isEmpty())
    }

    @Test
    fun keepsTheLeadingZeroOfAnEan13() {
        assertEquals(
            ScannedCode("0012345678905", CodeFormat.EAN_13),
            roundTrip("0012345678905", CodeFormat.EAN_13),
        )
    }

    @Test
    fun readsAUpcAAsAnEan13WithTheLeadingZero() {
        assertEquals(
            ScannedCode("0036000291452", CodeFormat.EAN_13),
            roundTrip("036000291452", CodeFormat.UPC_A),
        )
    }

    @Test
    fun blankImageHasNoCode() {
        assertNull(BarcodeDecoder.decodeImage(IntArray(200 * 100) { WHITE }, 200, 100))
    }

    private companion object {
        const val BLACK = 0xFF000000.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
