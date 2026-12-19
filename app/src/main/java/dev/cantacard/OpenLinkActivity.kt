package dev.cantacard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import dev.cantacard.data.SharedCard

/**
 * Apre un link di tessere condivise (`https://loller111.github.io/CantaCard/t/...`), senza
 * interfaccia. Arriva dal pulsante "Apri in CantaCard" della pagina del sito (link `intent:` con il
 * pacchetto dell'app) o, se l'utente ha abilitato i link supportati nelle impostazioni di Android,
 * direttamente. Una tessera: il modulo di una nuova tessera già compilato (salvataggio dal modulo,
 * quindi col controllo dei doppioni). Più tessere: l'elenco da confermare ([ReceiveCardsActivity]).
 */
class OpenLinkActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val link = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString
        if (!openShared(this, link)) Toast.makeText(this, R.string.shared_link_invalid, Toast.LENGTH_LONG).show()
        finish()
    }

    companion object {
        /**
         * Apre il modulo (una tessera) o l'elenco (più tessere) per un link o il testo di un QR.
         * @return `false` se non è un link di tessere di CantaCard.
         */
        fun openShared(context: Context, link: String?): Boolean {
            val cards = SharedCard.parseAll(link) ?: return false
            context.startActivity(
                if (cards.size == 1) EditCardActivity.addShared(context, cards[0]) else ReceiveCardsActivity.intent(context, link!!),
            )
            return true
        }
    }
}
