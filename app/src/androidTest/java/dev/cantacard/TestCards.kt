package dev.cantacard

import androidx.test.core.app.ApplicationProvider
import dev.cantacard.data.Card
import dev.cantacard.data.CardPlace
import dev.cantacard.data.SortOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.UUID

/**
 * Tessere di prova per i test sull'emulatore: dati inventati e cancellate alla fine di ogni test.
 * Come [storeId] solo id inventati o voci del catalogo senza sito (es. la tessera sanitaria), così
 * non si scarica nessuna icona.
 */
class TestCards {
    val app: CantaCardApp = ApplicationProvider.getApplicationContext()
    private val added = mutableListOf<String>()

    /** Ordini della lista (altre, preferite) prima di [firstInList], rimessi da [clear]. */
    private var savedOrder: Pair<SortOrder, SortOrder>? = null

    fun add(
        name: String,
        number: String,
        format: String,
        color: Int = 0xFF0F766E.toInt(),
        favorite: Boolean = false,
        storeId: String? = null,
        places: List<CardPlace> = emptyList(),
        lastUsed: Long = 0L,
        /** Nel cestino da questo momento (come dopo Elimina), 0 = no. */
        trashedAt: Long = 0L,
    ): Card {
        val card = Card(
            id = UUID.randomUUID().toString(),
            name = name,
            number = number,
            formatName = format,
            color = color,
            storeId = storeId,
            favorite = favorite,
            lastUsed = lastUsed,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            places = places,
            archived = trashedAt > 0,
            trashedAt = trashedAt,
        )
        runBlocking {
            loaded()
            app.cards.save(card).join()
        }
        added += card.id
        return card
    }

    /**
     * Fino a [clear] la lista è in ordine "Usate di recente": una preferita con `lastUsed` da
     * [usedIn] viene prima di tutte, anche su un telefono con tessere vere (che restano come sono).
     */
    fun firstInList() {
        val prefs = app.listPrefs
        if (savedOrder == null) savedOrder = prefs.sortOrder.value to prefs.favoritesOrder.value
        prefs.setSortOrder(SortOrder.RECENT)
        prefs.setFavoritesOrder(SortOrder.RECENT)
    }

    fun find(id: String): Card? = app.cards.find(id)

    /** Tessera con questo id ovunque sia, cestino compreso; `null` se eliminata per sempre. */
    fun anywhere(id: String): Card? = app.cards.all.value?.firstOrNull { it.id == id }

    fun clear() = runBlocking {
        loaded()
        added.forEach { app.cards.delete(it).join() }
        added.clear()
        savedOrder?.let { (order, favorites) ->
            app.listPrefs.setSortOrder(order)
            app.listPrefs.setFavoritesOrder(favorites)
        }
        savedOrder = null
    }

    private suspend fun loaded() = withTimeout(10_000) { app.cards.cards.first { it != null } }

    companion object {
        /** Ultimo uso tra [hours] ore: nell'ordine "Usate di recente" prima di ogni tessera vera. */
        fun usedIn(hours: Int): Long = System.currentTimeMillis() + hours * 3_600_000L
    }
}
