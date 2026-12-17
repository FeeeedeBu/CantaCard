package dev.cantacard.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cantacard.R
import dev.cantacard.data.SortOrder
import dev.cantacard.data.Sync
import dev.cantacard.nearby.NearbySource
import dev.cantacard.nearby.StorePlacesRepository
import dev.cantacard.ui.edit.FormSection
import dev.cantacard.ui.edit.sectionColor
import dev.cantacard.ui.news.NewsDot
import dev.cantacard.ui.headerColor
import dev.cantacard.ui.rememberFestive
import dev.cantacard.ui.snowflakes
import dev.cantacard.ui.list.sortLabel
import dev.cantacard.ui.list.whenText
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Stato delle tessere vicine per le impostazioni. */
data class NearbySettings(
    /** Punti vendita OpenStreetMap accesi. */
    val storesEnabled: Boolean,
    /** Luoghi imparati accesi. */
    val learnedEnabled: Boolean,
    /** Permesso di posizione precisa concesso. */
    val permission: Boolean,
    val stores: StorePlacesRepository.Status,
    /** Luoghi imparati in tutte le tessere. */
    val learnedPlaces: Int,
)

/** Cosa mostra la pagina delle impostazioni (tutto già letto dalla schermata). */
data class SettingsState(
    val favoritesOrder: SortOrder,
    val sortOrder: SortOrder,
    val favoriteCount: Int,
    val hasCards: Boolean,
    val sync: Sync.State,
    val versionName: String,
    val nearby: NearbySettings,
    /** Novità non ancora lette: pallino sulla riga "Novità". */
    val newsUnseen: Boolean = false,
    /** Loghi scaricati dai siti nella scelta del negozio. */
    val storeLogos: Boolean = true,
    /** Tessere dal riquadro rapido anche col telefono bloccato. */
    val showWhenLocked: Boolean = false,
)

/**
 * Impostazioni: ordine della lista e delle preferite, backup e sincronizzazione, informazioni.
 * Riquadri arrotondati come nel modulo della tessera.
 */
