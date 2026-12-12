package dev.cantacard.ui.store

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import dev.cantacard.app
import dev.cantacard.data.Store
import dev.cantacard.image.ImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Logo di [store] per la scelta del negozio: subito la copia in cache (anche vecchia), poi, se manca
 * o ha più di 30 giorni, quella scaricata dal sito ([dev.cantacard.image.StoreLogos]). Il download
 * parte solo per le righe che restano sullo schermo per un attimo: scorrendo veloce si annulla.
 * `null` = nessun logo (si mostra l'iniziale).
 */
@Composable
fun rememberStoreLogo(store: Store): ImageBitmap? {
    val logos = LocalContext.current.app.storeLogos
    val file = remember(store.id, store.domain) { logos.file(store) }
    val logo by produceState(initialValue = file?.let(ImageLoader::cached)?.bitmap, store.id, file) {
        if (file == null) return@produceState
        val loadedAt = withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.lastModified() }
        if (loadedAt != null) value = ImageLoader.load(file)?.bitmap
        delay(FETCH_DELAY_MS)
        val fresh = logos.fetch(store) ?: return@produceState
        val modified = withContext(Dispatchers.IO) { fresh.lastModified() }
        if (modified != loadedAt) {
            // Stesso file riscritto: la copia in memoria è quella vecchia.
            ImageLoader.evict(fresh)
            value = ImageLoader.load(fresh)?.bitmap
        }
    }
    return logo
}

/** Attesa prima del download: le righe che passano scorrendo veloce non scaricano niente. */
private const val FETCH_DELAY_MS = 400L
