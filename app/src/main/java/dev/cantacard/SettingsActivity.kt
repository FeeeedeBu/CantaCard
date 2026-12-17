package dev.cantacard

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cantacard.data.CardQuery
import dev.cantacard.data.SortOrder
import dev.cantacard.nearby.NearbySource
import dev.cantacard.ui.CantaCardTheme
import dev.cantacard.ui.list.ReorderList
import dev.cantacard.ui.list.SortDialog
import dev.cantacard.ui.settings.NearbySettings
import dev.cantacard.ui.settings.SettingsHeader
import dev.cantacard.ui.settings.SettingsScreen
import dev.cantacard.ui.settings.SettingsState
import java.time.LocalDate

/**
 * Impostazioni (dal menu ⋮ della lista): ordine delle preferite e delle altre tessere con il
 * riordino a mano, backup, sincronizzazione, importazione e informazioni sull'app.
 */
class SettingsActivity : ComponentActivity() {

    /** Permesso di posizione precisa, riletto a ogni ritorno (si può cambiare dalle impostazioni di Android). */
    private var locationGranted by mutableStateOf(false)

    /** Fonte delle tessere vicine da accendere quando arriva il permesso (`null` = solo il permesso). */
    private var pendingSource: NearbySource? = null

    /** Chiesto solo quando l'utente attiva le tessere vicine: senza posizione precisa restano spente. */
    private val locationRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationGranted = app.nearby.locator.hasPermission()
        val source = pendingSource
        pendingSource = null
        when {
            locationGranted -> source?.let { app.nearby.setEnabled(it, true) }
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ->
                Toast.makeText(this, R.string.nearby_precise_needed, Toast.LENGTH_LONG).show()
            else -> Toast.makeText(this, R.string.nearby_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        locationGranted = app.nearby.locator.hasPermission()
    }

    private fun requestLocation(source: NearbySource? = null) {
        pendingSource = source
        // Android 12+: la posizione precisa si chiede sempre insieme a quella approssimativa.
        locationRequest.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val app = app
        val prefs = app.listPrefs
        val repository = app.cards

        setContent {
            CantaCardTheme {
                val backup = rememberBackupActions()
                val cards by repository.cards.collectAsState()
                val sortOrder by prefs.sortOrder.collectAsState()
                val favoritesOrder by prefs.favoritesOrder.collectAsState()
                val syncState by app.sync.state.collectAsState()
                var reordering by rememberSaveable { mutableStateOf(false) }
                var sortDialog by rememberSaveable { mutableStateOf(false) }
                var syncDialog by rememberSaveable { mutableStateOf(false) }
                var forgetDialog by rememberSaveable { mutableStateOf(false) }
                val nearby = app.nearby
                val storesEnabled by nearby.storesEnabled.collectAsState()
                val learnedEnabled by nearby.learnedEnabled.collectAsState()
                val storesStatus by nearby.stores.status.collectAsState()
                val newsUnseen by app.news.unseen.collectAsState()
                val storeLogos by app.storeLogos.enabled.collectAsState()
                val showWhenLocked by app.listPrefs.showWhenLocked.collectAsState()
                // Il file delle posizioni si legge solo qui (per il numero di negozi), non all'apertura.
                LaunchedEffect(storesEnabled) { if (storesEnabled) nearby.stores.load() }
                val active = remember(cards) { cards?.filterNot { it.archived }.orEmpty() }
                val favoritesManual = favoritesOrder == SortOrder.MANUAL
                val othersManual = sortOrder == SortOrder.MANUAL

                if (reordering) {
                    BackHandler { reordering = false }
                    val sorted = remember(active) { CardQuery.sorted(active, SortOrder.MANUAL) }
                    val title = if (othersManual) R.string.reorder_menu else R.string.reorder_favorites_menu
                    Column(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        SettingsHeader(stringResource(title)) { reordering = false }
                        ReorderList(
                            favorites = if (favoritesManual) sorted.filter { it.favorite } else emptyList(),
                            others = if (othersManual) sorted.filterNot { it.favorite } else emptyList(),
                            onMove = { group, from, to -> repository.setRanks(CardQuery.reorder(group, from, to)) },
                        )
                    }
                } else {
                    SettingsScreen(
                        state = SettingsState(
                            favoritesOrder = favoritesOrder,
                            sortOrder = sortOrder,
                            favoriteCount = active.count { it.favorite },
                            hasCards = active.isNotEmpty(),
                            sync = syncState,
                            versionName = BuildConfig.VERSION_NAME,
                            nearby = NearbySettings(
                                storesEnabled = storesEnabled,
                                learnedEnabled = learnedEnabled,
                                permission = locationGranted,
                                stores = storesStatus,
                                learnedPlaces = cards.orEmpty().sumOf { it.places.size },
                            ),
                            newsUnseen = newsUnseen,
                            storeLogos = storeLogos,
                            showWhenLocked = showWhenLocked,
                        ),
                        onBack = ::finish,
                        onSort = { sortDialog = true },
                        onReorder = { reordering = true },
                        onSync = { syncDialog = true },
                        onExport = backup::export,
                        onRestore = backup::restore,
                        onImport = backup::importFromApp,
                        onReport = ::reportProblem,
                        // Nella variante "play" niente link al repo GitHub, da cui si arriva agli APK
                        // (scelta dell'utente del 10/12/2026): la riga mostra solo versione e licenza.
                        onSource = if (BuildConfig.SOURCE_LINK) {
                            { openLink(Uri.parse(REPO_URL)) }
                        } else {
                            null
                        },
                        // Informativa sulla privacy nel sito (richiesta da Google Play anche dentro l'app),
                        // nella lingua dell'interfaccia.
                        onPrivacy = { openLink(Uri.parse(getString(R.string.privacy_url))) },
                        onNews = { startActivity(Intent(this@SettingsActivity, NewsActivity::class.java)) },
                        onNearbyToggle = { source, on ->
                            when {
                                !on -> nearby.setEnabled(source, false)
                                locationGranted -> nearby.setEnabled(source, true)
                                else -> requestLocation(source)
                            }
                        },
                        onNearbyPermission = { requestLocation() },
                        onNearbyRetry = nearby::retryDownload,
                        onForgetPlaces = { forgetDialog = true },
                        onOsmCopyright = { openLink(Uri.parse(OSM_COPYRIGHT_URL)) },
                        onStoreLogosToggle = app.storeLogos::setEnabled,
                        onShowWhenLockedToggle = { on ->
                            app.listPrefs.setShowWhenLocked(on)
                            // Android 13+: propone di aggiungere il riquadro alla tendina (se c'è già,
                            // il sistema non chiede niente).
                            if (on) CardTileService.requestAdd(this@SettingsActivity)
                        },
                    )
                }

                if (sortDialog) {
                    SortDialog(
                        favoritesOrder = favoritesOrder,
                        othersOrder = sortOrder,
                        onFavoritesOrder = { app.changeOrder(favorites = true, it) },
                        onOthersOrder = { app.changeOrder(favorites = false, it) },
                        onDismiss = { sortDialog = false },
                    )
                }

                if (syncDialog) SyncSettingsDialog(backup) { syncDialog = false }

                if (forgetDialog) {
                    AlertDialog(
                        onDismissRequest = { forgetDialog = false },
                        title = { Text(stringResource(R.string.nearby_forget_confirm_title)) },
                        text = { Text(stringResource(R.string.nearby_forget_confirm_body)) },
                        confirmButton = {
                            TextButton(onClick = {
                                forgetDialog = false
                                repository.forgetPlaces(LocalDate.now().toEpochDay())
                            }) { Text(stringResource(R.string.nearby_forget_action)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { forgetDialog = false }) { Text(stringResource(R.string.action_cancel)) }
                        },
                    )
                }

                RestorePrompt()
            }
        }
    }

    /**
     * "Segnala un problema": apre nel browser una nuova segnalazione su GitHub con versione dell'app,
     * di Android e modello del telefono già scritti (niente dati personali, li vede l'utente prima
     * di inviare). Nessun invio automatico.
     */
    private fun reportProblem() {
        val body = getString(
            R.string.report_body,
            BuildConfig.VERSION_NAME,
            Build.VERSION.RELEASE,
            Build.VERSION.SDK_INT,
            "${Build.MANUFACTURER} ${Build.MODEL}",
        )
        openLink(Uri.parse(ISSUES_URL).buildUpon().appendQueryParameter("body", body).build())
    }

    private fun openLink(uri: Uri) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.update_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    private companion object {
        const val REPO_URL = "https://github.com/LoLler111/CantaCard"
        const val ISSUES_URL = "$REPO_URL/issues/new"
        const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"
    }
}