@Composable
fun SettingsScreen(
    state: SettingsState,
    onBack: () -> Unit,
    onSort: () -> Unit,
    onReorder: () -> Unit,
    onSync: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onImport: () -> Unit,
    onReport: () -> Unit,
    onSource: (() -> Unit)?,
    onPrivacy: () -> Unit,
    onNews: () -> Unit,
    onNearbyToggle: (NearbySource, Boolean) -> Unit,
    onNearbyPermission: () -> Unit,
    onNearbyRetry: () -> Unit,
    onForgetPlaces: () -> Unit,
    onOsmCopyright: () -> Unit,
    onStoreLogosToggle: (Boolean) -> Unit = {},
    onShowWhenLockedToggle: (Boolean) -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsHeader(stringResource(R.string.settings_menu), onBack)
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            // Novità in cima, da sole: il pallino si vede appena si aprono le impostazioni.
            Surface(color = sectionColor(), shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    SettingRow(
                        icon = R.drawable.ic_new,
                        title = stringResource(R.string.news_title),
                        subtitle = stringResource(R.string.news_subtitle, state.versionName),
                        onClick = onNews,
                        trailing = if (state.newsUnseen) {
                            { NewsDot() }
                        } else {
                            null
                        },
                    )
                }
            }

            FormSection(icon = R.drawable.ic_sort, title = R.string.settings_section_list) {
                Column {
                    SettingRow(
                        icon = R.drawable.ic_star_outline,
                        title = stringResource(R.string.settings_sort_favorites),
                        subtitle = stringResource(sortLabel(state.favoritesOrder)),
                        onClick = onSort,
                        enabled = state.hasCards,
                    )
                    SettingRow(
                        icon = R.drawable.ic_card_back,
                        title = stringResource(R.string.settings_sort_others),
                        subtitle = stringResource(sortLabel(state.sortOrder)),
                        onClick = onSort,
                        enabled = state.hasCards,
                    )
                    // Il riordino a mano serve solo ai gruppi con l'ordine personalizzato.
                    val favoritesManual = state.favoritesOrder == SortOrder.MANUAL
                    val othersManual = state.sortOrder == SortOrder.MANUAL
                    if (favoritesManual || othersManual) {
                        val noFavorites = !othersManual && state.favoriteCount == 0
                        SettingRow(
                            icon = R.drawable.ic_drag,
                            title = stringResource(if (othersManual) R.string.reorder_menu else R.string.reorder_favorites_menu),
                            subtitle = if (noFavorites) stringResource(R.string.settings_no_favorites) else null,
                            onClick = onReorder,
                            enabled = state.hasCards && !noFavorites,
                        )
                    }
                    ToggleRow(
                        icon = R.drawable.ic_store,
                        title = stringResource(R.string.settings_store_logos),
                        body = stringResource(R.string.settings_store_logos_body),
                        checked = state.storeLogos,
                        onToggle = onStoreLogosToggle,
                    )
                }
            }

            FormSection(icon = R.drawable.ic_backup, title = R.string.settings_section_backup) {
                Column {
                    SettingRow(
                        icon = R.drawable.ic_refresh,
                        title = stringResource(R.string.sync_menu),
                        subtitle = syncSubtitle(state.sync),
                        onClick = onSync,
                    )
                    SettingRow(
                        icon = R.drawable.ic_upload,
                        title = stringResource(R.string.backup_export),
                        subtitle = stringResource(R.string.settings_export_body),
                        onClick = onExport,
                        enabled = state.hasCards,
                    )
                    SettingRow(
                        icon = R.drawable.ic_download,
                        title = stringResource(R.string.backup_restore),
                        subtitle = stringResource(R.string.settings_restore_body),
                        onClick = onRestore,
                    )
                    SettingRow(icon = R.drawable.ic_import, title = stringResource(R.string.import_menu), onClick = onImport)
                }
            }

            FormSection(icon = R.drawable.ic_lock_open, title = R.string.settings_section_locked) {
                ToggleRow(
                    icon = R.drawable.ic_lock_open,
                    title = stringResource(R.string.settings_show_when_locked),
                    body = stringResource(R.string.settings_show_when_locked_body),
                    checked = state.showWhenLocked,
                    onToggle = onShowWhenLockedToggle,
                )
            }

            NearbySection(state.nearby, onNearbyToggle, onNearbyPermission, onNearbyRetry, onForgetPlaces, onOsmCopyright)

            FormSection(icon = R.drawable.ic_info, title = R.string.settings_section_info) {
                Column {
                    SettingRow(
                        icon = R.drawable.ic_bug,
                        title = stringResource(R.string.report_menu),
                        subtitle = stringResource(R.string.settings_report_body),
                        onClick = onReport,
                    )
                    SettingRow(
                        icon = R.drawable.ic_code,
                        title = stringResource(R.string.settings_version, state.versionName),
                        subtitle = stringResource(if (onSource != null) R.string.settings_source else R.string.settings_license),
                        onClick = onSource,
                    )
                    SettingRow(
                        icon = R.drawable.ic_privacy,
                        title = stringResource(R.string.settings_privacy),
                        subtitle = stringResource(R.string.settings_privacy_body),
                        onClick = onPrivacy,
                    )
                }
            }
        }
    }
}

/**
 * Tessere vicine: un interruttore per fonte (punti vendita OSM, luoghi imparati; scelta dell'utente),
 * stato del download, permesso mancante, luoghi imparati, attribuzione.
 */
