package dev.cantacard

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.cantacard.data.Card
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Provvisorio: cattura la lista per un'anteprima della grafica (non va su main). */
@RunWith(AndroidJUnit4::class)
class PreviewScreenshotTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun capture() {
        val app: CantaCardApp = ApplicationProvider.getApplicationContext()
        fun card(name: String, color: Long, fav: Boolean = false, labels: List<String> = emptyList()) = Card(
            id = UUID.randomUUID().toString(), name = name, number = "1234567890128", formatName = "EAN_13",
            color = color.toInt(), favorite = fav, labels = labels,
            createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis(),
        )
        runBlocking {
            app.cards.cards.first { it != null }
            listOf(
                card("Supermercato Mamma", 0xFFFFCC00, true, listOf("Altri")),
                card("Discount Giorgia", 0xFF0B1F8F, true, listOf("Giorgia")),
                card("Arredo", 0xFF0058A3, labels = listOf("Pino")),
                card("Farmacia", 0xFF3591D5),
                card("Coop di prova", 0xFFE30613),
                card("Market Pino", 0xFFD52B1E, labels = listOf("Pino")),
                card("Profumeria", 0xFF3591D5),
                card("Ferramenta", 0xFFFFCC00),
            ).forEach { app.cards.save(it).join() }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { compose.onAllNodesWithTextExists("Discount Giorgia") }
            Thread.sleep(3000)
            val shot: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            File(app.filesDir, "preview.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
