package dev.cantacard

import android.app.Activity
import android.content.Intent
import android.net.Uri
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Più tessere in un link: chi manda le spunta e il QR sullo schermo le contiene tutte; chi riceve
 * vede l'elenco con il doppione non spuntato e aggiunge le altre in un colpo. Dati inventati.
 */
@RunWith(AndroidJUnit4::class)
class ShareCardsTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @After
    fun tearDown() {
        cards.clear()
        // Le tessere aggiunte dall'elenco hanno id nuovi: si tolgono per numero.
        runBlocking {
            cards.app.cards.cards.value.orEmpty()
                .filter { it.number in RECEIVED }
                .forEach { cards.app.cards.delete(it.id).join() }
        }
        finishAll()
    }

    @Test
    fun sendTwoCardsAsOneQr() {
        cards.firstInList()
        cards.add("Prova Invio Uno", "CC-SEND-1", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(2))
        cards.add("Prova Invio Due", "CC-SEND-2", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        context.startActivity(Intent(context, ShareCardsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("Prova Invio Uno") }
        compose.onNodeWithText("Prova Invio Uno").performClick()
        compose.onNodeWithText("Prova Invio Due").performClick()
        val button = context.resources.getQuantityString(R.plurals.share_cards_button, 2, 2)
        compose.onNodeWithText(button).performClick()
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(context.getString(R.string.share_card_send)) }

        // Il QR sullo schermo è il link con tutte e due le tessere.
        var shared: List<SharedCard>? = null
        compose.waitUntil(TIMEOUT) {
            shared = compose.readCodeOnScreen()?.takeIf { it.format == CodeFormat.QR_CODE }?.let { SharedCard.parseAll(it.text) }
            shared != null
        }
        assertEquals(
            listOf("Prova Invio Uno" to "CC-SEND-1", "Prova Invio Due" to "CC-SEND-2"),
            shared!!.map { it.name to it.number },
        )
        assertTrue(shared!!.all { it.format == CodeFormat.CODE_128 })
    }

    @Test
    fun receiveListSkipsDuplicates() {
        cards.add("Prova Doppione", "CC-DUP-1", "CODE_128")
        val link = SharedCard.toLink(
            listOf(
                SharedCard(null, "Prova Doppione", "CC-DUP-1", CodeFormat.CODE_128),
                SharedCard(null, "Prova Ricevuta", RECEIVED[0], CodeFormat.CODE_128, color = 0xFF3366CC.toInt()),
                // Voce del catalogo senza sito: icona dal simbolo incluso nell'app, nessuna rete.
                SharedCard("tesserasanitaria", null, RECEIVED[1], CodeFormat.CODE_39),
            ),
        )
        context.startActivity(
            Intent(context, OpenLinkActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .setData(Uri.parse(link))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(context.getString(R.string.pick_duplicate)) }
        // Il doppione non è spuntato: si aggiungono le altre due.
        val add = context.resources.getQuantityString(R.plurals.receive_cards_button, 2, 2)
        compose.onNodeWithText(add).performClick()

        compose.waitUntil(TIMEOUT) { received().size == 2 }
        val added = received().associateBy { it.number }
        assertEquals("Prova Ricevuta", added.getValue(RECEIVED[0]).name)
        assertEquals(0xFF3366CC.toInt(), added.getValue(RECEIVED[0]).color)
        assertEquals(CodeFormat.CODE_39, added.getValue(RECEIVED[1]).format)
        assertEquals("tesserasanitaria", added.getValue(RECEIVED[1]).storeId)
        assertEquals(1, cards.app.cards.cards.value.orEmpty().count { it.number == "CC-DUP-1" })
        // L'icona arriva dopo, in background.
        compose.waitUntil(TIMEOUT) { received().firstOrNull { it.number == RECEIVED[1] }?.image != null }
        assertNotNull(received().first { it.number == RECEIVED[1] }.image)
    }

    private fun received() = cards.app.cards.cards.value.orEmpty().filter { it.number in RECEIVED }

    private fun finishAll() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).forEach(Activity::finish)
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
        val RECEIVED = listOf("CC-RECV-2", "RSSMRA80A01H501U")
    }
}
