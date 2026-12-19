package dev.cantacard.image

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.StrictMode
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dev.cantacard.EditCardActivity
import dev.cantacard.R
import dev.cantacard.ShareImageActivity
import dev.cantacard.barcode.BarcodeEncoder
import dev.cantacard.barcode.ScannedCode
import dev.cantacard.data.CodeFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.max

/**
 * Codici dentro un PDF: si leggono dalla pagina disegnata dal `PdfRenderer` del telefono (non sulla
 * JVM, dove manca). PDF inventati, creati qui con `PdfDocument`; i codici disegnati vettoriali,
 * come nei PDF veri.
 */
@RunWith(AndroidJUnit4::class)
class PdfCodesTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File(context.cacheDir, "pdf-test").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun eanOnFirstPage() {
        val pdf = write("ean.pdf", A4) { page, canvas ->
            if (page == 0) canvas.drawCode(EAN, CodeFormat.EAN_13, 60f, 300f, module = 1.2f)
        }
        val page = read(pdf)
        assertEquals(ScannedCode(EAN, CodeFormat.EAN_13), page.code)
        assertEquals(PdfCodes.PAGE_SIDE, max(page.bitmap.width, page.bitmap.height))
    }

    @Test
    fun qrOnThirdPageIsFoundAndThatPageIsKept() {
        val pdf = write("qr.pdf", A4, pages = 4) { page, canvas ->
            canvas.drawText("Pagina ${page + 1} del biglietto", 60f, 80f, Paint().apply { textSize = 14f })
            if (page == 2) canvas.drawCode(QR, CodeFormat.QR_CODE, 200f, 400f, module = 4f)
        }
        val page = read(pdf)
        assertEquals(ScannedCode(QR, CodeFormat.QR_CODE), page.code)
        // La pagina da ritagliare è quella col codice, non la prima: dove sta il QR (da 200,400
        // punti, lato ~130) ci sono pixel scuri.
        val scale = page.bitmap.height / A4.second.toFloat()
        val qrArea = android.graphics.Bitmap.createBitmap(
            page.bitmap, (200 * scale).toInt(), (400 * scale).toInt(), (120 * scale).toInt(), (120 * scale).toInt(),
        )
        assertTrue(darkPixels(qrArea) > 0.3)
    }

    @Test
    fun smallBarcodeOnA4() {
        // Moduli da 0,25 mm (0,71 punti): più piccoli di una tessera stampata normale.
        val pdf = write("small.pdf", A4) { page, canvas ->
            if (page == 0) canvas.drawCode("CC-PDF-0042", CodeFormat.CODE_128, 380f, 700f, module = 0.71f, barHeight = 30f)
        }
        assertEquals(ScannedCode("CC-PDF-0042", CodeFormat.CODE_128), read(pdf).code)
    }

    @Test
    fun cardSizedPage() {
        // Pagina grande come una tessera (85,6 × 54 mm), orizzontale.
        val pdf = write("card.pdf", 243 to 153) { _, canvas ->
            canvas.drawCode(EAN, CodeFormat.EAN_13, 50f, 40f, module = 1.5f, barHeight = 60f)
        }
        val page = read(pdf)
        assertEquals(ScannedCode(EAN, CodeFormat.EAN_13), page.code)
        assertTrue(page.bitmap.width > page.bitmap.height)
    }

    @Test
    fun noCodeGivesTheFirstPage() {
        val pdf = write("text.pdf", A4, pages = 2) { page, canvas ->
            canvas.drawText("Solo testo, pagina ${page + 1}", 60f, 80f, Paint().apply { textSize = 14f })
        }
        val page = read(pdf)
        assertNull(page.code)
        assertTrue(page.bitmap.height > page.bitmap.width)
        // Fondo bianco, non trasparente: il ritaglio non diventa nero.
        assertEquals(Color.WHITE, page.bitmap.getPixel(10, page.bitmap.height - 10))
    }

    @Test
    fun codeAfterTheFirstPagesIsNotRead() {
        val pdf = write("long.pdf", A4, pages = PdfCodes.MAX_PAGES + 1) { page, canvas ->
            if (page == PdfCodes.MAX_PAGES) canvas.drawCode(EAN, CodeFormat.EAN_13, 60f, 300f, module = 1.2f)
        }
        assertNull(read(pdf).code)
    }

    @Test
    fun notAPdfIsUnreadable() {
        val file = File(dir, "finto.pdf").apply { writeText("non sono un PDF") }
        assertSame(PdfCodes.Result.Unreadable, PdfCodes.read(context, Uri.fromFile(file)))
    }

    @Test
    fun openWithOpensTheFormWithTheCode() = throughTheApp(Intent.ACTION_VIEW)

    @Test
    fun shareOpensTheFormWithTheCode() = throughTheApp(Intent.ACTION_SEND)

    /** Dall'intent di un'altra app al modulo di aggiunta, con il numero letto dal PDF. */
    private fun throughTheApp(action: String) {
        val pdf = write("app.pdf", A4) { page, canvas ->
            if (page == 0) canvas.drawCode(EAN, CodeFormat.EAN_13, 60f, 300f, module = 1.2f)
        }
        val uri = Uri.fromFile(pdf)
        val intent = Intent(context, ShareImageActivity::class.java).setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (action == Intent.ACTION_VIEW) intent.setDataAndType(uri, "application/pdf")
        else intent.setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
        // Un'altra app manderebbe un content://; qui il file è dell'app stessa, quindi si toglie solo
        // per questo test il controllo di Android sugli URI file://.
        val policy = StrictMode.getVmPolicy()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().build())
        try {
            context.startActivity(intent)
        } finally {
            StrictMode.setVmPolicy(policy)
        }
        try {
            // Il modulo si apre col ritaglio della pagina; il numero letto è già nel modulo.
            compose.waitUntil(TIMEOUT) { shows(context.getString(R.string.crop_use)) }
            compose.waitUntil(TIMEOUT) { shows(EAN) }
            assertTrue(resumed() is EditCardActivity)
        } finally {
            resumed()?.let { activity -> InstrumentationRegistry.getInstrumentation().runOnMainSync { activity.finish() } }
        }
    }

    /** Testo sullo schermo; finché il PDF si legge non c'è ancora nessuna schermata Compose. */
    private fun shows(text: String): Boolean = try {
        compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    } catch (e: IllegalStateException) {
        false
    }

    private fun resumed(): Activity? {
        var activity: Activity? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull()
        }
        return activity
    }

    private fun read(file: File): PdfCodes.Result.Page {
        val start = System.nanoTime()
        val result = PdfCodes.read(context, Uri.fromFile(file))
        android.util.Log.i("PdfCodesTest", "${file.name}: ${(System.nanoTime() - start) / 1_000_000} ms")
        return result as? PdfCodes.Result.Page ?: throw AssertionError("${file.name}: $result")
    }

    private fun write(name: String, size: Pair<Int, Int>, pages: Int = 1, draw: (Int, Canvas) -> Unit): File {
        val document = PdfDocument()
        repeat(pages) { index ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(size.first, size.second, index + 1).create())
            draw(index, page.canvas)
            document.finishPage(page)
        }
        val file = File(dir, name)
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    /** Codice disegnato a rettangoli neri (vettoriale nel PDF), moduli larghi [module] punti. */
    private fun Canvas.drawCode(content: String, format: CodeFormat, left: Float, top: Float, module: Float, barHeight: Float = 50f) {
        val matrix = requireNotNull(BarcodeEncoder.encode(content, format))
        val paint = Paint().apply { color = Color.BLACK; isAntiAlias = false }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (!matrix[x, y]) continue
                val rowTop = top + y * module
                val bottom = if (matrix.isLinear) top + barHeight else rowTop + module
                drawRect(left + x * module, rowTop, left + (x + 1) * module, bottom, paint)
            }
        }
    }

    private fun darkPixels(bitmap: android.graphics.Bitmap): Double {
        var dark = 0
        val step = 4
        var total = 0
        for (y in 0 until bitmap.height step step) {
            for (x in 0 until bitmap.width step step) {
                total++
                if (Color.red(bitmap.getPixel(x, y)) < 128) dark++
            }
        }
        return dark.toDouble() / total
    }

    private companion object {
        const val TIMEOUT = 15_000L
        const val EAN = "4006381333931"
        const val QR = "https://example.org/tessera?id=CC-PDF-7"
        val A4 = 595 to 842
    }
}
