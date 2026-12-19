package dev.cantacard.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedCardTest {

    private val full = SharedCard(
        storeId = "esselunga",
        name = "Fidaty & co. è/ok?#",
        number = "8001234567897",
        format = CodeFormat.EAN_13,
        color = 0xFFE30613.toInt(),
    )

    @Test
    fun roundTrip() {
        val link = full.toLink()
        assertTrue(link.startsWith("https://loller111.github.io/CantaCard/t/#v=1&"))
        assertEquals(full, SharedCard.parse(link))
    }

    @Test
    fun dataStaysAfterTheHash() {
        val link = full.toLink()
        // Niente prima del '#' oltre all'indirizzo della pagina: il server non vede nulla.
        assertEquals(SharedCard.BASE, link.substringBefore('#'))
        assertEquals(1, link.count { it == '#' })
    }

    @Test
    fun linkFromIntentUsesQuery() {
        // La pagina riapre l'app con i dati nella query (il frammento serve a `intent:`).
        val query = full.toLink().replace("/t/#", "/t/?")
        assertEquals(full, SharedCard.parse(query))
    }

    @Test
    fun optionalFields() {
        val other = SharedCard(storeId = null, name = "Palestra", number = "AB 12", format = CodeFormat.CODE_128)
        assertEquals(other, SharedCard.parse(other.toLink()))
        val storeOnly = SharedCard(storeId = "lidl", name = null, number = "123", format = CodeFormat.QR_CODE)
        assertEquals(storeOnly, SharedCard.parse(storeOnly.toLink()))
    }

    @Test
    fun spacesAndPlusSigns() {
        val card = SharedCard(null, "A + B", "1 2+3", CodeFormat.CODE_128)
        assertEquals(card, SharedCard.parse(card.toLink()))
        // Spazi scritti come %20 (da altri strumenti) letti uguali.
        assertEquals("A B", SharedCard.parse(SharedCard.BASE + "#t=A%20B&n=1&f=CODE_128")?.name)
    }

    @Test
    fun toleratesVariants() {
        val base = "#v=1&s=lidl&n=123&f=EAN_8"
        for (prefix in listOf(
            "https://loller111.github.io/CantaCard/t/",
            "https://loller111.github.io/CantaCard/t",
            "https://LoLler111.github.io/CantaCard/t/index.html",
            "  https://loller111.github.io/cantacard/t/",
        )) {
            assertEquals(prefix, "lidl", SharedCard.parse(prefix + base)?.storeId)
        }
        // Versioni future: campi sconosciuti ignorati.
        assertEquals("123", SharedCard.parse(SharedCard.BASE + "#v=9&x=1&s=lidl&n=123&f=EAN_8&zz")?.number)
    }

    @Test
    fun rejectsOtherLinks() {
        assertNull(SharedCard.parse(null))
        assertNull(SharedCard.parse(""))
        assertNull(SharedCard.parse("8001234567897"))
        assertNull(SharedCard.parse("https://example.com/CantaCard/t/#s=lidl&n=1&f=EAN_8"))
        assertNull(SharedCard.parse("http://loller111.github.io/CantaCard/t/#s=lidl&n=1&f=EAN_8"))
        assertNull(SharedCard.parse("https://loller111.github.io/CantaCard/tessere#s=lidl&n=1&f=EAN_8"))
        assertNull(SharedCard.parse("https://loller111.github.io/CantaCard/t/"))
    }

    @Test
    fun rejectsIncompleteOrInvalidData() {
        val b = SharedCard.BASE + "#"
        assertNull(SharedCard.parse(b + "s=lidl&f=EAN_8"))               // senza numero
        assertNull(SharedCard.parse(b + "s=lidl&n=&f=EAN_8"))            // numero vuoto
        assertNull(SharedCard.parse(b + "s=lidl&n=1"))                    // senza formato
        assertNull(SharedCard.parse(b + "s=lidl&n=1&f=FOO"))              // formato sconosciuto
        assertNull(SharedCard.parse(b + "n=1&f=EAN_8"))                   // né negozio né nome
        assertNull(SharedCard.parse(b + "s=lidl&n=%E0%A4%A&f=EAN_8"))     // codifica rotta
        assertNull(SharedCard.parse(b + "s=lidl&n=" + "1".repeat(513) + "&f=CODE_128"))
    }

    @Test
    fun sanitizesNameAndColor() {
        val b = SharedCard.BASE + "#s=lidl&n=1&f=EAN_8"
        assertEquals("A B", SharedCard.parse("$b&t=A%0AB")?.name)
        assertEquals(100, SharedCard.parse("$b&t=" + "x".repeat(300))?.name?.length)
        assertNull(SharedCard.parse("$b&t=%20%20")?.name)
        assertNull(SharedCard.parse("$b&c=-FFFFF")?.color)
        assertNull(SharedCard.parse("$b&c=12345678")?.color)
        assertEquals(0xFF00AA11.toInt(), SharedCard.parse("$b&c=00aa11")?.color)
    }

    private val second = SharedCard(storeId = null, name = "Biblioteca & Ludoteca", number = "A-12 34", format = CodeFormat.CODE_128)
    private val third = SharedCard(storeId = "lidl", name = null, number = "1234567", format = CodeFormat.EAN_8)

    @Test
    fun manyCardsRoundTrip() {
        val cards = listOf(full, second, third)
        val link = SharedCard.toLink(cards)
        assertEquals(SharedCard.BASE, link.substringBefore('#'))
        assertEquals(cards, SharedCard.parseAll(link))
        assertEquals(cards, SharedCard.parseAll(link.replace("/t/#", "/t/?")))
    }

    @Test
    fun manyCardsLinkIsInvalidForOlderVersions() {
        // Le versioni precedenti leggono solo il link di una tessera: niente tessera presa a caso.
        assertNull(SharedCard.parse(SharedCard.toLink(listOf(full, second))))
    }

    @Test
    fun oneCardIsTheUsualLink() {
        assertEquals(full.toLink(), SharedCard.toLink(listOf(full)))
        assertEquals(listOf(full), SharedCard.parseAll(full.toLink()))
    }

    @Test
    fun invalidCardsInAListAreSkipped() {
        val b = SharedCard.BASE + "#v=1"
        assertEquals(
            listOf(SharedCard("lidl", null, "1", CodeFormat.EAN_8), SharedCard(null, "Palestra", "9", CodeFormat.QR_CODE)),
            SharedCard.parseAll("$b&s1=lidl&n1=1&f1=EAN_8&s2=lidl&n2=2&f2=FOO&n3=3&f3=EAN_8&t4=Palestra&n4=9&f4=QR_CODE"),
        )
        assertNull(SharedCard.parseAll("$b&s1=lidl&f1=EAN_8"))
        assertNull(SharedCard.parseAll("https://example.com/#s1=lidl&n1=1&f1=EAN_8"))
    }

    @Test
    fun atMostFiftyCards() {
        val many = (1..60).map { SharedCard("lidl", null, it.toString(), CodeFormat.CODE_128) }
        assertEquals(many.take(SharedCard.MAX_CARDS), SharedCard.parseAll(SharedCard.toLink(many)))
    }
}
