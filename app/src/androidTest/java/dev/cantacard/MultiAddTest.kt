package dev.cantacard

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.view.KeyEvent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dev.cantacard.barcode.BarcodeEncoder
import dev.cantacard.barcode.BarcodeMatrix
import dev.cantacard.data.CodeFormat
import dev.cantacard.data.SharedCard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * «Più tessere da una foto»: i codici si trovano in una foto disegnata dal test (dati inventati) e
 * si propongono uno alla volta nel modulo di aggiunta, saltando quelli già salvati.
 */
@RunWith(AndroidJUnit4::class)
class MultiAddTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val app get() = cards.app

    @After
    fun tearDown() {
        cards.clear()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).forEach(Activity::finish)
        }
    }

    @Test
    fun findsTheCodesInAPhotoAndCutsAPieceForEach() {
        val photo = Bitmap.createBitmap(1400, 1000, Bitmap.Config.ARGB_8888)
        photo.eraseColor(Color.WHITE)
        draw(photo, BarcodeEncoder.encode("8001234567897", CodeFormat.EAN_13)!!, 60, 80, scale = 3)
        draw(photo, BarcodeEncoder.encode("MULTI-QR-0001", CodeFormat.QR_CODE)!!, 900, 60, scale = 6)
        draw(photo, BarcodeEncoder.encode("MULTI-0042", CodeFormat.CODE_128)!!, 120, 640, scale = 3)

        val items = MultiAddActivity.items(app, photo)

        assertEquals(listOf("8001234567897", "MULTI-QR-0001", "MULTI-0042"), items.map { it.text })
        items.forEach { item ->
            val crop = File(item.crop!!)
            assertTrue(crop.length() > 0)
        }
    }

    @Test
    fun proposesOneFormPerNewCode() {
        cards.add("Già salvata di prova", "MULTI-0001", "CODE_128")
        val items = listOf(
            MultiAddActivity.Item("MULTI-0001", CodeFormat.CODE_128, null),
            MultiAddActivity.Item("MULTI-0002", CodeFormat.CODE_128, null),
            MultiAddActivity.Item("MULTI-0003", CodeFormat.CODE_128, null),
        )
        ActivityScenario.launch<MultiAddActivity>(MultiAddActivity.fromItems(app, items)).use {
            // La prima è già salvata: si parte dalla seconda, «1 di 2».
            waitFor(app.getString(R.string.multi_form_title, 1, 2))
            compose.onNodeWithText("MULTI-0002").assertExists()

            // Chiuso il modulo senza salvare, si chiede se passare alla successiva.
            pressBack()
            waitFor(app.getString(R.string.multi_skipped_title, 1, 2))
            compose.onNodeWithText(app.getString(R.string.multi_next)).performClick()

            waitFor(app.getString(R.string.multi_form_title, 2, 2))
            compose.onNodeWithText("MULTI-0003").assertExists()
        }
    }

    @Test
    fun upcSavedByOldVersionsIsTheSameCard() {
        // Prima della 0.4.18 un EAN-13 con lo zero davanti si salvava come UPC-A, senza lo zero.
        cards.add("Vecchia di prova", "012345678905", "UPC_A")
        val items = listOf(
            MultiAddActivity.Item("0012345678905", CodeFormat.EAN_13, null),
            MultiAddActivity.Item("MULTI-0004", CodeFormat.CODE_128, null),
        )
        ActivityScenario.launch<MultiAddActivity>(MultiAddActivity.fromItems(app, items)).use {
            waitFor(app.getString(R.string.multi_form_title, 1, 1))
            compose.onNodeWithText("MULTI-0004").assertExists()
        }
    }

    @Test
    fun sharedCardsQrOpensTheirList() {
        val link = SharedCard.toLink(
            listOf(
                SharedCard(null, "Prova Foto Uno", "MULTI-SHARED-1", CodeFormat.CODE_128),
                SharedCard(null, "Prova Foto Due", "MULTI-SHARED-2", CodeFormat.CODE_128),
            ),
        )
        val items = listOf(
            MultiAddActivity.Item("MULTI-0005", CodeFormat.CODE_128, null),
            MultiAddActivity.Item(link, CodeFormat.QR_CODE, null),
        )
        app.startActivity(MultiAddActivity.fromItems(app, items).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitFor(app.resources.getQuantityString(R.plurals.receive_cards_button, 2, 2))
        compose.onNodeWithText("Prova Foto Uno").assertExists()
        compose.onNodeWithText("Prova Foto Due").assertExists()
    }

    private fun waitFor(text: String) = compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(text) }

    private fun pressBack() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    /** Disegna il codice in nero, [scale] px per modulo, con l'angolo in alto a sinistra in ([x], [y]). */
    private fun draw(bitmap: Bitmap, matrix: BarcodeMatrix, x: Int, y: Int, scale: Int) {
        val quiet = if (matrix.isLinear) 12 else 4
        val barHeight = 120
        val rows = if (matrix.isLinear) barHeight else matrix.height * scale
        for (row in 0 until rows) for (col in 0 until matrix.width * scale) {
            val my = if (matrix.isLinear) 0 else row / scale
            if (matrix[col / scale, my]) {
                bitmap.setPixel(x + quiet * scale + col, y + quiet * scale + row, Color.BLACK)
            }
        }
    }

    private companion object {
        const val TIMEOUT = 15_000L
    }
}
