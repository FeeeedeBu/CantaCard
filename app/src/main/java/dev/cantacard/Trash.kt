package dev.cantacard

import android.os.SystemClock
import dev.cantacard.data.Backup
import dev.cantacard.data.Card
import dev.cantacard.data.imageFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** Elimina per sempre le tessere del cestino scelte da [select], con le loro immagini. */
suspend fun CantaCardApp.purgeTrash(select: (Card) -> Boolean) = deleteImagesOf(cards.purge(select))

/** Elimina per sempre le tessere nel cestino da più di 30 giorni (all'avvio, in background). */
suspend fun CantaCardApp.purgeExpiredTrash() = deleteImagesOf(cards.purgeExpired())

private suspend fun CantaCardApp.deleteImagesOf(gone: List<Card>) {
    if (gone.isEmpty()) return
    withContext(Dispatchers.IO) {
        Backup.deleteUnusedImages(gone.flatMap { it.imageFiles() }, cards.all.value.orEmpty(), images)
    }
}

/**
 * "Annulla" dopo Elimina o Archivia nella schermata della tessera. La schermata si chiude subito e
 * la lista, se ci si torna entro [FRESH_MS], mostra la barra con "Annulla" (una volta sola).
 */
class Undo(private val clock: () -> Long = SystemClock::elapsedRealtime) {

    enum class Kind { TRASHED, ARCHIVED }

    /** [card] com'era prima dell'azione. */
    class Action(val kind: Kind, val card: Card, val at: Long)

    private val _pending = MutableStateFlow<Action?>(null)
    val pending: StateFlow<Action?> = _pending.asStateFlow()

    fun offer(kind: Kind, card: Card) {
        _pending.value = Action(kind, card, clock())
    }

    /** Toglie [action] da quelle da offrire: `true` se è ancora abbastanza recente da mostrarla. */
    fun take(action: Action): Boolean =
        _pending.compareAndSet(action, null) && clock() - action.at <= FRESH_MS

    companion object {
        const val FRESH_MS = 10_000L
    }
}
