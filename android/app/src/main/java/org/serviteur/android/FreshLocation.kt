package org.serviteur.android

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject

/** A foreground, cancellable single-fix request. Android permission remains authoritative. */
object FreshLocation {
    private val main = Handler(Looper.getMainLooper())
    private var signal: CancellationSignal? = null
    private var timeout: Runnable? = null
    private var fix: Location? = null
    private var preciseAtRequest = false
    private var state = "idle"
    private var provider: String? = null
    private var startedAt = 0L

    private fun granted(activity: MainActivity, permission: String) =
        activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    fun clear() {
        check(Looper.myLooper() == Looper.getMainLooper())
        timeout?.let { main.removeCallbacks(it) }
        timeout = null
        signal?.cancel()
        signal = null
        fix = null
        preciseAtRequest = false
        state = "idle"
        provider = null
        startedAt = 0L
    }

    fun start(activity: MainActivity, mode: String): JSONObject {
        check(Looper.myLooper() == Looper.getMainLooper())
        check(SessionService.active && MainActivity.visibleActivity === activity && activity.hasWindowFocus())
        require(mode in listOf("automatic", "gps", "network"))
        val precise = granted(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = granted(activity, Manifest.permission.ACCESS_COARSE_LOCATION)
        check(precise || coarse) { "Grant Android location permission first" }
        if (Build.VERSION.SDK_INT < 30) return JSONObject().put("state", "unsupported_android_version")
        val manager = activity.getSystemService(LocationManager::class.java)
        val enabled = manager.getProviders(true)
        val chosen = when (mode) {
            "gps" -> LocationManager.GPS_PROVIDER.takeIf { precise && it in enabled }
            "network" -> LocationManager.NETWORK_PROVIDER.takeIf { it in enabled }
            else -> listOfNotNull("fused".takeIf { it in enabled },
                LocationManager.GPS_PROVIDER.takeIf { precise && it in enabled },
                LocationManager.NETWORK_PROVIDER.takeIf { it in enabled }).firstOrNull()
        } ?: return JSONObject().put("state", "provider_unavailable_or_permission_denied")
        clear()
        val request = CancellationSignal()
        signal = request
        provider = chosen
        preciseAtRequest = precise
        startedAt = SystemClock.elapsedRealtime()
        state = "acquiring"
        val stop = Runnable {
            if (signal === request) {
                request.cancel()
                signal = null
                timeout = null
                state = "timeout"
            }
        }
        timeout = stop
        main.postDelayed(stop, 30_000)
        try {
            manager.getCurrentLocation(chosen, request, activity.mainExecutor) { result ->
                if (signal !== request) return@getCurrentLocation
                main.removeCallbacks(stop)
                signal = null
                timeout = null
                if (!SessionService.active || MainActivity.visibleActivity !== activity || !activity.hasWindowFocus()) {
                    clear()
                    return@getCurrentLocation
                }
                if (!granted(activity, Manifest.permission.ACCESS_FINE_LOCATION) &&
                    !granted(activity, Manifest.permission.ACCESS_COARSE_LOCATION)) {
                    clear()
                    return@getCurrentLocation
                }
                fix = result?.let { Location(it) }
                state = if (fix == null) "no_fix" else "fix_available"
            }
        } catch (_: Exception) {
            main.removeCallbacks(stop)
            signal = null
            timeout = null
            request.cancel()
            state = "request_failed"
        }
        return status()
    }

    fun status(): JSONObject {
        check(Looper.myLooper() == Looper.getMainLooper())
        val result = JSONObject().put("state", state).put("provider", provider ?: JSONObject.NULL)
        if (startedAt > 0) result.put("elapsedMs", SystemClock.elapsedRealtime() - startedAt)
        fix?.let {
            result.put("fixAgeMs", ((SystemClock.elapsedRealtimeNanos()-it.elapsedRealtimeNanos)/1_000_000L).coerceAtLeast(0))
            result.put("accuracyM", if (it.hasAccuracy()) it.accuracy.toDouble() else JSONObject.NULL)
        }
        return result
    }

    fun latest(activity: MainActivity): Location? {
        check(Looper.myLooper() == Looper.getMainLooper())
        val precise = granted(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        if (preciseAtRequest && !precise) return null
        if (!precise && !granted(activity, Manifest.permission.ACCESS_COARSE_LOCATION)) return null
        return fix?.let { Location(it) }
    }
}
