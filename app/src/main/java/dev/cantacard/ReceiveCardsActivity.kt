package dev.cantacard

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.cantacard.data.SharedCard
import dev.cantacard.ui.CantaCardTheme
import dev.cantacard.ui.share.PickCardsScreen
import dev.cantacard.ui.share.PickRow

/**
 * "Tessere ricevute": un link (o un QR) con più tessere. Si mostrano tutte con le spunte, quelle
 * già presenti sul telefono segnate e non spuntate; "Aggiungi" le salva tutte insieme e apre la
 * lista. Il link resta nell'intent, così l'elenco si ricostruisce anche dopo che Android ha chiuso
 * l'app.
 */
class ReceiveCardsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val shared = SharedCard.parseAll(intent.getStringExtra(EXTRA_LINK))
        if (shared == null) {
            Toast.makeText(this, R.string.shared_link_invalid, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val app = app
        setContent {
            // Le tessere non si salvano nello stato: si rileggono dal link (veloce); le spunte sì.
            var items by remember { mutableStateOf<List<Incoming>?>(null) }
            var checked by rememberSaveable { mutableStateOf<List<String>?>(null) }
            LaunchedEffect(Unit) {
                val list = app.incoming(shared)
                items = list
                if (checked == null) checked = list.indices.filter { !list[it].duplicate }.map(Int::toString)
            }
            val already = stringResource(R.string.pick_duplicate)
            CantaCardTheme {
                val list = items.orEmpty()
                val chosen = checked.orEmpty()
                val rows = list.mapIndexed { i, item ->
                    PickRow(
                        key = i.toString(),
                        name = item.name,
                        number = item.shared.number,
                        color = item.color,
                        note = already.takeIf { item.duplicate },
                    )
                }
                PickCardsScreen(
                    title = pluralStringResource(R.plurals.receive_cards_title, shared.size, shared.size),
                    info = stringResource(R.string.receive_cards_info),
                    rows = rows,
                    checked = chosen.toSet(),
                    onToggle = { key -> checked = if (key in chosen) chosen - key else chosen + key },
                    onToggleAll = { all -> checked = if (all) rows.map { it.key } else emptyList() },
                    confirmLabel = if (chosen.isEmpty()) {
                        stringResource(R.string.receive_cards_none)
                    } else {
                        pluralStringResource(R.plurals.receive_cards_button, chosen.size, chosen.size)
                    },
                    onConfirm = {
                        val selected = list.filterIndexed { i, _ -> i.toString() in chosen }
                        if (selected.isNotEmpty()) {
                            app.addIncoming(selected)
                            Toast.makeText(
                                this,
                                resources.getQuantityString(R.plurals.receive_cards_added, selected.size, selected.size),
                                Toast.LENGTH_SHORT,
                            ).show()
                            startActivity(
                                Intent(this, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                            )
                            finish()
                        }
                    },
                    onBack = ::finish,
                )
            }
        }
    }

    companion object {
        private const val EXTRA_LINK = "dev.cantacard.extra.SHARED_LINK"

        fun intent(context: Context, link: String): Intent =
            Intent(context, ReceiveCardsActivity::class.java).putExtra(EXTRA_LINK, link)
    }
}
