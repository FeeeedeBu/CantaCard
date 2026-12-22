package dev.cantacard

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import dev.cantacard.data.CodeFormat
import dev.cantacard.data.SharedCard
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * "Tessera già presente" nel modulo di aggiunta: riconosce anche una tessera salvata come UPC-A
 * prima della 0.4.18, che ora si legge come EAN-13 con lo zero davanti. Dati inventati.
 */
@RunWith(AndroidJUnit4::class)
class DuplicateWarningTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val app get() = cards.app

    @After
    fun tearDown() {
        cards.clear()
        // Se l'avviso non compare il modulo salva la tessera: si toglie per numero.
        runBlocking { saved().forEach { app.cards.delete(it.id).join() } }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).forEach(Activity::finish)
        }
    }

    @Test
    fun oldUpcCardIsRecognized() {
        val old = cards.add(NAME, "012345678905", "UPC_A")
        app.startActivity(
            EditCardActivity.addShared(app, SharedCard(null, NAME, EAN, CodeFormat.EAN_13))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        val save = app.getString(R.string.save_new)
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(save) }
        compose.onNodeWithText(save).performClick()

        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(app.getString(R.string.duplicate_title)) }
        assertEquals(0, saved().size)
        // La tessera di prima resta com'era.
        assertEquals("UPC_A" to "012345678905", cards.find(old.id)!!.let { it.formatName to it.number })
    }

    private fun saved() = app.cards.cards.value.orEmpty().filter { it.number == EAN }

    private companion object {
        const val TIMEOUT = 15_000L
        const val NAME = "Doppione UPC di prova"
        const val EAN = "0012345678905"
    }
}
