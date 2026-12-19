package dev.cantacard

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.cantacard.data.Card
import dev.cantacard.data.CardQuery
import dev.cantacard.data.PersonalData
import dev.cantacard.data.SortOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La tessera aperta dal riquadro rapido col telefono bloccato ([LockedCardActivity]): solo da
 * guardare, senza le tessere personali. Il blocco vero non si simula: si prova la schermata.
 *
 * La schermata apre la prima tessera della lista: le tessere del test sono preferite usate "tra
 * qualche ora" con l'ordine "Usate di recente" ([TestCards.firstInList]), così vengono per prime
 * anche su un telefono con tessere vere.
 */
@RunWith(AndroidJUnit4::class)
class LockedCardTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val edit get() = cards.app.getString(R.string.action_edit)

    @Before
    fun setUp() = cards.firstInList()

    @After
    fun tearDown() = cards.clear()

    @Test
    fun showsCardsReadOnly() {
        cards.add("Sopra il blocco", "4006381333931", "EAN_13", favorite = true, lastUsed = TestCards.usedIn(1))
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
        // Con un codice fiscale: sarebbe la prima, ma sopra il blocco non c'è.
        cards.add("Personale di prova", "RSSMRA80A01H501U", "CODE_39", favorite = true, lastUsed = TestCards.usedIn(2))
        cards.add("Normale di prova", "CC-LOCK-1", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        ActivityScenario.launch<LockedCardActivity>(LockedCardActivity.intent(cards.app)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("CC-LOCK-1") }
            compose.onNodeWithText("Personale di prova").assertDoesNotExist()
        }
    }

    @Test
    fun onlyPersonalCardsOpenTheNormalScreen() {
        // Senza blocco (come sull'emulatore) "sblocca e mostra" apre subito la schermata normale.
        // Vale solo se nessun'altra tessera può andare sopra il blocco: col telefono pieno si salta.
        assumeTrue("Ci sono altre tessere che si vedono sopra il blocco", lockScreenCards().isEmpty())
        cards.add("Solo personale", "RSSMRA80A01H501U", "CODE_39", favorite = true, lastUsed = TestCards.usedIn(1))
        ActivityScenario.launch<LockedCardActivity>(LockedCardActivity.intent(cards.app)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("RSSMRA80A01H501U") }
            compose.onNodeWithContentDescription(edit).assertExists()
        }
    }

    /**
     * Icona «Tessere» (scorciatoia della schermata di blocco): a telefono sbloccato, come
     * sull'emulatore, apre la schermata normale della prima tessera, con modifica e menu.
     */
    @Test
    fun iconWhenUnlockedOpensTheNormalScreen() {
        cards.add("Dall'icona", "CC-ICON-1", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        val launch = Intent(Intent.ACTION_MAIN).setClass(cards.app, LockedCardActivity::class.java)
            .addCategory(Intent.CATEGORY_LAUNCHER)
        ActivityScenario.launch<LockedCardActivity>(launch).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("CC-ICON-1") }
            compose.onNodeWithContentDescription(edit).assertExists()
        }
    }

    /** L'icona c'è solo con "Tessere senza sbloccare" acceso e apre sopra il blocco. */
    @Test
    fun iconFollowsTheSetting() {
        val prefs = cards.app.listPrefs
        val before = prefs.showWhenLocked.value
        val pm = cards.app.packageManager
        val icon = LockScreenIcon.component(cards.app)
        try {
            prefs.setShowWhenLocked(true)
            assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, pm.getComponentEnabledSetting(icon))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                assertTrue(pm.getActivityInfo(icon, 0).flags and FLAG_SHOW_WHEN_LOCKED != 0)
            }
            prefs.setShowWhenLocked(false)
            assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, pm.getComponentEnabledSetting(icon))
        } finally {
            prefs.setShowWhenLocked(before)
        }
    }

    /** Tessere già nell'app che la schermata sopra il blocco mostrerebbe. */
    private fun lockScreenCards(): List<Card> = runBlocking {
        val all = withTimeout(TIMEOUT) { cards.app.cards.cards.first { it != null } }.orEmpty()
        val catalog = withTimeout(TIMEOUT) { cards.app.catalog.catalog.first { it != null } }
        CardQuery.lockScreen(all, SortOrder.RECENT) { PersonalData.isPersonal(it.number, catalog?.find(it.storeId)) }
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val FLAG_SHOW_WHEN_LOCKED = 0x800000
    }

    /**
     * La tendina decide PRIMA di aprire la schermata se chiedere lo sblocco, leggendo il manifest:
     * senza `showWhenLocked` dichiarato lì (non basta `setShowWhenLocked` nel codice) chiede sempre
     * lo sblocco. Successo su un Samsung con la 0.4.15.
     */
    @Test
    fun manifestDeclaresShowWhenLocked() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return
        val info = cards.app.packageManager.getActivityInfo(
            ComponentName(cards.app, LockedCardActivity::class.java), 0,
        )
        // ActivityInfo.FLAG_SHOW_WHEN_LOCKED è nascosto nell'SDK: stesso valore scritto qui.
        assertTrue(info.flags and FLAG_SHOW_WHEN_LOCKED != 0)
    }
}
