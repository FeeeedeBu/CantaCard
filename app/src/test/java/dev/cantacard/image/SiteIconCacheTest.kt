package dev.cantacard.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SiteIconCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun fileNameKeepsOnlyDomainCharacters() {
        assertEquals("esselunga.it.webp", SiteIconCache.fileName("Esselunga.IT "))
        assertEquals("mondo-convenienza.it.webp", SiteIconCache.fileName("mondo-convenienza.it"))
        assertNull(SiteIconCache.fileName(""))
        assertNull(SiteIconCache.fileName("../files/cards.json"))
        assertNull(SiteIconCache.fileName("a/b.it"))
        assertNull(SiteIconCache.fileName(".."))
    }

    @Test
    fun fetcherAlsoTriesWwwHost() {
        assertEquals(listOf("despar.it", "www.despar.it"), SiteIconFetcher.hosts("despar.it"))
        assertEquals(listOf("www.q8.it"), SiteIconFetcher.hosts("www.q8.it"))
    }

    @Test
    fun iconIsFreshForThirtyDays() {
        val now = 1_000_000_000_000L
        assertTrue(SiteIconCache.isFresh(now, now))
        assertTrue(SiteIconCache.isFresh(now - SiteIconCache.MAX_AGE_MS, now))
        assertFalse(SiteIconCache.isFresh(now - SiteIconCache.MAX_AGE_MS - 1, now))
        // Data nel futuro (orologio cambiato): si riscarica.
        assertFalse(SiteIconCache.isFresh(now + 60_000, now))
    }

    @Test
    fun sourceMatchesOnlyTheSameCatalogLogo() {
        assertTrue(SiteIconCache.sourceMatches(null, null))
        assertTrue(SiteIconCache.sourceMatches("", null))
        assertTrue(SiteIconCache.sourceMatches("https://a.it/logo.png", "https://a.it/logo.png"))
        // Logo aggiunto al catalogo dopo una copia della ricerca automatica (o di prima del file .src).
        assertFalse(SiteIconCache.sourceMatches(null, "https://a.it/logo.png"))
        // Logo cambiato o tolto dal catalogo.
        assertFalse(SiteIconCache.sourceMatches("https://a.it/logo.png", "https://a.it/logo2.png"))
        assertFalse(SiteIconCache.sourceMatches("https://a.it/logo.png", null))
    }

    @Test
    fun freshCopyNeedsTheSameCatalogLogo() {
        val dir = tmp.newFolder()
        val cache = SiteIconCache(dir)
        val now = System.currentTimeMillis()
        val icon = File(dir, "dok.it.webp").apply { writeBytes(byteArrayOf(1, 2, 3)); setLastModified(now) }
        // Copia senza .src (salvata prima di questa versione): vale solo per la ricerca automatica.
        assertEquals(icon, cache.fresh("dok.it", null, now))
        assertNull(cache.fresh("dok.it", "https://www.dok.it/logo.png", now))

        File(dir, "dok.it.webp.src").writeText("https://www.dok.it/logo.png")
        assertEquals(icon, cache.fresh("dok.it", "https://www.dok.it/logo.png", now))
        assertNull(cache.fresh("dok.it", null, now))
        // Vecchia di più di 30 giorni: si riscarica comunque.
        assertNull(cache.fresh("dok.it", "https://www.dok.it/logo.png", now + SiteIconCache.MAX_AGE_MS + 1))
        assertNull(cache.fresh("altro.it", null, now))
    }
}
