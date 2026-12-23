package dev.cantacard.nearby

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * File dei punti vendita OSM ([StorePlaces]) scaricato da GitHub, solo con le tessere vicine attive
 * (scelta dell'utente: l'APK non lo contiene). Poi si ricontrolla al massimo ogni 14 giorni (il file esce il 2 e il 16 del mese); senza
 * rete si usa sempre la copia salvata. Mostrare una tessera non dipende mai da questo file.
 */
class StorePlacesRepository(context: Context) {

    /** Stato per le impostazioni: `count == 0` = nessun file ancora. */
    data class Status(
        val count: Int = 0,
        val version: Long = 0L,
        val downloading: Boolean = false,
        val failed: Boolean = false,
    )

    private val file = AtomicFile(File(context.filesDir, "places/places.txt"))
    private val prefs = context.getSharedPreferences("places", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    @Volatile private var cached: Pair<Long, StorePlaces>? = null

    /** Punti vendita salvati (letti una volta e tenuti in memoria), `null` se non c'è il file. */
    suspend fun load(): StorePlaces? = withContext(Dispatchers.IO) {
        val modified = file.baseFile.lastModified()
        if (modified == 0L) return@withContext null
        cached?.takeIf { it.first == modified }?.let { return@withContext it.second }
        val places = read() ?: return@withContext null
        cached = modified to places
        _status.update { it.copy(count = places.count, version = places.version) }
        places
    }

    /**
     * Scarica il file se manca, se è più vecchio di 14 giorni o se [force]. `true` se c'è un file
     * utilizzabile dopo il controllo.
     */
    suspend fun refresh(force: Boolean): Boolean = lock.withLock {
        withContext(Dispatchers.IO) {
            val exists = file.baseFile.exists()
            val last = prefs.getLong(KEY_LAST_CHECK, 0L)
            if (!force && exists && System.currentTimeMillis() - last in 0 until CHECK_INTERVAL_MS) {
                if (_status.value.count == 0) load()
                return@withContext true
            }
            _status.update { it.copy(downloading = true, failed = false) }
            val bytes = download()
            val places = bytes?.let { parse(it) }?.takeIf { it.count >= MIN_STORES }
            if (bytes == null || places == null) {
                _status.update { it.copy(downloading = false, failed = true) }
                if (exists) load()
                return@withContext exists
            }
            prefs.edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            val current = if (exists) load() else null
            if (current == null || places.version >= current.version) {
                try {
                    write(bytes)
                    cached = file.baseFile.lastModified() to places
                } catch (e: IOException) {
                    Log.w(TAG, "Impossibile salvare le posizioni dei negozi", e)
                }
            }
            val shown = if (current != null && current.version > places.version) current else places
            _status.value = Status(count = shown.count, version = shown.version)
            true
        }
    }

    /** Funzione disattivata: il file non serve più. */
    suspend fun delete() = lock.withLock {
        withContext(Dispatchers.IO) {
            file.delete()
            cached = null
            prefs.edit().remove(KEY_LAST_CHECK).apply()
            _status.value = Status()
        }
    }

    private fun read(): StorePlaces? = try {
        parse(file.readFully())
    } catch (e: FileNotFoundException) {
        null
    } catch (e: IOException) {
        null
    }

    private fun parse(bytes: ByteArray): StorePlaces? = bytes.inputStream().bufferedReader().use { StorePlaces.parse(it) }

    private fun write(bytes: ByteArray) {
        file.baseFile.parentFile?.mkdirs()
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }

    /** Il server lo manda compresso (gzip, decompresso da `HttpURLConnection`): ~600 KB scaricati con farmacie e biblioteche. */
    private fun download(): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(URL_PLACES).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                useCaches = false
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) return null
                }
                out.toByteArray()
            }
        } catch (e: IOException) {
            null
        } catch (e: RuntimeException) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val TAG = "StorePlaces"
        const val URL_PLACES = "https://raw.githubusercontent.com/LoLler111/CantaCard/main/places/places.txt"
        const val KEY_LAST_CHECK = "lastCheck"
        const val CHECK_INTERVAL_MS = 14L * 24 * 60 * 60 * 1000
        const val MAX_BYTES = 8 * 1024 * 1024

        /** Meno negozi di così: file troncato o sbagliato, si tiene quello vecchio. */
        const val MIN_STORES = 1_000
    }
}
