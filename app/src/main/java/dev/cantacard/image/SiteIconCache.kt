package dev.cantacard.image

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Icone dei siti già scaricate, una per dominio, in `cache/site-icons/<dominio>.webp`: chi
 * aggiunge una seconda tessera dello stesso negozio (o cambia negozio avanti e indietro) non
 * rifà le richieste. Una copia più vecchia di [MAX_AGE_MS] si riscarica alla prossima richiesta;
 * se la rete non risponde si usa comunque quella vecchia. È una cache vera: Android può svuotarla
 * quando manca spazio, e le tessere non ne risentono perché hanno la propria copia in `files/images`.
 *
 * Accanto a ogni icona, `<dominio>.webp.src` ricorda l'indirizzo del logo del catalogo con cui è
 * stata scaricata (vuoto: ricerca automatica). Se il catalogo cambia il logo di un negozio (campo
 * `icon` nuovo o diverso), la copia non conta più come recente e si riscarica subito, invece di
 * aspettare [MAX_AGE_MS]. Le copie salvate prima del file `.src` contano come ricerca automatica.
 */
class SiteIconCache(private val dir: File) {

    /**
     * File WebP con l'icona di [domain], da copiare tra le immagini provvisorie; `null` se non si
     * trova. Con [refresh] si scarica sempre di nuovo (pulsante "Aggiorna icona"). [iconUrl] è
     * l'immagine del logo indicata dal catalogo, se c'è (stessa cache del dominio).
     */
    suspend fun get(domain: String, refresh: Boolean = false, iconUrl: String? = null): File? = withContext(Dispatchers.IO) {
        val name = fileName(domain) ?: return@withContext null
        val file = File(dir, name)
        val cached = file.takeIf { it.isFile && it.length() > 0 }
        if (!refresh && fresh(domain, iconUrl) != null) return@withContext cached
        val bitmap = SiteIconFetcher.fetch(domain, iconUrl)
        if (bitmap != null) {
            try {
                Bitmaps.writeWebp(bitmap, file)
                // L'indirizzo chiesto, anche se non ha risposto e l'icona viene dalla ricerca
                // automatica: così non si riprova a ogni apertura finché il catalogo non cambia.
                File(dir, name + SOURCE_SUFFIX).writeText(iconUrl.orEmpty())
                return@withContext file
            } catch (e: IOException) {
                // Si ricade sulla copia vecchia, se c'è.
            }
        }
        // Senza rete o sito irraggiungibile: meglio l'icona vecchia che nessuna.
        if (refresh) null else cached
    }

    /**
     * Copia di [domain] da usare senza riscaricarla: ha meno di [MAX_AGE_MS] ed è stata scaricata
     * con lo stesso logo del catalogo ([iconUrl]); `null` altrimenti.
     */
    fun fresh(domain: String, iconUrl: String?, now: Long = System.currentTimeMillis()): File? {
        val file = cached(domain) ?: return null
        return file.takeIf { isFresh(it.lastModified(), now) && sameSource(domain, iconUrl) }
    }

    /** La copia di [domain] (se c'è) è stata scaricata con il logo del catalogo [iconUrl]. */
    fun sameSource(domain: String, iconUrl: String?): Boolean {
        val name = fileName(domain) ?: return false
        val recorded = try {
            File(dir, name + SOURCE_SUFFIX).takeIf { it.isFile }?.readText()
        } catch (e: IOException) {
            null
        }
        return sourceMatches(recorded, iconUrl)
    }

    /** Copia già scaricata per [domain], anche vecchia; `null` se non c'è. */
    fun cached(domain: String): File? = file(domain)?.takeIf { it.isFile && it.length() > 0 }

    /** Dove sta (o starà) l'icona di [domain], senza toccare il disco; `null` se il dominio non è valido. */
    fun file(domain: String): File? = fileName(domain)?.let { File(dir, it) }

    companion object {
        /** Dopo 30 giorni l'icona si riscarica (il negozio potrebbe aver cambiato grafica). */
        val MAX_AGE_MS: Long = TimeUnit.DAYS.toMillis(30)

        fun isFresh(modified: Long, now: Long): Boolean = modified in (now - MAX_AGE_MS)..now

        private const val SOURCE_SUFFIX = ".src"

        /**
         * Il logo con cui è stata scaricata la copia ([recorded], `null` se non annotato: copie di
         * prima del file `.src`, ricerca automatica) è quello che il catalogo indica ora ([iconUrl]).
         */
        fun sourceMatches(recorded: String?, iconUrl: String?): Boolean =
            recorded.orEmpty().trim() == iconUrl.orEmpty().trim()

        /** Nome del file per [domain], solo con caratteri da dominio; `null` se non è valido. */
        fun fileName(domain: String): String? {
            val clean = domain.trim().lowercase(Locale.ROOT)
            if (clean.isEmpty() || clean.length > 253 || clean.startsWith('.')) return null
            if (!clean.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }) return null
            return "$clean.webp"
        }
    }
}
