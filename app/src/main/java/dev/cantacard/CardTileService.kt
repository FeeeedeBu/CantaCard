package dev.cantacard

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.cantacard.data.CardQuery
import dev.cantacard.data.PersonalData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Riquadro "Tessere" nelle impostazioni rapide: un tocco dalla tendina e si apre la prima tessera
 * (preferite in cima), poi si scorre alle altre. Sotto il nome mostra quale tessera si aprirà.
 * Col telefono bloccato chiede lo sblocco, oppure, se l'utente l'ha permesso nelle impostazioni,
 * apre le tessere sopra il blocco ([LockedCardActivity]), tranne quelle personali.
 * Solo API del framework (TileService, API 24+).
 */
class CardTileService : TileService() {

    private var subtitleJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.state = Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.updateTile()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        // Le tessere si leggono in background; se arrivano dopo che la tendina si è chiusa, niente.
        subtitleJob = app.appScope.launch(Dispatchers.Main) {
            val cards = app.cards.cards.filterNotNull().first()
            val prefs = app.listPrefs
            val first = if (isLocked && prefs.showWhenLocked.value) {
                // La stessa tessera che si aprirà sopra il blocco (le personali restano fuori).
                val catalog = app.catalog.catalog.filterNotNull().first()
                CardQuery.lockScreen(cards, prefs.sortOrder.value, prefs.favoritesOrder.value) {
                    PersonalData.isPersonal(it.number, catalog.find(it.storeId))
                }.firstOrNull()
            } else {
                CardQuery.sorted(
                    cards.filterNot { it.archived },
                    prefs.sortOrder.value,
                    prefs.favoritesOrder.value,
                ).firstOrNull()
            }
            qsTile?.apply {
                subtitle = first?.name ?: getString(R.string.tile_subtitle_empty)
                updateTile()
            }
        }
    }

    override fun onStopListening() {
        subtitleJob?.cancel()
        subtitleJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        when {
            !isLocked -> open(ShowCardActivity.first(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            // Permesso dall'utente: tessere sopra il blocco, senza sblocco (solo da guardare).
            app.listPrefs.showWhenLocked.value -> open(LockedCardActivity.intent(this))
            // Altrimenti si chiede prima lo sblocco.
            else -> unlockAndRun { open(ShowCardActivity.first(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        /** Android 13+: propone di aggiungere il riquadro alla tendina (se c'è già, niente). */
        fun requestAdd(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
            val statusBar = context.getSystemService(StatusBarManager::class.java) ?: return
            statusBar.requestAddTileService(
                ComponentName(context, CardTileService::class.java),
                context.getString(R.string.tile_label),
                Icon.createWithResource(context, R.drawable.ic_card_back),
                context.mainExecutor,
            ) { }
        }
    }
}
