package dev.cantacard.ui.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cantacard.R
import dev.cantacard.data.Card
import dev.cantacard.image.rememberCardImage
import dev.cantacard.ui.Brand
import dev.cantacard.ui.components.CardArt
import dev.cantacard.ui.edit.sectionColor
import dev.cantacard.ui.settings.SettingsHeader
import java.io.File

/** Riga dell'elenco: la tessera come miniatura, nome, numero ed eventuale avviso. */
class PickRow(
    val key: String,
    val name: String,
    val number: String,
    val color: Int,
    val image: File? = null,
    /** Riga sotto il numero (es. "Già presente", "Dati personali"), `null` se non serve. */
    val note: String? = null,
)

/**
 * Elenco di tessere con le spunte: "Condividi tessere" (chi manda) e "Tessere ricevute" (chi
 * riceve). Tutte le righe si toccano per intero; il pulsante in basso vale per quelle spuntate.
 */
@Composable
fun PickCardsScreen(
    title: String,
    info: String,
    rows: List<PickRow>,
    checked: Set<String>,
    onToggle: (String) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    /** Testo al posto dell'elenco quando è vuoto. */
    empty: String? = null,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SettingsHeader(title, onBack)
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            item(key = "info") {
                Text(
                    info,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (rows.isEmpty() && empty != null) {
                item(key = "empty") {
                    Text(
                        empty,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                    )
                }
            }
            if (rows.size > 1) {
                item(key = "all") {
                    val all = checked.size == rows.size
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        TextButton(onClick = { onToggleAll(!all) }) {
                            Text(stringResource(if (all) R.string.pick_none else R.string.pick_all))
                        }
                    }
                }
            }
            items(rows, key = { it.key }) { row ->
                PickCardRow(row, row.key in checked) { onToggle(row.key) }
            }
        }
        Button(
            onClick = onConfirm,
            enabled = checked.isNotEmpty(),
            colors = ButtonDefaults.buttonColors(containerColor = Brand.Coral, contentColor = Color.White),
            modifier = Modifier
                .navigationBarsPadding()
                .padding(16.dp)
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text(confirmLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PickCardRow(row: PickRow, checked: Boolean, onToggle: () -> Unit) {
    val image = rememberCardImage(row.image)
    Surface(color = sectionColor(), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        ) {
            // Miniatura come nel cestino e in "Riordina".
            CardArt(
                name = "",
                initial = Card.initialOf(row.name),
                color = Color(row.color),
                favorite = false,
                image = image,
                compact = true,
                corner = 8.dp,
                markSize = 22.dp,
                modifier = Modifier.width(72.dp).height(45.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(row.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    row.number,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                row.note?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            // Il tocco lo prende la riga intera.
            Checkbox(checked = checked, onCheckedChange = null)
        }
    }
}
