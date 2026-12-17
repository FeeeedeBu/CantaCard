package dev.cantacard.image

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Il lettore SVG disegnato davvero col Canvas del telefono, poi trasformato come un logo scaricato
 * (bordi tagliati, quadrato, 256 px, WebP). Solo disegni di prova scritti qui, mai loghi veri.
 */
@RunWith(AndroidJUnit4::class)
class SvgRendererDeviceTest {

    @Test
    fun drawsShapesWithTheirColors() {
        val svg = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 50">
              <style>.blu { fill: #0000ff }</style>
              <rect width="50" height="50" fill="#ff0000"/>
              <circle class="blu" cx="75" cy="25" r="20"/>
            </svg>
        """.trimIndent().encodeToByteArray()
        assertTrue(SvgRenderer.looksLikeSvg(svg))
        val bitmap = notNull(SvgRenderer.render(svg))
        assertEquals(1024, bitmap.width)
        assertEquals(512, bitmap.height)
        assertColor(Color.RED, bitmap.getPixel(256, 256))
        assertColor(Color.BLUE, bitmap.getPixel(768, 256))
        // Fuori dal cerchio resta trasparente.
        assertEquals(0, Color.alpha(bitmap.getPixel(1020, 4)))
    }

    @Test
    fun unsupportedContentGivesNoLogo() {
        val svg = """<svg viewBox="0 0 10 10"><text x="1" y="5">A</text></svg>""".encodeToByteArray()
        assertNull(SvgRenderer.render(svg))
    }

    @Test
    fun becomesA256pxWebpIcon() {
        val svg = """
            <svg viewBox="0 0 200 100"><path d="M20,20 H180 V80 H20 Z" fill="#0F766E"/></svg>
        """.trimIndent().encodeToByteArray()
        val logo = notNull(SvgRenderer.render(svg))
        val icon = Bitmaps.fit(Bitmaps.padToSquare(Bitmaps.trimTransparent(logo)), 256)
        assertEquals(256, icon.width)
        assertEquals(256, icon.height)
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "svg-test.webp")
        try {
            Bitmaps.writeWebp(icon, file)
            val back = notNull(Bitmaps.decodeFile(file))
            assertEquals(256, back.width)
            assertColor(0xFF0F766E.toInt(), back.getPixel(128, 128))
            // Il rettangolo 160×60 diventa largo quanto il quadrato, con sopra e sotto trasparenti.
            assertTrue(Color.alpha(back.getPixel(128, 4)) < 32)
        } finally {
            file.delete()
        }
    }

    private fun <T : Any> notNull(value: T?): T {
        assertNotNull(value)
        return value!!
    }

    private fun assertColor(expected: Int, actual: Int) {
        val ok = abs(Color.red(expected) - Color.red(actual)) <= 8 &&
            abs(Color.green(expected) - Color.green(actual)) <= 8 &&
            abs(Color.blue(expected) - Color.blue(actual)) <= 8 &&
            Color.alpha(actual) >= 248
        assertTrue("atteso #%08X, trovato #%08X".format(expected, actual), ok)
    }
}
