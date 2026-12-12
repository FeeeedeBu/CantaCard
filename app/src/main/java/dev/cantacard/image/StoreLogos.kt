package dev.cantacard.image

import android.content.Context
import android.content.SharedPreferences
import dev.cantacard.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Loghi dei negozi nella scelta del negozio (scelta dell'utente del 12/12/2026): si scaricano da
 * soli dai siti dei negozi **che compaiono sullo schermo**, mai tutti insieme, e finiscono nella
 * stessa cache per dominio delle icone delle tessere ([SiteIconCache], 30 giorni): scegliendo poi
 * il negozio l'icona c'è già, anche senza rete. Acceso di default, si spegne nelle impostazioni;
 * spento, si mostrano solo i loghi già in cache.
 *
 * - Al massimo [PARALLEL] download insieme.
 * - Un sito che non dà un'icona (anti-bot, solo SVG...) si riprova dopo [RETRY_MS], non a ogni
 *   apertura della scelta del negozio.
 * - Nessun aggiramento delle protezioni dei siti: stesse regole di [SiteIconFetcher].
 */
class StoreLogos(private val context: Context, private val icons: SiteIconCache) {

    private val prefs: SharedPreferences by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val _enabled by lazy { MutableStateFlow(prefs.getBoolean(KEY_ENABLED, DEFAULT_ENABLED)) }
    private val semaphore = Semaphore(PARALLEL)

    /** Download dei loghi acceso (letto la prima volta dalle preferenze: non dal thread principale all'avvio). */
    val enabled: StateFlow<Boolean> get() = _enabled.asStateFlow()

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
    }

    /** Dove sta il logo di [store] nella cache, senza toccare il disco; `null` se non ha un sito. */
    fun file(store: Store): File? = domain(store)?.let(icons::file)

    /**
     * Logo di [store] recente: dalla cache se ha meno di 30 giorni, altrimenti scaricato dal sito
     * (se il download è acceso e il sito non ha fallito da poco). `null` se non c'è o non serve
     * scaricarlo: chi chiama mostra intanto la copia vecchia, se c'è.
     */
    suspend fun fetch(store: Store): File? = withContext(Dispatchers.IO) {
        val domain = domain(store) ?: return@withContext null
        fresh(domain)?.let { return@withContext it }
        if (!_enabled.value) return@withContext null
        if (System.currentTimeMillis() < prefs.getLong(domain, 0L)) return@withContext null
        semaphore.withPermit {
            // Nel frattempo può averlo scaricato un'altra riga (stesso dominio) o il modulo.
            fresh(domain)?.let { return@withPermit it }
            icons.get(domain, iconUrl = store.icon)
            val file = fresh(domain)
            if (file == null) {
                prefs.edit().putLong(domain, System.currentTimeMillis() + RETRY_MS).apply()
            } else if (prefs.contains(domain)) {
                prefs.edit().remove(domain).apply()
            }
            file
        }
    }

    private fun fresh(domain: String): File? =
        icons.cached(domain)?.takeIf { SiteIconCache.isFresh(it.lastModified(), System.currentTimeMillis()) }

    private fun domain(store: Store): String? =
        store.domain?.trim()?.takeIf { it.isNotEmpty() && store.symbol == null }

    companion object {
        private const val PREFS = "store_logos"
        private const val KEY_ENABLED = "enabled"
        private const val DEFAULT_ENABLED = true
        private const val PARALLEL = 3
        private val RETRY_MS = TimeUnit.DAYS.toMillis(7)
    }
}
