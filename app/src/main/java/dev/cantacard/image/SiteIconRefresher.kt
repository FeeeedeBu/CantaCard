package dev.cantacard.image

import android.content.SharedPreferences
import android.graphics.Bitmap
import android.util.Log
import dev.cantacard.data.Card
import dev.cantacard.data.CardColors
import dev.cantacard.data.CardRepository
import dev.cantacard.data.CatalogRepository
import dev.cantacard.data.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Icone dei negozi riscaricate da sole quando si apre una tessera (scelta dell'utente), in
 * background: la tessera si mostra subito e senza rete resta l'icona di prima.
 *
 * - Al massimo una volta alla settimana per negozio ([SUCCESS_INTERVAL_MS]); se il sito non
 *   risponde si riprova dopo un giorno ([FAILURE_INTERVAL_MS]), così una cassa senza campo non
 *   blocca l'aggiornamento per una settimana.
 * - Si aggiornano solo le tessere del negozio con l'icona scaricata dal sito ([Card.siteIcon]) o
 *   ancora senza immagine; mai le foto né le immagini scelte a mano. Le tessere salvate prima della
 *   0.4.3 non hanno il segno: la loro icona conta come scaricata se è uguale alla copia nella cache
 *   delle icone ([SiteIconCache]), altrimenti resta com'è.
 * - Se il catalogo cambia il logo del negozio (campo `icon`), si riscarica alla prima apertura,
 *   senza aspettare la settimana ([SiteIconCache.sameSource]).
 * - Con l'icona nuova anche il colore automatico segue il logo; uno scelto a mano resta.
 */
class SiteIconRefresher(
    private val cards: CardRepository,
    private val images: ImageStore,
    private val catalog: CatalogRepository,
    private val icons: SiteIconCache,
    private val prefs: SharedPreferences,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /** Da chiamare quando la tessera [id] viene aperta. */
    suspend fun onCardShown(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                refresh(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Mai un crash per un'icona: si riproverà alla prossima apertura utile.
                Log.w(TAG, "Icona non aggiornata", e)
            }
        }
    }

    private suspend fun refresh(id: String) {
        val card = cards.find(id) ?: return
        val store = catalog.catalog.filterNotNull().first().find(card.storeId) ?: return
        val domain = store.domain?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val now = clock()
        // Logo del catalogo cambiato (campo `icon`): si riscarica subito, senza aspettare la
        // settimana, ma una volta sola per indirizzo (se il sito non risponde vale il giorno di attesa).
        val iconKey = ICON_KEY_PREFIX + domain
        val newLogo = !icons.sameSource(domain, store.icon) && prefs.getString(iconKey, null) != store.icon.orEmpty()
        if (!newLogo && !isDue(prefs.getLong(domain, 0L), now)) return

        // Tessere del negozio da aggiornare, decise prima di scaricare: dopo, la cache è già nuova.
        val cached by lazy { icons.cached(domain)?.let(Bitmaps::decodeFile) }
        val targets = cards.cards.value.orEmpty().filter { it.storeId == store.id && isTarget(it) { cached } }
        if (targets.isEmpty()) return

        val file = icons.get(domain, refresh = true, iconUrl = store.icon)
        prefs.edit()
            .putLong(domain, nextAttempt(now, success = file != null))
            .putString(iconKey, store.icon.orEmpty())
            .apply()
        val fresh = file?.let(Bitmaps::decodeFile) ?: return
        if (ImageStore.isPhoto(fresh.width, fresh.height)) return
        targets.forEach { apply(it, store, file, fresh) }
    }

    /** La tessera ha un'icona scaricata dal sito (o nessuna immagine) da tenere aggiornata. */
    private fun isTarget(card: Card, cached: () -> Bitmap?): Boolean = when (kind(card)) {
        Kind.AUTOMATIC -> true
        Kind.UNKNOWN -> {
            val own = card.image?.let { Bitmaps.decodeFile(images.file(it)) }
            val icon = cached()
            own != null && icon != null && !ImageStore.isPhoto(own.width, own.height) && own.sameAs(icon)
        }
    }

    private suspend fun apply(card: Card, store: Store, file: File, fresh: Bitmap) {
        val old = card.image?.let { Bitmaps.decodeFile(images.file(it)) }
        if (old != null && ImageStore.isPhoto(old.width, old.height)) return
        if (old != null && old.sameAs(fresh)) {
            // Icona invariata: si segna solo come scaricata (tessere salvate prima della 0.4.3).
            if (!card.siteIcon) cards.replaceSiteIcon(card.id, card.image, card.image, null)
            return
        }
        val colorWasAutomatic = card.color in CardColors.automaticWithoutIcon(card.name, store) ||
            (old != null && IconColors.dominant(old, store.color) == card.color)
        val color = if (colorWasAutomatic) {
            IconColors.dominant(fresh, store.color) ?: store.color ?: CardColors.forName(card.name)
        } else {
            null
        }
        val temp = images.newTemp("webp")
        file.copyTo(temp, overwrite = true)
        val name = images.commit(card.id, temp)
        if (cards.replaceSiteIcon(card.id, card.image, name, color)) {
            card.image?.let {
                ImageLoader.evict(images.file(it))
                images.delete(it)
            }
        } else {
            // La tessera è cambiata nel frattempo: l'icona nuova non serve.
            images.delete(name)
        }
    }

    enum class Kind {
        /** Icona scaricata dal sito o nessuna immagine: si aggiorna. */
        AUTOMATIC,

        /** Immagine senza il segno: si aggiorna solo se uguale all'icona nella cache. */
        UNKNOWN,
    }

    companion object {
        private const val TAG = "SiteIconRefresher"

        /** Chiave del logo del catalogo già provato per un dominio (le altre chiavi sono i domini). */
        private const val ICON_KEY_PREFIX = "icon:"

        val SUCCESS_INTERVAL_MS: Long = TimeUnit.DAYS.toMillis(7)
        val FAILURE_INTERVAL_MS: Long = TimeUnit.DAYS.toMillis(1)

        fun kind(card: Card): Kind =
            if (card.image == null || card.siteIcon) Kind.AUTOMATIC else Kind.UNKNOWN

        /**
         * È ora di riprovare: [next] è l'ora del prossimo tentativo salvata (0 = mai provato). Un
         * [next] troppo lontano (orologio del telefono spostato indietro) non blocca per sempre.
         */
        fun isDue(next: Long, now: Long): Boolean = now >= next || next - now > SUCCESS_INTERVAL_MS

        fun nextAttempt(now: Long, success: Boolean): Long =
            now + if (success) SUCCESS_INTERVAL_MS else FAILURE_INTERVAL_MS
    }
}
