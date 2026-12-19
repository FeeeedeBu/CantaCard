package dev.cantacard

import android.app.Activity
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Con il testo di Android al 200% (Impostazioni → Accessibilità → Dimensioni carattere) la tessera
 * aperta resta usabile in cassa: il codice si legge ancora dallo schermo e il numero si vede tutto,
 * né tagliato né fuori schermo. Anche la lista si apre e una tessera si tocca.
 *
 * Da Android 14 i caratteri grandi crescono meno di quelli piccoli (scala non lineare): su API 26
 * il numero è davvero il doppio, su API 36 un po' meno.
 */
@RunWith(AndroidJUnit4::class)
class LargeTextTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val cards = TestCards()

    /** Valore di prima (`null` = mai cambiato sul telefono), rimesso alla fine. */
    private var savedScale: String? = null

    @Before
    fun setUp() {
        savedScale = readScale()
        putScale("$SCALE")
    }

    @After
    fun tearDown() {
        cards.clear()
        val before = savedScale
        if (before.isNullOrEmpty() || before == "null") {
            shell("settings delete system font_scale")
        } else {
            putScale(before)
        }
    }

    private fun readScale(): String = shell("settings get system font_scale").trim()

    /**
     * Mette la dimensione e aspetta che resti: quando applica quella di prima, Android la riscrive
     * nelle impostazioni, e può arrivare dopo (tra due test di fila vinceva il valore vecchio).
     */
    private fun putScale(value: String) {
        val end = SystemClock.uptimeMillis() + TIMEOUT
        do {
            if (readScale() != value) shell("settings put system font_scale $value")
            Thread.sleep(SETTLE_MS)
            if (readScale() == value) return
        } while (SystemClock.uptimeMillis() < end)
        assertEquals("Dimensione del testo non impostata", value, readScale())
    }

    @Test
    fun longCode128() = assertUsable("Tessera di prova con un nome piuttosto lungo", "CC-2026-0042-7788", "CODE_128")

    @Test
    fun ean13() = assertUsable("Prova EAN grande", "8001234567897", "EAN_13")

    @Test
    fun qr() = assertUsable("Prova QR grande", "https://example.org/tessera/123", "QR_CODE")

    @Test
    fun listOpensCard() {
        cards.firstInList()
        cards.add("Lista grande", "CC-BIG-1", "CODE_128", favorite = true, lastUsed = TestCards.usedIn(1))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForScale(scenario)
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("Lista grande") }
            compose.onNodeWithText("Lista grande").performClick()
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists("CC-BIG-1") }
        }
    }

    private fun assertUsable(name: String, number: String, format: String) {
        val card = cards.add(name, number, format)
        ActivityScenario.launch<ShowCardActivity>(ShowCardActivity.intent(cards.app, card.id)).use { scenario ->
            waitForScale(scenario)
            compose.waitUntil(TIMEOUT) { compose.onAllNodesWithTextExists(number) }

            val read = compose.readCodeOnScreen()
            assertNotNull("Nessun codice letto dallo schermo col testo grande ($format)", read)
            assertEquals(number, read!!.text)
            assertEquals(format, read.format.name)

            // Il numero (da dettare o digitare se il lettore non legge) si vede tutto.
            val node = compose.onNodeWithText(number).fetchSemanticsNode()
            val screen = compose.onRoot().fetchSemanticsNode().size
            val bounds = node.boundsInRoot
            assertTrue(
                "Numero fuori schermo: $bounds",
                bounds.left >= 0f && bounds.top >= 0f && bounds.right <= screen.width && bounds.bottom <= screen.height,
            )
            // boundsInRoot è già tagliato dai contenitori: se è più piccolo, una parte non si vede.
            assertEquals("Numero tagliato in altezza", node.size.height.toFloat(), bounds.height, 1f)
            assertEquals("Numero tagliato in larghezza", node.size.width.toFloat(), bounds.width, 1f)
            val layouts = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            assertFalse("Numero che non sta nel suo spazio", layouts.single().hasVisualOverflow)
        }
    }

    /**
     * La nuova dimensione arriva all'app con un cambio di configurazione, a volte solo quando una
     * schermata è in primo piano (Android rimanda i cambi ai processi in secondo piano): si aspetta
     * che la schermata aperta l'abbia (se arriva dopo, la schermata viene ricreata).
     */
    private fun <A : Activity> waitForScale(scenario: ActivityScenario<A>) {
        val end = SystemClock.uptimeMillis() + TIMEOUT
        var scale = 0f
        while (SystemClock.uptimeMillis() < end) {
            scenario.onActivity { scale = it.resources.configuration.fontScale }
            if (scale == SCALE) return
            // Riscritta da Android col valore vecchio: si rimette.
            if (readScale() != "$SCALE") shell("settings put system font_scale $SCALE")
            Thread.sleep(200)
        }
        assertEquals("La dimensione del testo non è cambiata", SCALE, scale)
    }

    private companion object {
        const val SCALE = 2f
        const val TIMEOUT = 10_000L
        const val SETTLE_MS = 500L
    }
}
