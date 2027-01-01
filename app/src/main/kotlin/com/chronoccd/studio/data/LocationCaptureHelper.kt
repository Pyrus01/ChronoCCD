package com.chronoccd.studio.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.math.abs

internal data class GeoFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timeMs: Long
)

/**
 * Pure Android [LocationManager]-based helper that warms a fresh GPS/network/fused fix while the
 * camera viewfinder is open and supplies the best non-stale [Location] for EXIF geotagging
 * with zero capture latency and zero Play Services dependency.
 */
object LocationCaptureHelper {

    private const val MAX_STALE_AGE_MS = 24L * 60L * 60L * 1000L
    private const val FRESHNESS_WINDOW_MS = 2L * 60L * 1000L
    private const val CACHE_FAST_PATH_MS = 60_000L
    private const val UPDATE_INTERVAL_MS = 15_000L
    private const val UPDATE_MIN_DISTANCE_M = 15f

    @Volatile
    private var latestFix: Location? = null

    fun clearCachedFix() {
        latestFix = null
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = hasFineLocationPermission(context)
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun hasFineLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun updateLatestFix(loc: Location) {
        val nowMs = System.currentTimeMillis()
        val chosen = pickBetterLocation(latestFix, loc, nowMs)
        if (chosen != null) {
            latestFix = Location(chosen)
        }
    }

    internal fun isUsableGeoFix(fix: GeoFix, nowMs: Long): Boolean {
        if (!fix.latitude.isFinite() || !fix.longitude.isFinite()) return false
        if (abs(fix.latitude) > 90.0 || abs(fix.longitude) > 180.0) return false
        // Reject uninitialized (0.0, 0.0) Null Island coordinates
        if (abs(fix.latitude) < 1e-6 && abs(fix.longitude) < 1e-6) return false
        if (fix.timeMs > 0L && (nowMs - fix.timeMs) > MAX_STALE_AGE_MS) return false
        return true
    }

    /**
     * Picks the best fix among [candidates]: prefers significantly fresher fixes (> 2 min newer),
     * and when two fixes are within the 2-minute freshness window prefers higher accuracy.
     */
    internal fun selectBestGeoFix(candidates: List<GeoFix>, nowMs: Long): GeoFix? {
        var best: GeoFix? = null
        for (candidate in candidates) {
            if (!isUsableGeoFix(candidate, nowMs)) continue
            val current = best
            if (current == null) {
                best = candidate
                continue
            }
            val timeDelta = candidate.timeMs - current.timeMs
            val isSignificantlyNewer = timeDelta > FRESHNESS_WINDOW_MS
            val isSignificantlyOlder = timeDelta < -FRESHNESS_WINDOW_MS
            if (isSignificantlyNewer) {
                best = candidate
            } else if (!isSignificantlyOlder) {
                val candAcc = if (candidate.accuracyMeters > 0f) candidate.accuracyMeters else Float.MAX_VALUE
                val currAcc = if (current.accuracyMeters > 0f) current.accuracyMeters else Float.MAX_VALUE
                if (candAcc < currAcc || (candAcc == currAcc && timeDelta > 0L)) {
                    best = candidate
                }
            }
        }
        return best
    }

    /**
     * Starts lightweight location updates while the camera screen is active and returns a handle
     * that MUST be invoked on dispose/pause to cancel pending fixes and unregister the listener.
     */
    @SuppressLint("MissingPermission")
    fun startActiveUpdates(context: Context): () -> Unit {
        if (!hasLocationPermission(context)) {
            clearCachedFix()
            return {}
        }
        val appContext = context.applicationContext
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return {}

        // Seed latestFix immediately from last known provider locations
        getBestLastKnownLocation(appContext)

        val listener = LocationListener { loc -> updateLatestFix(loc) }
        val fineGranted = hasFineLocationPermission(appContext)
        val allProviders = runCatching { lm.allProviders }.getOrDefault(emptyList())

        fun tryRegister(provider: String): Boolean {
            if (provider !in allProviders) return false
            return runCatching {
                if (lm.isProviderEnabled(provider)) {
                    lm.requestLocationUpdates(
                        provider,
                        UPDATE_INTERVAL_MS,
                        UPDATE_MIN_DISTANCE_M,
                        listener,
                        Looper.getMainLooper()
                    )
                    true
                } else {
                    false
                }
            }.getOrDefault(false)
        }

        var registeredAny = false
        var primaryProvider: String? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && tryRegister(LocationManager.FUSED_PROVIDER)) {
            registeredAny = true
            primaryProvider = LocationManager.FUSED_PROVIDER
        }

        // Fall back to NETWORK / GPS if FUSED_PROVIDER is unavailable, disabled, or rejected
        if (!registeredAny) {
            val fallbacks = buildList {
                add(LocationManager.NETWORK_PROVIDER)
                if (fineGranted) add(LocationManager.GPS_PROVIDER)
            }
            for (provider in fallbacks) {
                if (tryRegister(provider)) {
                    registeredAny = true
                    if (primaryProvider == null) primaryProvider = provider
                }
            }
        }

        // Warm an immediate single-shot fix on cold launch when no fresh fix is cached
        var currentFixSignal: CancellationSignal? = null
        val seed = latestFix
        val needsImmediateFix = seed == null ||
            (System.currentTimeMillis() - seed.time) > FRESHNESS_WINDOW_MS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && needsImmediateFix) {
            val singleShotProvider = primaryProvider ?: buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
                if (fineGranted) add(LocationManager.GPS_PROVIDER)
            }.firstOrNull { provider ->
                provider in allProviders && runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false)
            }

            if (singleShotProvider != null) {
                val signal = CancellationSignal()
                val started = runCatching {
                    lm.getCurrentLocation(
                        singleShotProvider,
                        signal,
                        ContextCompat.getMainExecutor(appContext)
                    ) { loc ->
                        if (loc != null) updateLatestFix(loc)
                    }
                    true
                }.getOrDefault(false)
                if (started) {
                    currentFixSignal = signal
                }
            }
        }

        return {
            currentFixSignal?.let { signal ->
                runCatching { signal.cancel() }
            }
            if (registeredAny) {
                runCatching { lm.removeUpdates(listener) }
            }
        }
    }

    /**
     * Returns a defensive copy of the best available recent [Location], or `null` if permission
     * is not granted or no valid recent fix exists. Never blocks.
     */
    @SuppressLint("MissingPermission")
    fun getBestLastKnownLocation(context: Context): Location? {
        if (!hasLocationPermission(context)) {
            clearCachedFix()
            return null
        }

        val nowMs = System.currentTimeMillis()
        val cached = latestFix
        if (cached != null &&
            isUsableGeoFix(cached.toGeoFix(), nowMs) &&
            cached.time > 0L &&
            (nowMs - cached.time) in 0L..CACHE_FAST_PATH_MS
        ) {
            return Location(cached)
        }

        val appContext = context.applicationContext
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return cached?.takeIf { isUsableGeoFix(it.toGeoFix(), nowMs) }?.let { Location(it) }

        var best: Location? = cached?.takeIf { isUsableGeoFix(it.toGeoFix(), nowMs) }
        val fineGranted = hasFineLocationPermission(appContext)

        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (fineGranted) {
                add(LocationManager.GPS_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        for (provider in candidateProviders) {
            val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull() ?: continue
            best = pickBetterLocation(best, loc, nowMs)
        }

        if (best != null) {
            latestFix = Location(best)
        }
        return best?.let { Location(it) }
    }

    private fun Location.toGeoFix(): GeoFix = GeoFix(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = if (hasAccuracy()) accuracy else 0f,
        timeMs = time
    )

    private fun pickBetterLocation(current: Location?, candidate: Location, nowMs: Long): Location? {
        val candFix = candidate.toGeoFix()
        if (!isUsableGeoFix(candFix, nowMs)) return current
        if (current == null) return candidate
        val currFix = current.toGeoFix()
        val chosen = selectBestGeoFix(listOf(currFix, candFix), nowMs)
        return if (chosen == candFix) candidate else current
    }
}
