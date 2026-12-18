package dev.cantacard.nearby

import android.content.Context
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Posizione inventata per i test sull'emulatore. I fornitori di posizione del telefono (fuso, rete,
 * GPS) vengono sostituiti da fornitori di prova del `LocationManager`: [Locator] legge la posizione
 * dal framework come sul telefono, solo che è quella scelta dal test. Serve il permesso "posizione
 * fittizia" (app op `mock_location`), dato con un comando della shell; il permesso di posizione
 * dell'app va concesso prima ([grantLocation]).
 */
class MockLocation(private val context: Context) {

    private val manager: LocationManager = context.getSystemService(LocationManager::class.java)
    private val added = mutableListOf<String>()

    private var repeater: ScheduledExecutorService? = null

    /**
     * Da qui a [clear] la posizione è ([lat], [lon]), rimandata ogni mezzo secondo come fa un GPS:
     * vale sia per l'ultima posizione nota sia per una richiesta di posizione nuova. Non si
     * controlla leggendola da qui: con l'app in background (prima di aprire la lista) Android non
     * dà posizioni a chi ha il permesso solo "mentre usi l'app".
     */
    fun set(lat: Double, lon: Double, accuracy: Float = ACCURACY) {
        shell("appops set ${context.packageName} android:mock_location allow")
        enableLocation()
        for (name in PROVIDERS) {
            if (name in added) continue
            try {
                @Suppress("DEPRECATION")
                manager.addTestProvider(
                    name, false, false, false, false, true, true, true,
                    Criteria.POWER_LOW, Criteria.ACCURACY_FINE,
                )
                manager.setTestProviderEnabled(name, true)
                added += name
            } catch (e: RuntimeException) {
                // Un fornitore che questo Android non lascia sostituire: bastano gli altri.
            }
        }
        check(LocationManager.GPS_PROVIDER in added) { "Fornitore di posizione di prova non disponibile" }
        repeater?.shutdownNow()
        // La prima volta subito, e senza nascondere gli errori.
        manager.setTestProviderLocation(LocationManager.GPS_PROVIDER, location(LocationManager.GPS_PROVIDER, lat, lon, accuracy))
        report(lat, lon, accuracy)
        repeater = Executors.newSingleThreadScheduledExecutor().apply {
            scheduleWithFixedDelay({ report(lat, lon, accuracy) }, REPEAT_MS, REPEAT_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** Toglie i fornitori di prova: tornano quelli del telefono. */
    fun clear() {
        repeater?.let {
            it.shutdownNow()
            it.awaitTermination(2, TimeUnit.SECONDS)
        }
        repeater = null
        added.forEach { runCatching { manager.removeTestProvider(it) } }
        added.clear()
        shell("appops set ${context.packageName} android:mock_location default")
    }

    private fun report(lat: Double, lon: Double, accuracy: Float) {
        for (name in added) {
            runCatching { manager.setTestProviderLocation(name, location(name, lat, lon, accuracy)) }
        }
    }

    /** Posizione del telefono accesa (sugli emulatori di solito lo è già). */
    private fun enableLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && manager.isLocationEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) shell("cmd location set-location-enabled true")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || !manager.isLocationEnabled) {
            shell("settings put secure location_mode 3")
        }
    }

    private fun location(provider: String, lat: Double, lon: Double, accuracy: Float) = Location(provider).apply {
        latitude = lat
        longitude = lon
        this.accuracy = accuracy
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }

    companion object {
        /** Precisione di un GPS all'aperto: il raggio della riga resta il minimo (150 m). */
        const val ACCURACY = 3f
        private const val REPEAT_MS = 500L

        /** Gli stessi che prova [Locator]; "fused" esiste come fornitore pubblico da Android 12. */
        private val PROVIDERS = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            "fused",
        )

        /** Permesso di posizione precisa (e approssimativa) all'app, come dopo il sì dell'utente. */
        fun grantLocation(context: Context) {
            shell("pm grant ${context.packageName} android.permission.ACCESS_FINE_LOCATION")
            shell("pm grant ${context.packageName} android.permission.ACCESS_COARSE_LOCATION")
        }

        /** Comando della shell del telefono (con i permessi della shell), aspettando che finisca. */
        fun shell(command: String): String =
            ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
            ).use { it.readBytes().decodeToString() }
    }
}
