package io.github.nianztianp.yurusaka.platform.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.os.Looper
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.nianztianp.yurusaka.core.model.LatLng
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** One-shot access to the device location through the Fused provider. */
@Singleton
class LocationProvider @Inject constructor(@ApplicationContext private val context: Context) {

    private val client by lazy { LocationServices.getFusedLocationProviderClient(context) }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Current position, or the last known one, or null without permission / fix. */
    @Suppress("MissingPermission")
    suspend fun currentLocation(): LatLng? {
        if (!hasPermission()) return null
        return try {
            val loc = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token).await()
                ?: client.lastLocation.await()
            loc?.let { LatLng(it.latitude, it.longitude) }
        } catch (_: SecurityException) {
            null
        } catch (_: ApiException) {
            null
        }
    }

    /** The last known position only (no new fix, cheap): for things like autocomplete distances. */
    @Suppress("MissingPermission")
    suspend fun lastKnownLocation(): LatLng? {
        if (!hasPermission()) return null
        return try {
            client.lastLocation.await()?.let { LatLng(it.latitude, it.longitude) }
        } catch (_: SecurityException) {
            null
        } catch (_: ApiException) {
            null
        }
    }

    /**
     * Live positions for follow mode (high accuracy, at most every [intervalMs]). Emits nothing without permission.
     * Collecting starts the updates and cancelling the collector stops them.
     */
    @Suppress("MissingPermission")
    fun updates(intervalMs: Long = 2_000L): Flow<LatLng> = callbackFlow {
        if (!hasPermission()) {
            close()
            return@callbackFlow
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateDistanceMeters(2f)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(LatLng(it.latitude, it.longitude)) }
            }
        }
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (_: SecurityException) {
            close()
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }
}
