package dev.cantacard

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La tessera aperta dal riquadro rapido col telefono bloccato ([LockedCardActivity]): solo da
 * guardare, senza le tessere personali. Il blocco vero non si simula: si prova la schermata.
 */
@RunWith(AndroidJUnit4::class)
class LockedCardTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val edit get() = cards.app.getString(R.string.action_edit)

    @After
    fun tearDown() = cards.clear()

    @Test
    fun showsCardsReadOnly() {
        cards.add("Sopra il blocco", "4006381333931", "EAN_13", favorite = true)
        ActivityScenario.launch<LockedCardActivity>(LockedCardActivity.intent(cards.app)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("4006381333931") }
            compose.onNodeWithText("Sopra il blocco").assertExists()
            // Niente modifica, preferita né menu.
            compose.onNodeWithContentDescription(edit).assertDoesNotExist()
            compose.onNodeWithContentDescription(cards.app.getString(R.string.more_options)).assertDoesNotExist()
        }
    }

    @Test
    fun personalCardsAreLeftOut() {
        // Con un codice fiscale: anche se preferita e usata da poco, sopra il blocco non c'è.
        cards.add("Personale di prova", "RSSMRA80A01H501U", "CODE_39", favorite = true)
        cards.add("Normale di prova", "CC-LOCK-1", "CODE_128")
        ActivityScenario.launch<LockedCardActivity>(LockedCardActivity.intent(cards.app)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("CC-LOCK-1") }
            compose.onNodeWithText("Personale di prova").assertDoesNotExist()
        }
    }

    @Test
    fun onlyPersonalCardsOpenTheNormalScreen() {
        // Senza blocco (come sull'emulatore) "sblocca e mostra" apre subito la schermata normale.
        cards.add("Solo personale", "RSSMRA80A01H501U", "CODE_39")
        ActivityScenario.launch<LockedCardActivity>(LockedCardActivity.intent(cards.app)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("RSSMRA80A01H501U") }
            compose.onNodeWithContentDescription(edit).assertExists()
        }
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