@Composable
private fun NearbySection(
    nearby: NearbySettings,
    onToggle: (NearbySource, Boolean) -> Unit,
    onPermission: () -> Unit,
    onRetry: () -> Unit,
    onForget: () -> Unit,
    onOsmCopyright: () -> Unit,
) {
    FormSection(icon = R.drawable.ic_location, title = R.string.settings_section_nearby) {
        Column {
            Text(
                stringResource(R.string.nearby_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            )
            ToggleRow(
                icon = R.drawable.ic_store,
                title = stringResource(R.string.nearby_stores_title),
                body = stringResource(R.string.nearby_stores_body),
                checked = nearby.storesEnabled,
                onToggle = { onToggle(NearbySource.STORES, it) },
            )
            if (nearby.storesEnabled && nearby.permission) {
                SettingRow(
                    icon = R.drawable.ic_info,
                    title = storesText(nearby.stores),
                    onClick = onRetry,
                    enabled = !nearby.stores.downloading,
                )
            }
            ToggleRow(
                icon = R.drawable.ic_location,
                title = stringResource(R.string.nearby_learned_title),
                body = stringResource(R.string.nearby_learned_body),
                checked = nearby.learnedEnabled,
                onToggle = { onToggle(NearbySource.LEARNED, it) },
            )
            if ((nearby.storesEnabled || nearby.learnedEnabled) && !nearby.permission) {
                SettingRow(
                    icon = R.drawable.ic_info,
                    title = stringResource(R.string.nearby_permission_missing),
                    onClick = onPermission,
                )
            }
            SettingRow(
                icon = R.drawable.ic_delete,
                title = stringResource(R.string.nearby_forget_title),
                subtitle = if (nearby.learnedPlaces > 0) {
                    pluralStringResource(R.plurals.nearby_learned, nearby.learnedPlaces, nearby.learnedPlaces)
                } else {
                    stringResource(R.string.nearby_learned_none)
                },
                onClick = onForget,
                enabled = nearby.learnedPlaces > 0,
            )
            Text(
                stringResource(R.string.nearby_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 42.dp, top = 6.dp, end = 4.dp),
            )
            Text(
                stringResource(R.string.nearby_osm),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 38.dp, top = 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOsmCopyright)
                    .padding(4.dp),
            )
        }
    }
}

/** Riga con interruttore: il tocco lo gestisce la riga intera. */
@Composable
private fun ToggleRow(icon: Int, title: String, body: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle)
            .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        RowTexts(title, body, enabled = true, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun storesText(status: StorePlacesRepository.Status): String = when {
    status.downloading -> stringResource(R.string.nearby_stores_downloading)
    status.failed && status.count == 0 -> stringResource(R.string.nearby_stores_failed)
    status.count == 0 -> stringResource(R.string.nearby_stores_none)
    else -> {
        val locale = LocalConfiguration.current.locales[0]
        val date = runCatching {
            LocalDate.parse(status.version.toString(), DateTimeFormatter.BASIC_ISO_DATE)
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
        }.getOrDefault(status.version.toString())
        stringResource(R.string.nearby_stores, NumberFormat.getIntegerInstance(locale).format(status.count), date)
    }
}

@Composable
private fun syncSubtitle(sync: Sync.State): String = when {
    !sync.enabled -> stringResource(R.string.settings_sync_off)
    sync.running -> stringResource(R.string.sync_running)
    sync.error != null -> stringResource(R.string.sync_failed)
    else -> stringResource(
        R.string.settings_sync_on,
        if (sync.lastSync > 0) stringResource(R.string.sync_last, whenText(sync.lastSync))
        else stringResource(R.string.sync_never),
    )
}

/** Intestazione verde con la freccia indietro, come la scelta del negozio. */
@Composable
fun SettingsHeader(title: String, onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(headerColor)
            .snowflakes(rememberFestive()),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 8.dp, end = 8.dp, top = 0.dp, bottom = 16.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back), tint = Color.White)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: Int,
    title: String,
    /** null = riga solo informativa, non toccabile. */
    onClick: (() -> Unit)?,
    subtitle: String? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.45f),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(16.dp))
        RowTexts(title, subtitle, enabled, Modifier.weight(1f))
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
private fun RowTexts(title: String, subtitle: String?, enabled: Boolean, modifier: Modifier) {
    val alpha = if (enabled) 1f else 0.45f
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            )
        }
    }
}
