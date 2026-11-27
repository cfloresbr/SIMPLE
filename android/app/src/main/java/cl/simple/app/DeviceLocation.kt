package cl.simple.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.Executor
import java.util.function.Consumer
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Requests one fresh location while the reporting screen is visible. */
@Suppress("MissingPermission", "DEPRECATION")
internal suspend fun requestFreshDeviceLocation(context: Context): Location? {
    val hasFine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val hasCoarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return null

    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        if (hasFine) add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }
    val provider = providers.firstOrNull { candidate ->
        runCatching { manager.isProviderEnabled(candidate) }.getOrDefault(false)
    } ?: return null

    val fix = withTimeoutOrNull(20_000L) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            suspendCancellableCoroutine<Location?> { continuation ->
                val cancellation = CancellationSignal()
                val mainExecutor = Executor { command ->
                    Handler(Looper.getMainLooper()).post(command)
                }
                try {
                    manager.getCurrentLocation(
                        provider,
                        cancellation,
                        mainExecutor,
                        Consumer { location ->
                            if (continuation.isActive) continuation.resume(location)
                        }
                    )
                } catch (_: SecurityException) {
                    if (continuation.isActive) continuation.resume(null)
                } catch (_: IllegalArgumentException) {
                    if (continuation.isActive) continuation.resume(null)
                }
                continuation.invokeOnCancellation { cancellation.cancel() }
            }
        } else {
            suspendCancellableCoroutine<Location?> { continuation ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (continuation.isActive) continuation.resume(location)
                        runCatching { manager.removeUpdates(this) }
                    }

                    override fun onProviderDisabled(providerName: String) {
                        if (continuation.isActive) continuation.resume(null)
                        runCatching { manager.removeUpdates(this) }
                    }
                }
                try {
                    manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                    continuation.invokeOnCancellation { manager.removeUpdates(listener) }
                } catch (_: SecurityException) {
                    if (continuation.isActive) continuation.resume(null)
                } catch (_: IllegalArgumentException) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        }
    } ?: return null

    return fix.takeIf(::isFreshDeviceLocation)
}

internal fun isFreshDeviceLocation(location: Location): Boolean {
    val ageNanos = SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos
    return ageNanos in 0..120_000_000_000L
}
