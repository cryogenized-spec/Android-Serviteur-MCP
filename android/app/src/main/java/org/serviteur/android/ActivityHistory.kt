package org.serviteur.android

import android.Manifest
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONObject
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityRecognitionResult
import com.google.android.gms.location.DetectedActivity

/** User-started low-frequency motion classifications from Google Play services, not continuous raw sensors. */
object ActivityHistory {
    const val ACTION = "org.serviteur.android.MOTION_RECOGNITION"
    @Volatile private var state = "stopped"
    @Volatile private var lastError = ""
    @Volatile private var lastEventMs = 0L
    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(context, 401,
        Intent(context, MotionReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    private fun permission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 29 || context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    fun status(context: Context): JSONObject = JSONObject().put("state", state)
        .put("lastError", lastError).put("lastEventUnixMs", lastEventMs)
        .put("recordingMode", "opt-in, approximate 30-second Google activity classifications")
        .put("retentionDays", ContextStore(context).use { it.retentionDays() })

    @Synchronized fun start(activity: MainActivity): JSONObject {
        check(SessionService.active && MainActivity.visibleActivity === activity && activity.hasWindowFocus())
        check(!activity.getSystemService(KeyguardManager::class.java).isDeviceLocked)
        check(permission(activity)) { "Grant Android physical activity permission first" }
        check(state == "stopped" || state == "error") { "Activity recognition already started or starting" }
        state = "starting"
        lastError = ""
        try {
            ActivityRecognition.getClient(activity).requestActivityUpdates(30_000L, pending(activity))
                .addOnSuccessListener { if (state == "starting") state = "recording" }
                .addOnFailureListener { e -> state = "error"; lastError = e.javaClass.simpleName }
        } catch (e: Exception) { state = "error"; lastError = e.javaClass.simpleName }
        return status(activity)
    }

    @Synchronized fun stop(context: Context): JSONObject {
        state = "stopped"
        runCatching { ActivityRecognition.getClient(context).removeActivityUpdates(pending(context)) }
        return status(context)
    }

    fun accept(context: Context, intent: Intent) {
        if (state != "recording" || !SessionService.active || !permission(context)) return
        if (!ActivityRecognitionResult.hasResult(intent)) return
        val result = ActivityRecognitionResult.extractResult(intent) ?: return
        val best = result.mostProbableActivity ?: return
        val label = when (best.type) {
            DetectedActivity.STILL -> "stationary"
            DetectedActivity.WALKING -> "walking"
            DetectedActivity.RUNNING -> "running"
            DetectedActivity.ON_BICYCLE -> "cycling"
            DetectedActivity.IN_VEHICLE -> "in_vehicle"
            DetectedActivity.ON_FOOT -> "on_foot"
            DetectedActivity.TILTING -> "tilting"
            else -> "unknown"
        }
        val now = System.currentTimeMillis()
        val detectedAt = result.time.takeIf { it > 0L && it <= now } ?: now
        try {
            ContextStore(context).use { it.append("motion", JSONObject()
                .put("activity", label).put("confidencePercent", best.confidence)
                .put("source", "google_activity_recognition")
                .put("observedAtUnixMs", detectedAt)
                .put("receivedAtUnixMs", now)
                .put("detectedElapsedRealtimeMs", result.elapsedRealtimeMillis)
                .put("classificationIsProbabilistic", true), detectedAt) }
            lastEventMs = detectedAt
        } catch (e: Exception) { lastError = e.javaClass.simpleName }
    }
}

class MotionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ActivityHistory.ACTION) ActivityHistory.accept(context, intent)
    }
}
