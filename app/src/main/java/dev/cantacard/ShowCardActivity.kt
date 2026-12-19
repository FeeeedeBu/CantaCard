package dev.cantacard

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.cantacard.data.Card
import dev.cantacard.data.CardColors
import dev.cantacard.data.CardQuery
import dev.cantacard.data.CodeFormat
import dev.cantacard.data.PersonalData
import dev.cantacard.data.SharedCard
import dev.cantacard.image.IconColors
import dev.cantacard.image.ImageLoader
import dev.cantacard.data.SortOrder
import dev.cantacard.shortcuts.CardShortcuts
import dev.cantacard.ui.CantaCardTheme
import dev.cantacard.ui.card.ShareLink
import dev.cantacard.ui.card.ShowCardScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Mostra una tessera da far leggere in cassa. Activity separata e leggera, apribile anche da
 * shortcut, widget e riquadro delle impostazioni rapide: luminosità al massimo e schermo acceso
 * valgono solo per questa finestra e si ripristinano da soli quando si chiude.
 *
 * Scorrendo a destra e a sinistra si passa alle altre tessere, nello stesso ordine della lista
 * (fissato all'apertura: le aperture non rimescolano le pagine). Da una tessera archiviata si
 * scorrono le archiviate.
 *
 * [LockedCardActivity] è la stessa schermata sopra il blocco dello schermo (dal riquadro rapido,
 * se l'utente l'ha permesso): solo da guardare, senza le tessere personali.
 */
open class ShowCardActivity : ComponentActivity() {

    /** Mostrata sopra il blocco dello schermo: niente modifiche, niente tessere personali. */
    protected open val overLockScreen: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        // Sfondo sempre bianco anche col tema scuro: icone di sistema scure.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val locked = overLockScreen
        if (locked) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                setShowWhenLocked(true)
            } else {
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        }

        // Aperta dall'icona «Tessere» (scorciatoia della schermata di blocco o elenco delle app):
        // sopra il blocco solo se l'utente l'ha permesso, altrimenti (o a telefono sbloccato) la
        // schermata normale, con lo sblocco se serve.
        if (locked && !intent.getBooleanExtra(EXTRA_FIRST, false) &&
            (!isKeyguardLocked() || !app.listPrefs.showWhenLocked.value)
        ) {
            unlockThenShow()
            return
        }

        val requestedId = intent.getStringExtra(EXTRA_CARD_ID)
        val fromList = intent.getBooleanExtra(EXTRA_FROM_LIST, false)
        if (requestedId == null && !locked && !intent.getBooleanExtra(EXTRA_FIRST, false)) {
            finish()
            return
        }
        val repository = app.cards
        // Sopra il blocco serve il catalogo per riconoscere le tessere personali (letto in un attimo).
        val catalogs = if (locked) app.catalog.catalog else null
        val sortOrder = app.listPrefs.sortOrder.value
        val favoritesOrder = app.listPrefs.favoritesOrder.value
        val canPin = CardShortcuts.canPin(this)

        setContent {
            val cards by repository.cards.collectAsState()
            val catalog = catalogs?.collectAsState()?.value
            // Ordine delle pagine, deciso una volta sola (resiste alla rotazione).
            var pages by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
            // Tessere già contate come usate in questa apertura.
            var used by rememberSaveable { mutableStateOf(ArrayList<String>()) }
            val loaded = cards
            if (loaded != null && pages == null && (!locked || catalog != null)) {
                pages = if (locked) {
                    CardQuery.lockScreen(loaded, sortOrder, favoritesOrder) {
                        PersonalData.isPersonal(it.number, catalog?.find(it.storeId))
                    }.mapTo(ArrayList()) { it.id }
                } else {
                    pagesFor(loaded, requestedId, sortOrder, favoritesOrder)
                }
            }
            val ids = pages ?: return@setContent
            if (ids.isEmpty()) {
                LaunchedEffect(Unit) {
                    if (locked) unlockThenShow() else {
                        // Riquadro rapido senza tessere: si apre la lista per aggiungerne una.
                        startActivity(Intent(this@ShowCardActivity, MainActivity::class.java))
                        finish()
                    }
                }
                return@setContent
            }
            val start = requestedId?.let(ids::indexOf)?.coerceAtLeast(0) ?: 0
            val pager = rememberPagerState(initialPage = start) { ids.size }

            LaunchedEffect(pager.settledPage) {
                val id = ids[pager.settledPage]
                if (id !in used) {
                    used = ArrayList(used + id)
                    repository.markUsed(id)
                    CardShortcuts.reportUsed(this@ShowCardActivity, id)
                    // Tessere vicine (se attivate): annota dove è stata aperta. Fuori dal thread
                    // principale; chiusa la tessera si smette di aspettare la posizione.
                    lifecycleScope.launch(Dispatchers.IO) { app.nearby.onCardShown(id, lifecycleScope) }
                    // Icona del negozio riscaricata in background (al massimo una volta alla
                    // settimana): continua anche se la tessera si chiude subito.
                    app.appScope.launch { app.siteIconRefresher.onCardShown(id) }
                }
            }
            val current = loaded?.firstOrNull { it.id == ids[pager.currentPage] }
            // Tessera inesistente (eliminata, o shortcut vecchia): si chiude.
            LaunchedEffect(loaded != null && current == null) {
                if (loaded != null && current == null && !isFinishing) {
                    Toast.makeText(this@ShowCardActivity, R.string.card_not_found, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
            CantaCardTheme {
                HorizontalPager(state = pager, beyondViewportPageCount = 0, key = { ids[it] }) { page ->
                    val card = loaded?.firstOrNull { it.id == ids[page] } ?: return@HorizontalPager
                    ShowCardScreen(
                        card = card,
                        isCurrent = page == pager.currentPage,
                        readOnly = locked,
                        onBack = ::finish,
                        onToggleFavorite = { repository.toggleFavorite(card.id) },
                        onEdit = { startActivity(EditCardActivity.edit(this@ShowCardActivity, card.id)) },
                        // Nel cestino per 30 giorni (le immagini restano fino all'eliminazione definitiva).
                        onDelete = {
                            repository.trash(card.id)
                            app.undo.offer(Undo.Kind.TRASHED, card)
                            if (!fromList) Toast.makeText(this@ShowCardActivity, R.string.trashed_done, Toast.LENGTH_SHORT).show()
                            finish()
                        },
                        onArchive = { archived ->
                            repository.setArchived(card.id, archived)
                            if (archived) {
                                app.undo.offer(Undo.Kind.ARCHIVED, card)
                                if (!fromList) Toast.makeText(this@ShowCardActivity, R.string.archived_done, Toast.LENGTH_SHORT).show()
                                finish()
                            } else {
                                Toast.makeText(this@ShowCardActivity, R.string.unarchived_done, Toast.LENGTH_SHORT).show()
                            }
                        },
                        isSynced = { app.sync.state.value.enabled },
                        onPin = if (canPin) {
                            { CardShortcuts.requestPin(this@ShowCardActivity, card, app.images) }
                        } else {
                            null
                        },
                        shareLink = card.format?.let { format ->
                            suspend {
                                // Provata la condivisione: niente più "Nuovo" nel menu.
                                app.news.markShareUsed()
                                buildShareLink(card, format)
                            }
                        },
                        isShareNew = { app.news.isShareNew() },
                    )
                }
            }
        }
    }

    /**
     * Sopra il blocco non c'è niente da mostrare (solo tessere personali, o nessuna): si chiede lo
     * sblocco e poi si apre la schermata normale, come faceva il riquadro prima.
     */
    private fun isKeyguardLocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun unlockThenShow() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isKeyguardLocked) {
            startActivity(first(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                startActivity(first(this@ShowCardActivity).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }

            override fun onDismissCancelled() = finish()

            override fun onDismissError() = finish()
        })
    }

    /**
     * Link di "Condividi". Il colore va nel link solo se scelto a mano: quello automatico chi riceve
     * lo calcola da sé (dall'icona del negozio, dal catalogo o dal nome), come per le sue tessere.
     */
    private suspend fun buildShareLink(card: Card, format: CodeFormat): ShareLink = withContext(Dispatchers.Default) {
        // Si aspetta il catalogo (letto in un attimo): serve per il colore e per l'avviso sui dati personali.
        val store = app.catalog.catalog.filterNotNull().first().find(card.storeId)
        val automatic = card.color in CardColors.automaticWithoutIcon(card.name, store) ||
            card.image?.let { IconColors.of(ImageLoader.load(app.images.file(it)), store?.color) } == card.color
        SharedCard(
            storeId = card.storeId,
            name = card.name,
            number = card.number,
            format = format,
            color = card.color.takeUnless { automatic },
        ).toLink().let { ShareLink(it, PersonalData.isPersonal(card.number, store)) }
    }

    companion object {
        const val EXTRA_CARD_ID = "dev.cantacard.extra.CARD_ID"
        internal const val EXTRA_FIRST_CARD = "dev.cantacard.extra.FIRST_CARD"
        private const val EXTRA_FIRST = EXTRA_FIRST_CARD

        /** Aperta dalla lista: dopo Elimina o Archivia l'"Annulla" lo mostra la lista, senza avvisi qui. */
        private const val EXTRA_FROM_LIST = "dev.cantacard.extra.FROM_LIST"

        fun intent(context: Context, cardId: String, fromList: Boolean = false): Intent =
            Intent(context, ShowCardActivity::class.java)
                .putExtra(EXTRA_CARD_ID, cardId)
                // Solo se serve: scorciatoie e widget restano con gli intent di prima.
                .apply { if (fromList) putExtra(EXTRA_FROM_LIST, true) }

        /** La prima tessera della lista (preferite, poi le altre), per il riquadro rapido. */
        fun first(context: Context): Intent =
            Intent(context, ShowCardActivity::class.java).putExtra(EXTRA_FIRST, true)

        /**
         * Id delle pagine: le tessere attive (o le archiviate, se si apre un'archiviata) nell'ordine
         * della lista. Una tessera richiesta che non c'è dà un elenco con solo lei (si chiuderà).
         */
        internal fun pagesFor(
            cards: List<Card>,
            requestedId: String?,
            order: SortOrder,
            favoritesOrder: SortOrder = order,
        ): ArrayList<String> {
            val requested = requestedId?.let { id -> cards.firstOrNull { it.id == id } }
            if (requestedId != null && requested == null) return arrayListOf(requestedId)
            val archived = requested?.archived == true
            val pool = CardQuery.sorted(cards.filter { it.archived == archived }, order, favoritesOrder)
            return pool.mapTo(ArrayList()) { it.id }
        }
    }
}

/**
 * La schermata della tessera sopra il blocco dello schermo, aperta dal riquadro rapido col telefono
 * bloccato o dall'icona «Tessere» ([LockScreenIcon], da mettere tra le scorciatoie della schermata
 * di blocco), se l'utente l'ha permesso nelle impostazioni. Task suo, fuori dai recenti: non porta
 * in primo piano una tessera o un modulo aperti prima, che resterebbero dietro il blocco.
 */
class LockedCardActivity : ShowCardActivity() {
    override val overLockScreen: Boolean = true

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, LockedCardActivity::class.java)
                .putExtra(ShowCardActivity.EXTRA_FIRST_CARD, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}
