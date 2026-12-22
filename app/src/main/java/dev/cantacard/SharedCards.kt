package dev.cantacard

import android.util.Log
import dev.cantacard.data.Card
import dev.cantacard.data.CardColors
import dev.cantacard.data.CardQuery
import dev.cantacard.data.PersonalData
import dev.cantacard.data.SharedCard
import dev.cantacard.data.Store
import dev.cantacard.image.Bitmaps
import dev.cantacard.image.IconColors
import dev.cantacard.image.ImageLoader
import dev.cantacard.image.ImageStore
import dev.cantacard.image.StoreSymbols
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Tessera da mandare a un'altra persona e se contiene dati personali (avviso su "Condividi"). */
class Outgoing(val shared: SharedCard, val personal: Boolean)

/**
 * La tessera come la vede chi la riceve: il colore va nel link solo se scelto a mano, quello
 * automatico chi riceve lo calcola da sé (dall'icona del negozio, dal catalogo o dal nome).
 * `null` se la tessera non ha un formato valido.
 */
suspend fun CantaCardApp.outgoing(card: Card): Outgoing? = withContext(Dispatchers.Default) {
    val format = card.format ?: return@withContext null
    // Si aspetta il catalogo (letto in un attimo): serve per il colore e per l'avviso sui dati personali.
    val store = catalog.catalog.filterNotNull().first().find(card.storeId)
    val automatic = card.color in CardColors.automaticWithoutIcon(card.name, store) ||
        card.image?.let { IconColors.of(ImageLoader.load(images.file(it)), store?.color) } == card.color
    Outgoing(
        SharedCard(
            storeId = card.storeId,
            name = card.name,
            number = card.number,
            format = format,
            color = card.color.takeUnless { automatic },
        ),
        PersonalData.isPersonal(card.number, store),
    )
}

/** Tessera ricevuta in un elenco: con il nome da mostrare e se c'è già sul telefono. */
class Incoming(val shared: SharedCard, val store: Store?, val name: String, val duplicate: Boolean) {
    /** Colore della tessera finché non arriva l'icona del negozio. */
    val color: Int get() = shared.color ?: store?.color ?: CardColors.forName(name)
}

/** Le tessere di un link con più tessere, confrontate con quelle già salvate. */
suspend fun CantaCardApp.incoming(shared: List<SharedCard>): List<Incoming> {
    val catalog = catalog.catalog.filterNotNull().first()
    val saved = cards.cards.filterNotNull().first()
    return shared.map { card ->
        val store = catalog.find(card.storeId)
        val name = card.name ?: store?.name ?: card.storeId.orEmpty()
        Incoming(card, store, name, CardQuery.findDuplicate(saved, card.number, card.format, card.storeId, name) != null)
    }
}

/**
 * Aggiunge le tessere ricevute tutte insieme, poi in background dà a ognuna l'icona del negozio
 * (dal sito, o il simbolo incluso nell'app) come farebbe il modulo; senza rete restano con
 * l'iniziale e l'icona arriva da sola alla prima apertura ([dev.cantacard.image.SiteIconRefresher]).
 */
fun CantaCardApp.addIncoming(selected: List<Incoming>): List<Card> {
    val now = System.currentTimeMillis()
    val added = selected.mapIndexed { i, item ->
        Card(
            id = Card.newId(),
            name = item.name,
            number = item.shared.number,
            formatName = item.shared.format.name,
            color = item.color,
            storeId = item.shared.storeId,
            // Nello stesso ordine dell'elenco tra le "Usate di recente".
            createdAt = now - i,
        )
    }
    cards.addAll(added)
    appScope.launch(Dispatchers.IO) {
        selected.zip(added).forEach { (item, card) ->
            try {
                addIcon(card, item.store ?: return@forEach, automaticColor = item.shared.color == null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SharedCards", "Icona non scaricata", e)
            }
        }
    }
    return added
}

private suspend fun CantaCardApp.addIcon(card: Card, store: Store, automaticColor: Boolean) {
    val temp = images.newTemp("webp")
    val bitmap = when {
        StoreSymbols.isKnown(store.symbol) -> StoreSymbols.render(this, store.symbol)?.also { Bitmaps.writeWebp(it, temp) }
        !store.domain.isNullOrBlank() -> siteIcons.get(store.domain, iconUrl = store.icon)?.let { file ->
            file.copyTo(temp, overwrite = true)
            Bitmaps.decodeFile(temp)
        }
        else -> null
    }
    if (bitmap == null || ImageStore.isPhoto(bitmap.width, bitmap.height)) {
        temp.delete()
        return
    }
    val color = if (automaticColor) IconColors.dominant(bitmap, store.color) ?: card.color else null
    val name = images.commit(card.id, temp)
    // Solo se intanto la tessera non ha già un'immagine (scelta dall'utente).
    if (!cards.replaceSiteIcon(card.id, null, name, color)) images.delete(name)
}
