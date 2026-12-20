package dev.cantacard.nearby

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.cantacard.MainActivity
import dev.cantacard.R
import dev.cantacard.TestCards
import dev.cantacard.data.CardPlace
import dev.cantacard.onAllNodesWithTextExists
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.File
import java.time.LocalDate

/**
 * Riga "Qui vicino" della lista, con la posizione letta dal framework ([MockLocation]: inventata,
 * ma passa dal `LocationManager` come sul telefono), il file dei punti vendita salvato dall'app e le
 * tessere vere della lista. Solo dati inventati: catene con id che non sono nel catalogo, posizioni
 * scritte qui, nessuna rete (il file non si scarica: c'è già ed è appena stato controllato).
 *
 * I test vanno in ordine ([FixMethodOrder]): il primo prova l'invito, che c'è solo senza permesso
 * di posizione; gli altri lo concedono, e non si può togliere durante i test (Android chiude l'app).
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class NearbyRowTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()
    private val app get() = cards.app
    private val location = MockLocation(cards.app)
    private val placesFile get() = File(app.filesDir, "places/places.txt")

    @After
    fun tearDown() {
        cards.clear()
        location.clear()
        app.nearby.setEnabled(NearbySource.LEARNED, false)
    }

    /**
     * "Negozi delle catene" è acceso di default, ma senza permesso la lista mostra solo l'invito ad
     * attivarlo, e il file dei punti vendita non si scarica.
     */
    @Test
    fun n1_inviteWithoutPermission() {
        assumeFalse("Permesso di posizione già concesso (test rilanciato senza reinstallare l'app)", app.nearby.locator.hasPermission())
        assertTrue(app.nearby.storesEnabled.value)
        cards.add("Sanitaria di prova", "CC-TS-1", "CODE_128", storeId = HEALTH_CARD)
        // Su un telefono che il file l'aveva già (permesso tolto dopo) deve restare quello di prima.
        val before = placesFile.takeIf { it.exists() }?.lastModified()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(app.getString(R.string.nearby_invite_title)) }
            compose.onNodeWithText(app.getString(R.string.nearby_invite_enable)).assertExists()
            assertEquals("File dei punti vendita scaricato senza permesso", before, placesFile.takeIf { it.exists() }?.lastModified())
        }
    }

    /**
     * Con il permesso: in cima le tessere delle catene con un negozio entro il raggio e la tessera
     * sanitaria vicino a una farmacia (categoria `pharmacy` del catalogo), non quelle più lontane.
     * Un tocco sulla riga apre la tessera.
     */
    @Test
    fun n2_storesNearbyShowTheRow() {
        prepare()
        val near = cards.add("Vicina di prova", "CC-NEAR-1", "CODE_128", storeId = "cc_prova_vicino")
        // Preferita: è in cima alla griglia, quindi sullo schermo (la riga non deve confondersi con lei).
        val out = cards.add("Oltre il raggio", "CC-OUT-1", "CODE_128", favorite = true, storeId = "cc_prova_fuori")
        val far = cards.add("Lontana di prova", "CC-FAR-1", "CODE_128", storeId = "cc_prova_lontano")
        val health = cards.add("Sanitaria di prova", "CC-TS-1", "CODE_128", storeId = HEALTH_CARD)
        ActivityScenario.launch(MainActivity::class.java).use {
            // La più vicina è la prima della riga, quindi sempre sullo schermo.
            compose.waitUntil(TIMEOUT) { inRow("Vicina di prova") }
            compose.onNodeWithText(app.getString(R.string.section_nearby).uppercase()).assertExists()
            // Tutte le tessere della riga, anche quelle oltre il bordo dello schermo (che la riga non
            // crea: sul telefono di chi prova possono esserci altre tessere sanitarie vicino alla farmacia).
            val row = app.nearbyCards.value.ids
            assertEquals(near.id, row.first())
            assertTrue(health.id in row)
            assertFalse(out.id in row)
            assertFalse(far.id in row)
            compose.onNodeWithText("Oltre il raggio").assertExists()
            assertFalse(inRow("Oltre il raggio"))

            compose.onNode(rowCard("Vicina di prova")).performClick()
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("CC-NEAR-1") }
        }
    }

    /**
     * Luoghi imparati: conta solo un luogo visto in almeno due giorni diversi; "Non mostrarla qui"
     * toglie la tessera dalla riga e nasconde il luogo.
     */
    @Test
    fun n3_learnedPlaces() {
        prepare()
        app.nearby.setEnabled(NearbySource.LEARNED, true)
        val today = LocalDate.now().toEpochDay()
        val learned = cards.add(
            "Imparata di prova", "CC-LEARN-2", "CODE_128",
            places = listOf(CardPlace(LAT, LON + 0.0003, visits = 2, lastDay = today)),
        )
        val once = cards.add(
            "Vista una volta", "CC-LEARN-1", "CODE_128",
            places = listOf(CardPlace(LAT, LON, visits = 1, lastDay = today)),
        )
        ActivityScenario.launch(MainActivity::class.java).use {
            // A ~20 m: la prima della riga.
            compose.waitUntil(TIMEOUT) { inRow("Imparata di prova") }
            assertFalse(once.id in app.nearbyCards.value.ids)
            assertFalse(inRow("Vista una volta"))

            compose.onNode(rowCard("Imparata di prova")).performTouchInput { longClick() }
            compose.onNodeWithText(app.getString(R.string.nearby_hide_here)).performClick()
            compose.waitUntil(TIMEOUT) { !inRow("Imparata di prova") }
            assertFalse(learned.id in app.nearbyCards.value.ids)
            compose.waitUntil(TIMEOUT) { cards.find(learned.id)?.places?.all { it.hidden } == true }
        }
    }

    /**
     * Con la lista aperta la riga segue la posizione: lontano da tutto non c'è, arrivati vicino al
     * negozio compare senza riaprire la lista, e andando via sparisce.
     */
    @Test
    fun n4_rowFollowsTheLocationWhileTheListIsOpen() {
        prepare()
        location.set(FAR_LAT, LON)
        val near = cards.add("Vicina di prova", "CC-NEAR-1", "CODE_128", storeId = "cc_prova_vicino")
        ActivityScenario.launch(MainActivity::class.java).use {
            // Riga calcolata lontano: nessuna tessera di prova. (Per un istante può comparire con la
            // posizione dei test precedenti, che l'app riusa per 2 minuti: la prima nuova la toglie.)
            compose.waitUntil(MOVE_TIMEOUT) { app.nearbyCards.value.at > 0 && near.id !in app.nearbyCards.value.ids }
            compose.waitUntil(TIMEOUT) { !inRow("Vicina di prova") }

            location.set(LAT, LON)
            compose.waitUntil(MOVE_TIMEOUT) { inRow("Vicina di prova") }

            location.set(FAR_LAT, LON)
            compose.waitUntil(MOVE_TIMEOUT) { near.id !in app.nearbyCards.value.ids }
            compose.waitUntil(TIMEOUT) { !inRow("Vicina di prova") }
        }
    }

    /** Permesso, file dei punti vendita e posizione inventata. */
    private fun prepare() {
        MockLocation.grantLocation(app)
        assertTrue(app.nearby.locator.hasPermission())
        assertTrue(app.nearby.storesEnabled.value)
        placesFile.parentFile!!.mkdirs()
        placesFile.writeText(PLACES)
        // Controllato adesso: la lista non lo riscarica (stesse preferenze di StorePlacesRepository).
        app.getSharedPreferences("places", Context.MODE_PRIVATE).edit()
            .putLong("lastCheck", System.currentTimeMillis()).commit()
        location.set(LAT, LON)
    }

    /** Le tessere della riga sono le uniche dentro una lista che scorre in orizzontale. */
    private val rowAncestor = hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange))

    private fun rowCard(name: String) = hasText(name) and rowAncestor

    private fun inRow(name: String) = compose.onAllNodes(rowCard(name)).fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val TIMEOUT = 15_000L

        /** Con la lista aperta arriva al massimo una posizione ogni 15 s (Nearby.UPDATE_INTERVAL_MS). */
        const val MOVE_TIMEOUT = 40_000L
        const val HEALTH_CARD = "tesserasanitaria"

        // Posizione inventata.
        const val LAT = 45.0
        const val LON = 9.0

        /** ~11 km a nord: nessun punto vendita né farmacia di prova vicino. */
        const val FAR_LAT = 45.1

        /**
         * Punti vendita inventati: a ~33 m, ~400 m (fuori dal raggio di 150 m) e ~5,5 km dalla
         * posizione, più una farmacia a ~60 m. Versione dei dati vecchia: su un telefono di prova
         * usato anche a mano, il primo controllo vero (dopo 14 giorni) lo sostituisce col file vero.
         */
        val PLACES = """
            # cantacard-places 1 20000101
            cc_prova_vicino 45.00030 9.00000
            cc_prova_fuori 45.00360 9.00000
            cc_prova_lontano 45.05000 9.00000
            pharmacy 45.00000 9.00080
        """.trimIndent() + "\n"
    }
}
