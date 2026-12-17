package dev.cantacard

import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.cantacard.barcode.BarcodeDecoder
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La prova che conta in cassa: la tessera aperta mostra un codice che un lettore riesce a leggere
 * dallo schermo, con la luminosità al massimo e lo schermo sempre acceso.
 */
@RunWith(AndroidJUnit4::class)
class ShowCardTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()

    @After
    fun tearDown() = cards.clear()

    @Test
    fun ean13IsReadableFromScreen() = assertReadable("Prova EAN", "8001234567897", "EAN_13")

    @Test
    fun code128IsReadableFromScreen() = assertReadable("Prova 128", "CC-2026-0042", "CODE_128")

    @Test
    fun code39IsReadableFromScreen() = assertReadable("Prova 39", "RSSMRA80A01H501U", "CODE_39")

    @Test
    fun qrIsReadableFromScreen() = assertReadable("Prova QR", "https://example.org/tessera/123", "QR_CODE")

    @Test
    fun brightnessAndScreenOn() {
        val card = cards.add("Prova luce", "4006381333931", "EAN_13")
        ActivityScenario.launch<ShowCardActivity>(ShowCardActivity.intent(cards.app, card.id)).use { scenario ->
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(card.number) }
            scenario.onActivity { activity ->
                val attrs = activity.window.attributes
                assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL, attrs.screenBrightness)
                assertTrue(attrs.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0)
            }
            // L'apertura conta come uso (ordine "Usate di recente", scorciatoie).
            compose.waitUntil(TIMEOUT) { (cards.find(card.id)?.useCount ?: 0) > 0 }
        }
    }

    private fun assertReadable(name: String, number: String, format: String) {
        val card = cards.add(name, number, format)
        ActivityScenario.launch<ShowCardActivity>(ShowCardActivity.intent(cards.app, card.id)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(number) }
            compose.onNodeWithText(name).assertExists()
            compose.waitForIdle()
            val screen: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            val pixels = IntArray(screen.width * screen.height)
            screen.getPixels(pixels, 0, screen.width, 0, 0, screen.width, screen.height)
            val read = BarcodeDecoder.decodeImage(pixels, screen.width, screen.height)
            assertNotNull("Nessun codice letto dallo schermo ($format)", read)
            assertEquals(number, read!!.text)
            assertEquals(format, read.format.name)
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
