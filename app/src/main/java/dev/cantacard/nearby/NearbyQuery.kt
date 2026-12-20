package dev.cantacard.nearby

import dev.cantacard.data.Card
import dev.cantacard.data.Catalog
import dev.cantacard.data.LearnedPlaces

/** Posizione del telefono: coordinate e precisione in metri. */
data class Fix(val lat: Double, val lon: Double, val accuracy: Float)

/**
 * Tessere dei negozi vicini (funzioni pure, testate in JVM): una tessera è vicina se c'è un negozio
 * della sua catena tra i punti vendita di OpenStreetMap ([StorePlaces]) oppure un luogo in cui è
 * già stata aperta ([Card.places]) entro [radius]. Solo tessere attive; le preferite comprese, così
 * compaiono tutte le tessere dello stesso negozio (scelta dell'utente).
 */
object NearbyQuery {

    /** Raggio minimo: un negozio grande o un centro commerciale. */
    const val MIN_RADIUS_M = 150f

    /** Raggio massimo, anche con una posizione poco precisa. */
    const val MAX_RADIUS_M = 300f

    /** Tessere mostrate al massimo nella riga "Qui vicino". */
    const val LIMIT = 8

    fun radius(fix: Fix): Float = fix.accuracy.coerceIn(MIN_RADIUS_M, MAX_RADIUS_M)

    /** Spostamento dopo il quale, con la lista aperta, la riga si ricalcola. */
    const val MOVE_M = 50.0

    /**
     * Con la lista aperta, la riga calcolata con [previous] va rifatta con [fix]? Sì se non c'era,
     * se ci si è spostati di almeno [MOVE_M] o se la posizione nuova è più precisa (raggio più
     * piccolo). Una posizione solo meno precisa nello stesso posto no: la riga non cambia mentre si
     * è fermi in cassa per un GPS che oscilla.
     */
    fun shouldUpdate(previous: Fix?, fix: Fix): Boolean {
        if (previous == null) return true
        if (LearnedPlaces.distance(previous.lat, previous.lon, fix.lat, fix.lon) >= MOVE_M) return true
        return radius(fix) < radius(previous)
    }

    /**
     * Id delle tessere vicine, dalla più vicina; a parità di distanza (es. più tessere dello stesso
     * negozio) prima le preferite, poi la usata più di recente.
     * [stores] `null` = punti vendita OSM spenti o non scaricati; [useLearned] `false` = luoghi
     * imparati spenti.
     */
    fun near(
        cards: List<Card>,
        fix: Fix,
        stores: StorePlaces?,
        today: Long,
        useLearned: Boolean = true,
        limit: Int = LIMIT,
    ): List<String> {
        val radius = radius(fix).toDouble()
        return cards.asSequence()
            .filter { !it.archived }
            .mapNotNull { card ->
                val store = card.storeId?.let { stores?.nearest(it, fix.lat, fix.lon) } ?: Double.POSITIVE_INFINITY
                val learned = (if (useLearned) LearnedPlaces.nearest(card.places, fix.lat, fix.lon, today) else null)
                    ?: Double.POSITIVE_INFINITY
                val distance = minOf(store, learned)
                if (distance <= radius) card to distance else null
            }
            .sortedWith(
                compareBy<Pair<Card, Double>> { it.second.toInt() / BAND_M }
                    .thenByDescending { it.first.favorite }
                    .thenByDescending { it.first.lastUsed },
            )
            .take(limit)
            .map { it.first.id }
            .toList()
    }

    /**
     * La tessera è vicina per un negozio della sua catena (OpenStreetMap)? Se no, è nella riga solo
     * per un luogo imparato, che "Non mostrarla qui" può nascondere.
     */
    fun nearStore(card: Card, fix: Fix, stores: StorePlaces?): Boolean {
        val store = card.storeId?.let { stores?.nearest(it, fix.lat, fix.lon) } ?: return false
        return store <= radius(fix)
    }

    /**
     * Il luogo va imparato? Solo se i punti vendita OSM non spiegano già perché la tessera è stata
     * aperta qui (un negozio della sua catena entro [MIN_RADIUS_M]): si risparmiano luoghi inutili.
     */
    fun shouldLearn(card: Card, fix: Fix, stores: StorePlaces?): Boolean {
        val store = card.storeId?.let { stores?.nearest(it, fix.lat, fix.lon) } ?: return true
        return store > MIN_RADIUS_M
    }

    /**
     * I punti vendita OSM possono riconoscere almeno una tessera attiva? Sì per i negozi del catalogo
     * e per le "Altre tessere" con una categoria di luoghi (tessera sanitaria, biblioteca); no per
     * "Altro negozio" e per le altre voci generiche (palestra, musei...). Senza tessere così l'invito
     * ad attivare le tessere vicine non compare.
     */
    fun storesCanHelp(cards: List<Card>, catalog: Catalog): Boolean = cards.any { card ->
        !card.archived && catalog.find(card.storeId)?.let { !it.generic || it.placesKey != null } == true
    }

    /** Distanze entro la stessa fascia (es. lo stesso centro commerciale) contano uguali. */
    private const val BAND_M = 50
}
