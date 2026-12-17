package dev.cantacard.ui.store

import androidx.compose.foundation.Image
import dev.cantacard.image.IconColors
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cantacard.R
import dev.cantacard.data.CardColors
import dev.cantacard.data.Catalog
import dev.cantacard.data.CatalogRepository.UpdateResult
import dev.cantacard.data.Store
import dev.cantacard.data.StoreQuery
import dev.cantacard.image.StoreSymbols
import dev.cantacard.ui.Brand
import dev.cantacard.ui.SectionLabelStyle
import dev.cantacard.ui.components.SearchField
import dev.cantacard.ui.contentColorOn
import dev.cantacard.ui.headerColor
import dev.cantacard.ui.rememberFestive
import dev.cantacard.ui.snowflakes
import dev.cantacard.ui.lighten
import kotlinx.coroutines.launch

/** Scelta fatta: un negozio del catalogo, oppure "Altro negozio" ([storeId] `null`). */
data class StoreChoice(val storeId: String?, val name: String?)

/**
 * Elenco dei negozi con ricerca (stile Google Wallet). "Altro negozio" è sempre in cima,
 * anche durante la ricerca: se il negozio non c'è, il testo cercato diventa il nome.
 */
@Composable
fun StorePickerScreen(
    catalog: Catalog?,
    /** Negozio attuale, evidenziato solo se [showSelection] (cambio negozio di una tessera). */
    selectedId: String?,
    showSelection: Boolean,
    onPick: (StoreChoice) -> Unit,
    onBack: () -> Unit,
    onUpdate: suspend () -> UpdateResult,
    /** «Più tessere da una foto»: solo nell'aggiunta, `null` nel cambio negozio. */
    onMulti: (() -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val stores = remember(catalog, query) { catalog?.let { StoreQuery.search(it.stores, query) } }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val resources = LocalContext.current.resources
    val trimmed = query.trim()

    fun update() {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            launch { snackbar.showSnackbar(resources.getString(R.string.catalog_updating)) }
            val result = onUpdate()
            snackbar.currentSnackbarData?.dismiss()
            val message = when (result) {
                UpdateResult.UPDATED -> resources.getString(R.string.catalog_updated)
                UpdateResult.UP_TO_DATE -> resources.getString(R.string.catalog_up_to_date)
                UpdateResult.FAILED -> resources.getString(R.string.catalog_update_failed)
            }
            snackbar.showSnackbar(message)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Header(
                query = query,
                onQueryChange = { query = it },
                onBack = onBack,
                onUpdate = ::update,
            )
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                item(key = "other") {
                    OtherStoreRow(
                        query = trimmed,
                        selected = showSelection && selectedId == null,
                        onClick = {
                            focusManager.clearFocus()
                            onPick(StoreChoice(storeId = null, name = trimmed.ifEmpty { null }))
                        },
                    )
                }
                if (onMulti != null && trimmed.isEmpty()) {
                    item(key = "multi") {
                        MultiPhotoRow(onClick = {
                            focusManager.clearFocus()
                            onMulti()
                        })
                    }
                }
                if (stores != null) {
                    if (stores.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = stringResource(R.string.store_no_results, trimmed),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
                            )
                        }
                    } else {
                        // Prima le poche tessere che non sono di un negozio (tessera sanitaria,
                        // biblioteca...), così si vedono anche senza cercarle; poi i negozi.
                        val (generic, shops) = stores.partition { it.generic }
                        listOf(
                            Triple("section-generic", R.string.store_section_generic, generic),
                            Triple("section", R.string.store_section, shops),
                        ).forEach { (key, title, group) ->
                            if (group.isEmpty()) return@forEach
                            item(key = key) {
                                Text(
                                    text = stringResource(title).uppercase(),
                                    style = SectionLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
                                )
                            }
                            items(group, key = { it.id }) { store ->
                                StoreRow(
                                    store = store,
                                    selected = showSelection && store.id == selectedId,
                                    onClick = {
                                        focusManager.clearFocus()
                                        onPick(StoreChoice(storeId = store.id, name = store.name))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding(),
        )
    }
}


@Composable
private fun Header(
    query: String,
    onQueryChange: (String) -> Unit,
    onBack: () -> Unit,
    onUpdate: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(headerColor)
            .snowflakes(rememberFestive()),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 8.dp, end = 8.dp, top = 0.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back), tint = Color.White)
                }
                Text(
                    text = stringResource(R.string.store_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp),
                )
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(
                            painterResource(R.drawable.ic_more_vert),
                            stringResource(R.string.more_options),
                            tint = Color.White,
                            // Più grande del solito (24 dp), come nella lista.
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.catalog_update)) },
                            onClick = {
                                menu = false
                                onUpdate()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SearchField(
                query = query,
                onQueryChange = onQueryChange,
                placeholder = R.string.store_search_hint,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun OtherStoreRow(query: String, selected: Boolean, onClick: () -> Unit) {
    PickerRow(onClick = onClick, selected = selected) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Brand.Coral),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.store_other), style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (query.isEmpty()) stringResource(R.string.store_other_hint)
                else stringResource(R.string.store_other_named, query),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Riga di un negozio nel suo colore pieno, come le tessere della lista: il colore che avrà la
 * tessera (quello del logo scaricato, come nel modulo, altrimenti quello del catalogo o del nome).
 */
@Composable
private fun MultiPhotoRow(onClick: () -> Unit) {
    PickerRow(onClick = onClick, selected = false) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        ) {
            Icon(painterResource(R.drawable.ic_image), contentDescription = null, tint = Color.White)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.multi_row_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(R.string.multi_row_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StoreRow(store: Store, selected: Boolean, onClick: () -> Unit) {
    val logo = rememberStoreLogo(store)
    val background = remember(store, logo) { Color(storeRowColor(store, logo)) }
    PickerRow(onClick = onClick, selected = selected, background = background) {
        StoreBadge(store, 44.dp, logo = logo, onColor = true)
        Spacer(Modifier.width(14.dp))
        Text(
            text = store.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun storeRowColor(store: Store, logo: ImageBitmap?): Int =
    logo?.let { IconColors.dominant(it.asAndroidBitmap(), store.color) }
        ?: store.color
        ?: CardColors.forName(store.name)

/**
 * Riquadro di una riga della scelta. Con [background] (righe dei negozi) la riga è tutta di quel
 * colore e, se scelta, ha un bordo spesso; senza, i colori del tema.
 */
@Composable
private fun PickerRow(
    onClick: () -> Unit,
    selected: Boolean,
    background: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = background ?: if (selected) colors.primaryContainer else colors.surfaceContainerLowest
    val onContainer = when {
        background != null -> contentColorOn(background)
        selected -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = container,
        contentColor = onContainer,
        border = if (background != null && selected) BorderStroke(3.dp, colors.onSurface) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) { content() }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.store_selected),
                    tint = if (background != null) onContainer else colors.primary,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

/**
 * Tondo pieno col colore del negozio e la sua iniziale (nessun logo incluso nell'APK); con il logo
 * scaricato dal sito del negozio ([rememberStoreLogo]), il logo su un tondo bianco. Per le voci con
 * un simbolo disegnato da noi ([StoreSymbols], es. la tessera sanitaria), il simbolo su un tondo
 * chiaro del loro colore (su bianco sparirebbe nelle righe bianche). Con [onColor] il badge sta su
 * una riga già nel colore del negozio: l'iniziale va su un tondo velato, non dello stesso colore.
 */
@Composable
fun StoreBadge(
    store: Store,
    size: Dp,
    modifier: Modifier = Modifier,
    logo: ImageBitmap? = rememberStoreLogo(store),
    onColor: Boolean = false,
) {
    if (logo != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
        ) {
            Image(
                bitmap = logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.padding(size * 0.16f).fillMaxSize(),
            )
        }
        return
    }
    val symbol = StoreSymbols.drawable(store.symbol)
    if (symbol != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(store.color ?: CardColors.forName(store.name)).lighten(0.85f)),
        ) {
            Image(
                painter = painterResource(symbol),
                contentDescription = null,
                modifier = Modifier.padding(size * 0.14f).fillMaxSize(),
            )
        }
        return
    }
    val background = Color(store.color ?: CardColors.forName(store.name))
    val onBackground = contentColorOn(background)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (onColor) onBackground.copy(alpha = 0.18f) else background),
    ) {
        Text(
            text = store.initial,
            color = if (onColor) LocalContentColor.current else onBackground,
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.42f).sp,
        )
    }
}
