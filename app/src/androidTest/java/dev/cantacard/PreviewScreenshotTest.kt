package dev.cantacard

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.cantacard.data.Card
import dev.cantacard.data.CardPlace
import dev.cantacard.nearby.NearbySource
import dev.cantacard.nearby.NearbyRow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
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
        val ins = InstrumentationRegistry.getInstrumentation()
        ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.ACCESS_FINE_LOCATION)
        ins.uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.ACCESS_COARSE_LOCATION)
        app.nearby.setEnabled(NearbySource.STORES, false)
        app.nearby.setEnabled(NearbySource.LEARNED, true)
        val today = LocalDate.now().toEpochDay()
        fun card(name: String, color: Long, fav: Boolean = false, labels: List<String> = emptyList(), here: Boolean = false) = Card(
            id = UUID.randomUUID().toString(), name = name, number = "1234567890128", formatName = "EAN_13",
            color = color.toInt(), favorite = fav, labels = labels,
            places = if (here) listOf(CardPlace(41.9028, 12.4964, visits = 3, lastDay = today)) else emptyList(),
            createdAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis(),
        )
        val coop = card("Coop di prova", 0xFFE30613, here = true)
        runBlocking {
            app.cards.cards.first { it != null }
            listOf(
                card("Supermercato Mamma", 0xFFFFCC00, true, listOf("Altri")),
                card("Discount Giorgia", 0xFF0B1F8F, true, listOf("Giorgia")),
                card("Arredo", 0xFF0058A3, labels = listOf("Pino")),
                card("Farmacia", 0xFF3591D5),
                coop,
                card("Market Pino", 0xFFD52B1E, labels = listOf("Pino")),
                card("Profumeria", 0xFF3591D5),
                card("Ferramenta", 0xFFFFCC00),
            ).forEach { app.cards.save(it).join() }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { compose.onAllNodesWithTextExists("Discount Giorgia") }
            Thread.sleep(8000)
            // Anteprima: niente riga "Nuova versione", riga "Qui vicino" con la Coop.
            val f = app.updater.javaClass.getDeclaredField("_available").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST")
            (f.get(app.updater) as MutableStateFlow<Any?>).value = null
            app.nearbyCards.value = NearbyRow(ids = listOf(coop.id), at = android.os.SystemClock.elapsedRealtime())
            // Il clock di Compose nei test avanza solo così: Thread.sleep lascia lo schermo fermo.
            compose.mainClock.advanceTimeBy(2000)
            runCatching { compose.waitForIdle() }
            val shot: Bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            File(app.filesDir, "preview.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
