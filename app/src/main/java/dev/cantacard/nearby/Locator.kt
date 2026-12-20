package dev.cantacard.nearby

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Posizione del telefono con il `LocationManager` del framework: niente Google Play Services, che
 * aggiungerebbe una libreria e non c'è su tutti i telefoni. Solo su richiesta o mentre la lista è
 * aperta ([updates]), mai in background.
 */
class Locator(private val context: Context) {

    private val manager: LocationManager? = context.getSystemService(LocationManager::class.java)

    /** Posizione precisa concessa (quella approssimativa, ~2 km, non distingue un negozio dall'altro). */
    fun hasPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * L'ultima posizione già nota al telefono (istantanea, nessun consumo), se non più vecchia di
     * [maxAgeMs] e precisa almeno quanto [maxAccuracy] metri.
     */
    @SuppressLint("MissingPermission")
    fun lastKnown(maxAgeMs: Long, maxAccuracy: Float): Fix? {
        val manager = manager ?: return null
        if (!hasPermission()) return null
        val now = SystemClock.elapsedRealtimeNanos()
        return try {
            manager.getProviders(true)
                .mapNotNull { manager.getLastKnownLocation(it) }
                .filter { (now - it.elapsedRealtimeNanos) / 1_000_000 <= maxAgeMs && it.hasAccuracy() && it.accuracy <= maxAccuracy }
                .minByOrNull { it.accuracy }
                ?.toFix()
        } catch (e: SecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /** Una posizione nuova, aspettando al massimo [timeoutMs]; `null` se non arriva o non si può. */
    suspend fun current(timeoutMs: Long): Fix? {
        if (timeoutMs <= 0 || !hasPermission()) return null
        val manager = manager ?: return null
        val provider = provider(manager) ?: return null
        return withContext(Dispatchers.Main) {
            withTimeoutOrNull(timeoutMs) { request(manager, provider) }
        }
    }

    /**
     * Posizioni man mano che arrivano, finché il flusso è raccolto (la lista aperta): la prima appena
     * c'è, poi al massimo una ogni [intervalMs] e solo dopo uno spostamento di [minDistanceM] metri
     * (il fornitore filtra da sé, così fermi in un negozio non arriva quasi niente). Chiuso il
     * flusso, la richiesta si toglie. Vuoto senza permesso o senza fornitori.
     */
    @SuppressLint("MissingPermission")
    fun updates(intervalMs: Long, minDistanceM: Float): Flow<Fix> {
        if (!hasPermission()) return emptyFlow()
        val manager = manager ?: return emptyFlow()
        val provider = provider(manager) ?: return emptyFlow()
        return callbackFlow {
            // Prima di Android 11 i metodi dell'interfaccia non hanno un'implementazione predefinita.
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    trySend(location.toFix())
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                override fun onProviderEnabled(provider: String) = Unit
                override fun onProviderDisabled(provider: String) = Unit
            }
            try {
                manager.requestLocationUpdates(provider, intervalMs, minDistanceM, listener, Looper.getMainLooper())
            } catch (e: SecurityException) {
                close()
            } catch (e: IllegalArgumentException) {
                close()
            }
            awaitClose { manager.removeUpdates(listener) }
        }.flowOn(Dispatchers.Main)
    }

    /** Fornitore migliore disponibile: fuso (Android 12+), poi rete (Wi-Fi, al chiuso), poi GPS. */
    private fun provider(manager: LocationManager): String? = try {
        val all = manager.allProviders
        listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER,
        ).firstOrNull { it in all && manager.isProviderEnabled(it) }
    } catch (e: RuntimeException) {
        null
    }

    @SuppressLint("MissingPermission")
    private suspend fun request(manager: LocationManager, provider: String): Fix? =
        suspendCancellableCoroutine { cont ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    manager.getCurrentLocation(provider, signal, context.mainExecutor) { location ->
                        if (cont.isActive) cont.resume(location?.toFix())
                    }
                } else {
                    // Prima di Android 11 i metodi dell'interfaccia non hanno un'implementazione
                    // predefinita: vanno scritti tutti.
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location.toFix())
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                        override fun onProviderEnabled(provider: String) = Unit
                        override fun onProviderDisabled(provider: String) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    cont.invokeOnCancellation { manager.removeUpdates(listener) }
                    @Suppress("DEPRECATION")
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            } catch (e: SecurityException) {
                if (cont.isActive) cont.resume(null)
            } catch (e: IllegalArgumentException) {
                if (cont.isActive) cont.resume(null)
            }
        }

    private fun Location.toFix(): Fix = Fix(latitude, longitude, if (hasAccuracy()) accuracy else Float.MAX_VALUE)
}
