package dev.cantacard

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.cantacard.nearby.Nearby
import dev.cantacard.nearby.NearbySource
import dev.cantacard.ui.CantaCardTheme
import dev.cantacard.ui.list.CardListScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /**
     * Permesso di posizione precisa chiesto dall'invito "Qui vicino" (mai all'avvio). Concesso: la
     * riga si calcola subito. Negato, o solo approssimativo: "Negozi delle catene" si spegne, così
     * l'invito non torna a ogni apertura (si riaccende dalle impostazioni).
     */
    private val locationRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val app = app
        if (app.nearby.locator.hasPermission()) {
            app.appScope.launch(Dispatchers.IO) { app.nearby.onListStart() }
        } else {
            app.nearby.setEnabled(NearbySource.STORES, false)
            val message = if (result[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
                R.string.nearby_precise_needed
            } else {
                R.string.nearby_invite_off
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Finita la schermata di avvio verde (Theme.CantaCard.Launch), torna lo sfondo normale.
        setTheme(R.style.Theme_CantaCard)
        // Intestazione sempre scura (gradiente del marchio): icone di sistema chiare in alto.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val repository = app.cards
        setContent {
            CantaCardTheme {
                val backup = rememberBackupActions()
                var showSync by rememberSaveable { mutableStateOf(false) }
                val update by app.updater.available.collectAsState()
                val sortOrder by app.listPrefs.sortOrder.collectAsState()
                val favoritesOrder by app.listPrefs.favoritesOrder.collectAsState()
                val nearby by app.nearbyCards.collectAsState()
                val newsUnseen by app.news.unseen.collectAsState()

                CardListScreen(
                    repository = repository,
                    sortOrder = sortOrder,
                    favoritesOrder = favoritesOrder,
                    onSortChange = { app.changeOrder(favorites = false, it) },
                    onFavoritesOrderChange = { app.changeOrder(favorites = true, it) },
                    onImport = backup::importFromApp,
                    onOpen = { card -> startActivity(ShowCardActivity.intent(this, card.id, fromList = true)) },
                    onAdd = { startActivity(StorePickerActivity.add(this)) },
                    onRestore = backup::restore,
                    onSync = { showSync = true },
                    onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                    update = update,
                    onUpdate = { release -> openUpdate(release.apkUrl) },
                    nearbyIds = nearby.ids,
                    nearbyHideable = nearby.hideable,
                    onHideNearby = { card -> app.nearby.hideHere(card.id) },
                    nearbyInvite = nearby.invite,
                    // Android 12+: la posizione precisa si chiede sempre insieme a quella approssimativa.
                    onNearbyEnable = {
                        locationRequest.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                        )
                    },
                    onNearbyDismiss = { app.nearby.setEnabled(NearbySource.STORES, false) },
                    newsUnseen = newsUnseen,
                    undo = app.undo,
                    onTrash = { startActivity(Intent(this, TrashActivity::class.java)) },
                    onShareCards = { startActivity(Intent(this, ShareCardsActivity::class.java)) },
                )

                if (showSync) SyncSettingsDialog(backup) { showSync = false }
                RestorePrompt()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Fuori dal thread principale: legge le preferenze della sincronizzazione e, se attiva,
        // rilegge il file poco dopo l'apertura (la lista si mostra comunque subito).
        val app = app
        app.appScope.launch(Dispatchers.IO) { app.sync.onAppOpen() }
        // Tessere vicine (se attivate): la riga "Qui vicino" compare appena arriva la posizione.
        Nearby.clearIfStale(app.nearbyCards)
        app.appScope.launch(Dispatchers.IO) { app.nearby.onListStart() }
        // Una volta per avvio, in background: se c'è una versione nuova compare una riga nella lista.
        // Solo nella variante "github": nella "play" aggiorna Google Play (e R8 toglie il controllo).
        if (BuildConfig.UPDATE_CHECK) app.updater.checkOnStart()
    }

    override fun onStop() {
        super.onStop()
        val app = app
        app.appScope.launch(Dispatchers.IO) { app.nearby.onListStop() }
    }

    /** Il download e l'installazione li fanno il browser e Android: l'app non installa niente. */
    private fun openUpdate(apkUrl: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.update_no_browser, Toast.LENGTH_LONG).show()
        }
    }
}
