package dev.cantacard.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Salvataggio vero su disco (AtomicFile e org.json del telefono, che nei test JVM sono sostituiti):
 * in una cartella a parte, mai il file delle tessere dell'app.
 */
@RunWith(AndroidJUnit4::class)
class CardStoreDeviceTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "card-store-test")
        .apply { deleteRecursively(); mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun writesAndReadsBack() {
        val cards = listOf(
            Card("a", "Alfa", "8001234567897", "EAN_13", 0xFF112233.toInt(), favorite = true, useCount = 3,
                note = "nota \"con\" virgolette", labels = listOf("Casa", "Lavoro"), expiry = "2027-01-31"),
            Card("b", "Beta àèìòù €", "XYZ", "QR_CODE", 0xFF445566.toInt(), archived = true, rank = 1.5),
        )
        val file = File(dir, "cards.json")
        CardStore(file).write(CardSnapshot(cards, mapOf("c" to 1234L)))
        val read = CardStore(file).read()
        assertEquals(cards, read.cards)
        assertEquals(mapOf("c" to 1234L), read.deleted)
    }

    @Test
    fun corruptFileIsSetAsideNotLost() {
        val file = File(dir, "cards.json").apply { writeText("{ non è json") }
        val read = CardStore(file).read()
        assertTrue(read.cards.isEmpty())
        assertTrue(dir.listFiles()!!.any { it.name.startsWith("cards.json.corrupt-") })
    }
}
