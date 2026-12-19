package dev.cantacard

import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import dev.cantacard.ui.CantaCardTheme
import dev.cantacard.ui.trash.TrashScreen
import kotlinx.coroutines.launch

/** Pagina "Cestino" (dal menu ⋮ della lista): ripristina o elimina per sempre le tessere eliminate. */
class TrashActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val app = app
        val repository = app.cards
        // Quelle scadute mentre l'app era aperta non restano visibili.
        lifecycleScope.launch { app.purgeExpiredTrash() }
        setContent {
            val trash by repository.trash.collectAsState()
            val sync by app.sync.state.collectAsState()
            CantaCardTheme {
                TrashScreen(
                    cards = trash,
                    images = app.images,
                    synced = sync.enabled,
                    now = System.currentTimeMillis(),
                    onBack = ::finish,
                    onRestore = { card ->
                        repository.untrash(card.id)
                        Toast.makeText(this, getString(R.string.trash_restored, card.name), Toast.LENGTH_SHORT).show()
                    },
                    onDeleteForever = { card -> lifecycleScope.launch { app.purgeTrash { it.id == card.id } } },
                    onEmpty = { lifecycleScope.launch { app.purgeTrash { true } } },
                )
            }
        }
    }
}
