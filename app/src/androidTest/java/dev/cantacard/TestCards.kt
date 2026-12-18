package dev.cantacard

import androidx.test.core.app.ApplicationProvider
import dev.cantacard.data.Card
import dev.cantacard.data.CardPlace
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

    fun add(
        name: String,
        number: String,
        format: String,
        color: Int = 0xFF0F766E.toInt(),
        favorite: Boolean = false,
        storeId: String? = null,
        places: List<CardPlace> = emptyList(),
    ): Card {
        val card = Card(
            id = UUID.randomUUID().toString(),
            name = name,
            number = number,
            formatName = format,
            color = color,
            storeId = storeId,
            favorite = favorite,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            places = places,
        )
        runBlocking {
            loaded()
            app.cards.save(card).join()
        }
        added += card.id
        return card
    }

    fun find(id: String): Card? = app.cards.find(id)

    fun clear() = runBlocking {
        loaded()
        added.forEach { app.cards.delete(it).join() }
        added.clear()
    }

    private suspend fun loaded() = withTimeout(10_000) { app.cards.cards.first { it != null } }
}
