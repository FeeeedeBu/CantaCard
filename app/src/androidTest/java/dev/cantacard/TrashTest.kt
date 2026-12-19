package dev.cantacard

import android.content.Intent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.cantacard.data.Card
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cestino: Elimina sposta la tessera nel cestino e la lista offre "Annulla" (anche dopo Archivia);
 * nella pagina del cestino si ripristina o si elimina per sempre; dopo 30 giorni se ne va da sola.
 */
@RunWith(AndroidJUnit4::class)
class TrashTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val app get() = cards.app

    @Before
    fun setUp() = cards.firstInList()

    @After
    fun tearDown() = cards.clear()

    @Test
    fun deleteGoesToTheBinAndUndoBringsItBack() {
        val card = cards.add("Cestino di prova", "CC-BIN-1", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        ActivityScenario.launch(MainActivity::class.java).use {
            openCardMenu(card)
            compose.onNodeWithText(app.getString(R.string.action_delete)).performClick()
            // Conferma: il testo dice che va nel cestino.
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(app.getString(R.string.delete_title)) }
            compose.onNode(hasText(app.getString(R.string.action_delete)) and hasAnyAncestor(isDialog())).performClick()

            // Di nuovo nella lista: la tessera è nel cestino e c'è "Annulla".
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(app.getString(R.string.undo_trashed, card.name)) }
            assertTrue(cards.anywhere(card.id)!!.trashed)
            assertNull(cards.find(card.id))
            compose.onNodeWithText(card.name).assertDoesNotExist()

            compose.onNodeWithText(app.getString(R.string.undo_action)).performClick()
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(card.name) }
            val back = cards.find(card.id)
            assertNotNull(back)
            assertFalse(back!!.archived)
        }
    }

    @Test
    fun archiveOffersUndo() {
        val card = cards.add("Archivio di prova", "CC-BIN-2", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        ActivityScenario.launch(MainActivity::class.java).use {
            openCardMenu(card)
            compose.onNodeWithText(app.getString(R.string.archive)).performClick()
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(app.getString(R.string.undo_archived, card.name)) }
            assertTrue(cards.find(card.id)!!.archived)
            compose.onNodeWithText(app.getString(R.string.undo_action)).performClick()
            compose.waitUntil(TIMEOUT) { cards.find(card.id)?.archived == false }
        }
    }

    @Test
    fun binRestoresAndDeletesForever() {
        val now = System.currentTimeMillis()
        val older = cards.add("Vecchia nel cestino", "CC-BIN-3", "CODE_128", trashedAt = now - 2 * DAY)
        val newer = cards.add("Nuova nel cestino", "CC-BIN-4", "CODE_128", trashedAt = now - 1_000)
        ActivityScenario.launch<TrashActivity>(Intent(app, TrashActivity::class.java)).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(newer.name) }
            compose.onNodeWithText(older.name).assertExists()
            val restore = app.getString(R.string.trash_restore)
            val forever = app.getString(R.string.trash_delete_forever)
            val mine = setOf(older.id, newer.id)
            // Le tessere vere nel cestino restano: si tocca il pulsante della riga giusta.
            val rows = app.cards.trash.value.map { it.id }
            val newerRow = rows.indexOf(newer.id)
            val olderRow = rows.indexOf(older.id)
            assertTrue(newerRow < olderRow)

            compose.onAllNodesWithText(restore)[newerRow].performClick()
            compose.waitUntil(TIMEOUT) { cards.find(newer.id) != null }
            assertFalse(cards.find(newer.id)!!.archived)

            val olderNow = app.cards.trash.value.indexOfFirst { it.id == older.id }
            compose.onAllNodesWithText(forever)[olderNow].performClick()
            compose.onNode(hasText(forever) and hasAnyAncestor(isDialog())).performClick()
            compose.waitUntil(TIMEOUT) { cards.anywhere(older.id) == null }
            // Ricordata come cancellata, così non torna da un altro telefono (il file si scrive subito dopo).
            compose.waitUntil(TIMEOUT) { older.id in deletedIds() }
            assertTrue(mine.none { id -> app.cards.trash.value.any { it.id == id } })
        }
    }

    @Test
    fun expiredCardsAreDeleted() {
        val now = System.currentTimeMillis()
        val expired = cards.add("Scaduta nel cestino", "CC-BIN-5", "CODE_128", trashedAt = now - Card.TRASH_MS - DAY)
        val recent = cards.add("Recente nel cestino", "CC-BIN-6", "CODE_128", trashedAt = now - Card.TRASH_MS + DAY)
        runBlocking { app.purgeExpiredTrash() }
        assertNull(cards.anywhere(expired.id))
        assertEquals(true, cards.anywhere(recent.id)?.trashed)
    }

    /** Apre la tessera dalla lista e il suo menu ⋮. */
    private fun openCardMenu(card: Card) {
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(card.name) }
        compose.onNodeWithText(card.name).performClick()
        compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(card.number) }
        compose.onNodeWithContentDescription(app.getString(R.string.more_options)).performClick()
    }

    /**
     * Id ricordati come eliminati (per la sincronizzazione), letti dal file salvato. Prima si passa
     * dal mutex del repository, così la scrittura in corso è finita: leggere con `AtomicFile` mentre
     * l'app scrive cancella il suo `cards.json.new` (da Android 11) e il salvataggio fallisce.
     */
    private fun deletedIds(): Set<String> = runBlocking {
        app.cards.replace { it to Unit }
        dev.cantacard.data.CardStore(java.io.File(app.filesDir, "cards.json")).read().deleted.keys
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
