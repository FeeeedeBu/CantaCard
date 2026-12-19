package dev.cantacard.ui.trash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cantacard.R
import dev.cantacard.data.Card
import dev.cantacard.image.ImageStore
import dev.cantacard.image.rememberCardImage
import dev.cantacard.ui.components.CardArt
import dev.cantacard.ui.edit.formatDate
import dev.cantacard.ui.edit.sectionColor
import dev.cantacard.ui.settings.SettingsHeader
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Pagina "Cestino" (dal menu ⋮ della lista): le tessere eliminate, dall'ultima, con "Ripristina" ed
 * "Elimina per sempre"; in fondo "Svuota il cestino". Le eliminazioni definitive si confermano.
 */
@Composable
fun TrashScreen(
    cards: List<Card>,
    images: ImageStore,
    synced: Boolean,
    now: Long,
    onBack: () -> Unit,
    onRestore: (Card) -> Unit,
    onDeleteForever: (Card) -> Unit,
    onEmpty: () -> Unit,
) {
    var confirmId by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmEmpty by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsHeader(stringResource(R.string.trash_title), onBack)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            item(key = "info") {
                Text(
                    stringResource(if (synced) R.string.trash_info_synced else R.string.trash_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (cards.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.trash_empty_state),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                    )
                }
            }
            items(cards, key = { it.id }) { card ->
                TrashRow(
                    card = card,
                    images = images,
                    now = now,
                    onRestore = { onRestore(card) },
                    onDeleteForever = { confirmId = card.id },
                )
            }
            if (cards.isNotEmpty()) {
                item(key = "empty-action") {
                    OutlinedButton(
                        onClick = { confirmEmpty = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.trash_empty_action), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    cards.firstOrNull { it.id == confirmId }?.let { card ->
        ConfirmDialog(
            title = stringResource(R.string.trash_delete_title),
            message = stringResource(R.string.trash_delete_message, card.name),
            onConfirm = {
                confirmId = null
                onDeleteForever(card)
            },
            onDismiss = { confirmId = null },
        )
    }
    if (confirmEmpty && cards.isNotEmpty()) {
        ConfirmDialog(
            title = stringResource(R.string.trash_empty_title),
            message = pluralStringResource(R.plurals.trash_empty_message, cards.size, cards.size),
            onConfirm = {
                confirmEmpty = false
                onEmpty()
            },
            onDismiss = { confirmEmpty = false },
        )
    }
}

@Composable
private fun TrashRow(card: Card, images: ImageStore, now: Long, onRestore: () -> Unit, onDeleteForever: () -> Unit) {
    val image = rememberCardImage(card.image?.let(images::file))
    val date = Instant.ofEpochMilli(card.trashedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    val left = (TimeUnit.MILLISECONDS.toDays(card.trashedAt + Card.TRASH_MS - now) + 1).coerceIn(1, Card.TRASH_DAYS).toInt()
    Surface(color = sectionColor(), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 8.dp)) {
                // Miniatura come in "Riordina": la tessera si riconosce come nella lista.
                CardArt(
                    name = "",
                    initial = card.initial,
                    color = Color(card.color),
                    favorite = false,
                    image = image,
                    compact = true,
                    corner = 8.dp,
                    markSize = 22.dp,
                    modifier = Modifier.width(72.dp).height(45.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        card.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(
                            R.string.trash_deleted_on,
                            formatDate(date),
                            pluralStringResource(R.plurals.trash_days_left, left, left),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onDeleteForever) {
                    Text(stringResource(R.string.trash_delete_forever), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onRestore) {
                    Text(stringResource(R.string.trash_restore))
                }
            }
        }
    }
}

@Composable
private fun ConfirmDialog(title: String, message: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.trash_delete_forever), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
