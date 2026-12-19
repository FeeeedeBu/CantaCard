package dev.cantacard.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Tessere più quelle cancellate (id → ora), che servono alla sincronizzazione. */
data class CardSnapshot(val cards: List<Card>, val deleted: Map<String, Long> = emptyMap())

/**
 * Unica fonte delle tessere in memoria. Carica il file all'avvio in background e
 * serializza tutte le scritture. La UI osserva [cards].
 */
class CardRepository(
    private val store: CardStore,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val _all = MutableStateFlow<List<Card>?>(null)
    private val _cards = MutableStateFlow<List<Card>?>(null)
    private val _trash = MutableStateFlow<List<Card>>(emptyList())

    /** Tessere cancellate, protette da [mutex]. */
    private var deleted: Map<String, Long> = emptyMap()

    /**
     * Le tessere, senza quelle nel cestino: lista, widget, scorciatoie, tessere vicine, backup.
     * `null` finché il file non è stato letto.
     */
    val cards: StateFlow<List<Card>?> = _cards.asStateFlow()

    /** Tutte, cestino compreso: per la sincronizzazione, che deve portare anche il cestino. */
    val all: StateFlow<List<Card>?> = _all.asStateFlow()

    /** Tessere nel cestino, dall'ultima eliminata. */
    val trash: StateFlow<List<Card>> = _trash.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            mutex.withLock { if (_cards.value == null) load() }
        }
    }

    /** Tessera fuori dal cestino con questo id. */
    fun find(id: String): Card? = _cards.value?.firstOrNull { it.id == id }

    /** Aggiunge la tessera o sostituisce quella con lo stesso id (segna l'ora della modifica). */
    fun save(card: Card): Job = update { snapshot ->
        val edited = card.copy(updatedAt = clock())
        val list = snapshot.cards
        val cards = if (list.any { it.id == card.id }) list.map { if (it.id == card.id) edited else it } else list + edited
        CardSnapshot(cards, snapshot.deleted - card.id)
    }

    fun addAll(cards: List<Card>): Job = update { snapshot ->
        val ids = snapshot.cards.mapTo(HashSet()) { it.id }
        val now = clock()
        val added = cards.filter { it.id !in ids }.map { if (it.updatedAt == 0L) it.copy(updatedAt = now) else it }
        CardSnapshot(snapshot.cards + added, snapshot.deleted - added.map { it.id }.toSet())
    }

    /**
     * Elimina subito la tessera, senza passare dal cestino, e ricorda la cancellazione, così non
     * ricompare da un altro telefono.
     */
    fun delete(id: String): Job = update { snapshot ->
        CardSnapshot(snapshot.cards.filterNot { it.id == id }, snapshot.deleted + (id to clock()))
    }

    /**
     * Sposta la tessera nel cestino, per [Card.TRASH_DAYS] giorni. È una modifica come le altre: con
     * la sincronizzazione va nel cestino anche sugli altri telefoni.
     */
    fun trash(id: String): Job = modify(id) {
        if (it.trashed) it else it.copy(trashedAt = clock(), archived = true, updatedAt = clock())
    }

    /**
     * Toglie la tessera dal cestino: torna tra le attive, o tra le archiviate con [archived]
     * ("Annulla" subito dopo l'eliminazione di una tessera archiviata).
     */
    fun untrash(id: String, archived: Boolean = false): Job = modify(id) {
        if (!it.trashed) it else it.copy(trashedAt = 0L, archived = archived, updatedAt = clock())
    }

    /**
     * Elimina per sempre le tessere del cestino scelte da [select] (le altre restano), ricordando la
     * cancellazione come [delete].
     * @return le tessere eliminate, per cancellarne le immagini.
     */
    suspend fun purge(select: (Card) -> Boolean): List<Card> = replace { snapshot ->
        val gone = snapshot.cards.filter { it.trashed && select(it) }
        if (gone.isEmpty()) return@replace snapshot to gone
        val ids = gone.mapTo(HashSet()) { it.id }
        val now = clock()
        CardSnapshot(snapshot.cards.filterNot { it.id in ids }, snapshot.deleted + ids.associateWith { now }) to gone
    }

    /** Elimina per sempre le tessere nel cestino da più di [Card.TRASH_DAYS] giorni. */
    suspend fun purgeExpired(): List<Card> {
        val limit = clock() - Card.TRASH_MS
        return purge { it.trashedAt < limit }
    }

    fun toggleFavorite(id: String): Job = modify(id) { it.copy(favorite = !it.favorite, updatedAt = clock()) }

    fun setArchived(id: String, archived: Boolean): Job = modify(id) { it.copy(archived = archived, updatedAt = clock()) }

    /** Nuove posizioni nell'ordine personalizzato (id → posizione), vedi [CardQuery.reorder]. */
    fun setRanks(ranks: Map<String, Double>): Job = update { snapshot ->
        if (ranks.isEmpty()) return@update snapshot
        val now = clock()
        snapshot.copy(
            cards = snapshot.cards.map { card -> ranks[card.id]?.let { card.copy(rank = it, updatedAt = now) } ?: card },
        )
    }

    /** Da chiamare quando la tessera viene mostrata in cassa. */
    fun markUsed(id: String): Job = modify(id) {
        it.copy(lastUsed = clock(), useCount = it.useCount + 1)
    }

    /**
     * Tessere vicine: la tessera è stata aperta in ([lat], [lon]) nel giorno [today] (epoch day).
     * Come le statistiche d'uso non conta come modifica ([Card.updatedAt] invariato).
     */
    fun recordPlace(id: String, lat: Double, lon: Double, today: Long): Job = modify(id) { card ->
        LearnedPlaces.record(card.places, lat, lon, today)?.let { card.copy(places = it) } ?: card
    }

    /**
     * "Non mostrarla qui": nasconde i luoghi imparati della tessera entro [radius] metri. Come
     * [recordPlace] non conta come modifica; il luogo nascosto va anche negli altri telefoni.
     */
    fun hidePlace(id: String, lat: Double, lon: Double, radius: Double, today: Long): Job = modify(id) { card ->
        LearnedPlaces.hide(card.places, lat, lon, radius, today)?.let { card.copy(places = it) } ?: card
    }

    /** "Dimentica i luoghi": toglie i luoghi imparati da tutte le tessere, anche dagli altri telefoni. */
    fun forgetPlaces(today: Long): Job = update { snapshot ->
        snapshot.copy(
            cards = snapshot.cards.map {
                if (it.places.isEmpty() && it.placesReset >= today) it else it.copy(places = emptyList(), placesReset = today)
            },
        )
    }

    /**
     * Icona del negozio riscaricata all'apertura: la tessera prende [image] (e [color], se non è
     * `null`) solo se la sua immagine è ancora [expected], cioè se intanto non è stata cambiata.
     * Come le statistiche d'uso non conta come modifica ([Card.updatedAt] invariato): ogni telefono
     * aggiorna la propria icona.
     * @return `true` se la tessera è stata aggiornata.
     */
    suspend fun replaceSiteIcon(id: String, expected: String?, image: String?, color: Int?): Boolean = replace { snapshot ->
        val card = snapshot.cards.firstOrNull { it.id == id }
        if (card == null || card.image != expected) {
            snapshot to false
        } else {
            val updated = card.copy(image = image, siteIcon = true, color = color ?: card.color)
            snapshot.copy(cards = snapshot.cards.map { if (it.id == id) updated else it }) to true
        }
    }

    private fun modify(id: String, change: (Card) -> Card): Job = update { snapshot ->
        snapshot.copy(cards = snapshot.cards.map { if (it.id == id) change(it) else it })
    }

    /**
     * Applica [transform] allo stato attuale e aspetta che sia salvato (ripristino, sincronizzazione).
     * @return il valore calcolato da [transform] insieme al nuovo stato.
     */
    suspend fun <T> replace(transform: (CardSnapshot) -> Pair<CardSnapshot, T>): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = current()
            val (next, result) = transform(current)
            if (next != current) commit(next)
            result
        }
    }

    private fun update(transform: (CardSnapshot) -> CardSnapshot): Job =
        scope.launch(Dispatchers.IO) {
            mutex.withLock {
                val current = current()
                val next = transform(current)
                // Niente da salvare (es. luogo già annotato oggi): nessuna scrittura né aggiornamento.
                if (next != current) commit(next)
            }
        }

    private fun current(): CardSnapshot {
        if (_all.value == null) load()
        return CardSnapshot(_all.value.orEmpty(), deleted)
    }

    private fun load() {
        val snapshot = store.read()
        deleted = snapshot.deleted
        publish(snapshot.cards)
    }

    /** Aggiorna insieme le tre liste osservate. */
    private fun publish(cards: List<Card>) {
        val (trashed, kept) = cards.partition { it.trashed }
        _trash.value = trashed.sortedByDescending { it.trashedAt }
        _cards.value = kept
        _all.value = cards
    }

    private fun commit(next: CardSnapshot) {
        // Le cancellate più vecchie di un anno non servono più: ogni telefono ha avuto il tempo di saperlo.
        val horizon = clock() - DELETED_KEEP_MS
        deleted = next.deleted.filterValues { it >= horizon }
        publish(next.cards)
        try {
            store.write(CardSnapshot(next.cards, deleted))
        } catch (e: IOException) {
            Log.e(TAG, "Salvataggio tessere fallito", e)
        }
    }

    private companion object {
        const val TAG = "CardRepository"
        val DELETED_KEEP_MS: Long = TimeUnit.DAYS.toMillis(365)
    }
}
