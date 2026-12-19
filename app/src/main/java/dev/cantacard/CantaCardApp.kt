package dev.cantacard

import android.app.Application
import android.content.Context
import dev.cantacard.data.Backup
import dev.cantacard.data.Sync
import dev.cantacard.data.CardRepository
import dev.cantacard.data.CardStore
import dev.cantacard.data.CatalogRepository
import dev.cantacard.image.ImageStore
import dev.cantacard.image.SiteIconCache
import dev.cantacard.image.SiteIconRefresher
import dev.cantacard.image.StoreLogos
import dev.cantacard.news.NewsPrefs
import dev.cantacard.nearby.Nearby
import dev.cantacard.nearby.NearbyRow
import dev.cantacard.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Contenitore delle dipendenze (DI manuale, niente framework). */
class CantaCardApp : Application() {

    val appScope = CoroutineScope(SupervisorJob())

    val cards: CardRepository by lazy {
        CardRepository(CardStore(File(filesDir, "cards.json")), appScope)
    }

    /** File delle immagini delle tessere (definitive e provvisorie). */
    val images: ImageStore by lazy { ImageStore(this) }

    /** Backup e ripristino su file (creato solo quando si usa il menu). */
    val backup: Backup by lazy { Backup(this, cards, images) }

    /** Sincronizzazione tra telefoni (creata alla prima apertura della lista, fuori dal thread principale). */
    val sync: Sync by lazy { Sync(this, cards, images, appScope) }

    /** "Annulla" dopo Elimina o Archivia, mostrato dalla lista. */
    val undo = Undo()

    /** Scorciatoie e widget allineati alle tessere. */
    private val quickAccess by lazy { QuickAccess(this, cards, images, listPrefs, appScope) }

    /** Letto solo quando serve (scelta del negozio, modulo), non all'avvio. */
    val catalog: CatalogRepository by lazy { CatalogRepository(this, appScope) }

    /** Ordine della lista (solo su questo telefono). */
    val listPrefs: ListPrefs by lazy { ListPrefs(this) }

    /** Novità già viste e funzioni nuove già usate (pallini ed etichette "Nuovo"). */
    val news: NewsPrefs by lazy { NewsPrefs(this) }

    /** Riga "Qui vicino" della lista, scritta da [nearby]. */
    val nearbyCards = MutableStateFlow(NearbyRow())

    /** Tessere vicine (facoltative): creato fuori dal thread principale, all'apertura della lista. */
    val nearby: Nearby by lazy { Nearby(this, cards, nearbyCards, appScope) { catalog } }

    /** Icone dei siti dei negozi, una per dominio (cache). */
    val siteIcons: SiteIconCache by lazy { SiteIconCache(File(cacheDir, "site-icons")) }

    /** Loghi nella scelta del negozio, scaricati dai siti dei negozi che compaiono sullo schermo. */
    val storeLogos: StoreLogos by lazy { StoreLogos(this, siteIcons) }

    /** Icone dei negozi riscaricate all'apertura delle tessere (al massimo una volta alla settimana). */
    val siteIconRefresher: SiteIconRefresher by lazy {
        SiteIconRefresher(
            cards = cards,
            images = images,
            catalog = catalog,
            icons = siteIcons,
            prefs = getSharedPreferences("site_icon_refresh", Context.MODE_PRIVATE),
        )
    }

    /** Controllo degli aggiornamenti dell'app (GitHub Releases). */
    val updater: AppUpdater by lazy { AppUpdater(appScope, cacheDir) }

    override fun onCreate() {
        super.onCreate()
        // Avvia subito la lettura in background, così la lista è pronta al primo frame utile.
        cards
        quickAccess.start()
        // Icona «Tessere» allineata all'impostazione (le preferenze possono tornare da un backup di
        // Android, lo stato dell'icona no). In background: non rallenta l'avvio.
        appScope.launch(Dispatchers.IO) { LockScreenIcon.setEnabled(this@CantaCardApp, listPrefs.showWhenLocked.value) }
        // Tessere nel cestino da più di 30 giorni: eliminate per sempre (dopo la lettura del file).
        appScope.launch(Dispatchers.IO) { purgeExpiredTrash() }
    }
}

val Context.app: CantaCardApp get() = applicationContext as CantaCardApp
