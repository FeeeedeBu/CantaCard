package dev.cantacard

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.cantacard.data.CardQuery
import dev.cantacard.data.PersonalData
import dev.cantacard.data.SharedCard
import dev.cantacard.ui.CantaCardTheme
import dev.cantacard.ui.card.ShareCardDialog
import dev.cantacard.ui.card.ShareLink
import dev.cantacard.ui.share.PickCardsScreen
import dev.cantacard.ui.share.PickRow

/**
 * "Condividi tessere" (menu ⋮ della lista): si spuntano le tessere da mandare, poi il solito
 * dialogo di "Condividi" con un link solo (e il QR, se le tessere sono poche). Solo le tessere
 * attive, nell'ordine della lista; le personali hanno l'avviso già nell'elenco.
 */
class ShareCardsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val app = app
        setContent {
            val all by app.cards.cards.collectAsState()
            val catalog by app.catalog.catalog.collectAsState()
            val order by app.listPrefs.sortOrder.collectAsState()
            val favoritesOrder by app.listPrefs.favoritesOrder.collectAsState()
            val cards = remember(all, order, favoritesOrder) {
                CardQuery.sorted(all.orEmpty().filter { !it.archived && it.format != null }, order, favoritesOrder)
            }
            var checked by rememberSaveable { mutableStateOf(emptyList<String>()) }
            var sharing by rememberSaveable { mutableStateOf(false) }
            val personal = stringResource(R.string.pick_personal)
            CantaCardTheme {
                val rows = cards.map { card ->
                    PickRow(
                        key = card.id,
                        name = card.name,
                        number = card.number,
                        color = card.color,
                        image = card.image?.let(app.images::file),
                        note = personal.takeIf { PersonalData.isPersonal(card.number, catalog?.find(card.storeId)) },
                    )
                }
                val selected = cards.filter { it.id in checked }
                PickCardsScreen(
                    title = stringResource(R.string.share_cards_title_screen),
                    info = stringResource(R.string.share_cards_info),
                    rows = rows,
                    checked = checked.toSet(),
                    onToggle = { id -> checked = if (id in checked) checked - id else checked + id },
                    onToggleAll = { all -> checked = if (all) cards.map { it.id } else emptyList() },
                    confirmLabel = if (selected.isEmpty()) {
                        stringResource(R.string.share_card)
                    } else {
                        pluralStringResource(R.plurals.share_cards_button, selected.size, selected.size)
                    },
                    onConfirm = { sharing = true },
                    onBack = ::finish,
                    empty = stringResource(R.string.share_cards_empty),
                )
                if (sharing && selected.isNotEmpty()) {
                    ShareCardDialog(
                        cardName = selected.first().name,
                        count = selected.size,
                        link = {
                            app.news.markShareUsed()
                            val out = selected.mapNotNull { app.outgoing(it) }
                            ShareLink(SharedCard.toLink(out.map { it.shared }), out.any { it.personal })
                        },
                        onDismiss = { sharing = false },
                    )
                }
            }
        }
    }
}
