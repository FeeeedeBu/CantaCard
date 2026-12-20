package dev.cantacard.nearby

import dev.cantacard.data.Card
import dev.cantacard.data.CardPlace
import dev.cantacard.data.Catalog
import dev.cantacard.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyQueryTest {

    // Due negozi a Milano a ~300 m l'uno dall'altro e uno a Roma.
    private val stores = StorePlaces.parse(
        """
        # cantacard-places 1 20261207
        conad 45.46421 9.18951
        tigota 45.46700 9.18951
        conad 41.90000 12.50000
        riga sbagliata
        esselunga 45.1 nonsense
        """.trimIndent().reader().buffered(),
    )!!

    private fun card(id: String, storeId: String? = null, favorite: Boolean = false, archived: Boolean = false, lastUsed: Long = 0, places: List<CardPlace> = emptyList()) =
        Card(
            id = id, name = id, number = id, formatName = "EAN_13", color = 0, storeId = storeId,
            favorite = favorite, archived = archived, lastUsed = lastUsed, places = places,
        )

    @Test
    fun parsesValidLinesOnly() {
        assertEquals(20261207L, stores.version)
        assertEquals(3, stores.count)
        assertTrue(stores.hasStore("conad"))
        assertFalse(stores.hasStore("esselunga"))
        assertTrue(stores.nearest("conad", 41.90001, 12.50001)!! < 5)
        assertNull(stores.nearest("lidl", 45.0, 9.0))
    }

    @Test
    fun unknownFormatOrHeaderIsNotRead() {
        assertNull(StorePlaces.parse("# cantacard-places 2 20300101\nconad 45 9".reader().buffered()))
        assertNull(StorePlaces.parse("conad 45 9".reader().buffered()))
        assertNull(StorePlaces.parse("".reader().buffered()))
    }

    @Test
    fun storeOfTheSameChainNearby() {
        val cards = listOf(card("conad", "conad"), card("tigota", "tigota"), card("altro"))
        val here = Fix(45.46430, 9.18960, accuracy = 20f)
        // Tigotà è a ~300 m: fuori dal raggio di 150 m.
        assertEquals(listOf("conad"), NearbyQuery.near(cards, here, stores, today = 100))
    }

    @Test
    fun learnedPlaceCoversStoresMissingFromOsm() {
        val bottega = card("bottega", places = listOf(CardPlace(45.0001, 7.0001, visits = 2, lastDay = 90)))
        val result = NearbyQuery.near(listOf(bottega, card("conad", "conad")), Fix(45.0, 7.0, 30f), stores, today = 100)
        assertEquals(listOf("bottega"), result)
        // Senza il file OSM le posizioni imparate funzionano lo stesso.
        assertEquals(listOf("bottega"), NearbyQuery.near(listOf(bottega), Fix(45.0, 7.0, 30f), null, today = 100))
    }

    @Test
    fun eachSourceCanBeTurnedOff() {
        val bottega = card("bottega", places = listOf(CardPlace(45.46425, 9.18955, visits = 2, lastDay = 90)))
        val cards = listOf(bottega, card("conad", "conad"))
        val here = Fix(45.46421, 9.18951, 10f)
        assertEquals(setOf("bottega", "conad"), NearbyQuery.near(cards, here, stores, today = 100).toSet())
        // Luoghi imparati spenti: restano solo i punti vendita OSM.
        assertEquals(listOf("conad"), NearbyQuery.near(cards, here, stores, today = 100, useLearned = false))
        // Punti vendita OSM spenti: restano solo i luoghi imparati.
        assertEquals(listOf("bottega"), NearbyQuery.near(cards, here, null, today = 100))
    }

    @Test
    fun allCardsOfTheStoreFavoritesFirstArchivedLeftOut() {
        val cards = listOf(
            card("c", "conad", lastUsed = 9),
            card("b", "conad", archived = true),
            card("a", "conad", favorite = true, lastUsed = 1),
            card("d", "conad", lastUsed = 5),
        )
        assertEquals(listOf("a", "c", "d"), NearbyQuery.near(cards, Fix(45.46421, 9.18951, 10f), stores, today = 100))
    }

    @Test
    fun closerFirstThenMostRecentlyUsed() {
        val mall = Fix(45.46560, 9.18951, accuracy = 300f) // a metà tra Conad e Tigotà, posizione imprecisa
        val cards = listOf(
            card("conad-vecchia", "conad", lastUsed = 1),
            card("tigota", "tigota", lastUsed = 5),
            card("conad-nuova", "conad", lastUsed = 9),
        )
        // Tutti entro 300 m e alla stessa distanza (~155 m): prima la usata più di recente.
        assertEquals(listOf("conad-nuova", "tigota", "conad-vecchia"), NearbyQuery.near(cards, mall, stores, today = 100))
    }

    @Test
    fun learnedPlaceNeedsTwoVisitsAndHiddenOnesDoNotCount() {
        val here = Fix(45.0, 7.0, 30f)
        val once = card("casa", places = listOf(CardPlace(45.0001, 7.0001, visits = 1, lastDay = 90)))
        val hidden = card("nascosta", places = listOf(CardPlace(45.0001, 7.0001, visits = 5, lastDay = 90, hidden = true)))
        assertEquals(emptyList<String>(), NearbyQuery.near(listOf(once, hidden), here, null, today = 100))
    }

    @Test
    fun onlyCardsShownForALearnedPlaceCanBeHidden() {
        val here = Fix(45.46421, 9.18951, 10f)
        assertTrue(NearbyQuery.nearStore(card("conad", "conad"), here, stores))
        assertFalse(NearbyQuery.nearStore(card("bottega"), here, stores))
        assertFalse(NearbyQuery.nearStore(card("tigota", "tigota"), here, stores))
        assertFalse(NearbyQuery.nearStore(card("conad", "conad"), here, null))
    }

    @Test
    fun radiusFollowsAccuracyWithinLimits() {
        assertEquals(150f, NearbyQuery.radius(Fix(0.0, 0.0, 5f)))
        assertEquals(220f, NearbyQuery.radius(Fix(0.0, 0.0, 220f)))
        assertEquals(300f, NearbyQuery.radius(Fix(0.0, 0.0, 2_000f)))
    }

    @Test
    fun learnsOnlyWhatOsmDoesNotExplain() {
        val here = Fix(45.46421, 9.18951, 10f)
        assertFalse(NearbyQuery.shouldLearn(card("conad", "conad"), here, stores))
        assertTrue(NearbyQuery.shouldLearn(card("altro"), here, stores))
        assertTrue(NearbyQuery.shouldLearn(card("tigota", "tigota"), Fix(45.0, 7.0, 10f), stores))
        assertTrue(NearbyQuery.shouldLearn(card("conad", "conad"), here, null))
    }

    @Test
    fun catalogEntriesWithPlacesKeyUseTheirCategory() {
        val places = StorePlaces.parse(
            """
            # cantacard-places 1 20261210
            conad 45.46421 9.18951
            pharmacy 45.46430 9.18960
            library 41.90000 12.50000
            """.trimIndent().reader().buffered(),
        )!!.withKeys(mapOf("tesserasanitaria" to "pharmacy", "ricetta" to "pharmacy", "biblioteca" to "library"))
        val here = Fix(45.46425, 9.18955, accuracy = 20f)
        val cards = listOf(card("ts", "tesserasanitaria"), card("ricetta", "ricetta"), card("biblio", "biblioteca"), card("conad", "conad"))
        assertEquals(setOf("ts", "ricetta", "conad"), NearbyQuery.near(cards, here, places, today = 100).toSet())
        assertTrue(places.hasStore("tesserasanitaria"))
        assertTrue(NearbyQuery.nearStore(card("ts", "tesserasanitaria"), here, places))
        // In farmacia la tessera sanitaria è già spiegata: il luogo non si impara.
        assertFalse(NearbyQuery.shouldLearn(card("ts", "tesserasanitaria"), here, places))
        // Senza la mappa del catalogo la categoria non vale per nessuna tessera.
        val plain = StorePlaces.parse("# cantacard-places 1 1\npharmacy 45.46430 9.18960".reader().buffered())!!
        assertNull(plain.nearest("tesserasanitaria", 45.46425, 9.18955))
    }

    @Test
    fun storesCanHelpOnlyWithCardsTheyRecognize() {
        val catalog = Catalog(
            1,
            listOf(
                Store("conad", "Conad"),
                Store("tesserasanitaria", "Tessera sanitaria", generic = true, placesKey = "pharmacy"),
                Store("palestra", "Palestra e piscina", generic = true),
            ),
        )
        assertFalse(NearbyQuery.storesCanHelp(emptyList(), catalog))
        // "Altro negozio", voce generica senza luoghi, negozio sparito dal catalogo, archiviata.
        assertFalse(
            NearbyQuery.storesCanHelp(
                listOf(card("a"), card("b", "palestra"), card("c", "vecchio"), card("d", "conad", archived = true)),
                catalog,
            ),
        )
        assertTrue(NearbyQuery.storesCanHelp(listOf(card("a"), card("b", "conad")), catalog))
        assertTrue(NearbyQuery.storesCanHelp(listOf(card("a", "tesserasanitaria")), catalog))
    }

    @Test
    fun rowUpdatesOnlyAfterMovingOrBetterPrecision() {
        val here = Fix(45.0, 9.0, 20f)
        assertTrue(NearbyQuery.shouldUpdate(null, here))
        // Fermi: GPS che oscilla di qualche metro, o meno preciso, non cambia la riga.
        assertFalse(NearbyQuery.shouldUpdate(here, Fix(45.0002, 9.0, 20f)))
        assertFalse(NearbyQuery.shouldUpdate(here, Fix(45.0, 9.0, 250f)))
        // Più preciso sotto il raggio minimo: stesso raggio, niente da rifare.
        assertFalse(NearbyQuery.shouldUpdate(here, Fix(45.0, 9.0, 5f)))
        // Spostati di ~55 m (0,0005° di latitudine).
        assertTrue(NearbyQuery.shouldUpdate(here, Fix(45.0005, 9.0, 20f)))
        // Prima poco precisa (raggio 250 m), poi precisa: raggio più piccolo.
        assertTrue(NearbyQuery.shouldUpdate(Fix(45.0, 9.0, 250f), Fix(45.0, 9.0, 30f)))
    }
}
