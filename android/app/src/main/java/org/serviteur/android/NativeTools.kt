package org.serviteur.android

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.OpenableColumns
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.atomic.AtomicLong

/** Native, user-visible Android APIs; not an unrestricted cross-app or shell bridge. */
class NativeTools(private val context: Context) {
    companion object {
        val names = listOf("thermal_status", "screen_status", "audio_status", "connectivity_details",
            "camera_inventory", "location_status", "location_get", "location_refresh", "location_refresh_status", "apps_list", "app_open", "app_share_text", "app_compose_email", "app_view_url",
            "settings_open", "haptic_feedback", "notifications_status", "notification_post",
            "files_selected_metadata", "files_selected_read_text", "files_selected_read_chunk",
            "activity_start", "activity_stop", "activity_status", "history_get", "history_summary", "history_clear",
            "screen_share_status", "screen_share_snapshot", "wake_status", "wake_registration_token",
            "app_share_selected_document", "app_view_selected_document", "app_dial", "app_sms_draft", "app_open_map",
            "screen_control_status", "screen_control_inspect", "screen_control_click", "screen_control_fill", "screen_control_scroll",
            "history_record_orientation", "history_record_location", "history_mark", "history_settings", "history_set_retention")
        private val documentGeneration = AtomicLong(0L)
        private val documentSendLock = Any()
        @Volatile var selectedDocument: Uri? = null
            set(value) {
                // The owner revocation and the final WebSocket enqueue share this
                // monitor. After revocation returns, no old document result can be sent.
                synchronized(documentSendLock) {
                    field = value
                    documentGeneration.incrementAndGet()
                }
            }
        data class DocumentGrant(val uri: Uri, val generation: Long)
        fun documentGrant(): DocumentGrant? = synchronized(documentSendLock) {
            selectedDocument?.let { DocumentGrant(it, documentGeneration.get()) }
        }
        fun sendWhileDocumentAuthorized(grant: DocumentGrant, send: () -> Unit): Boolean =
            synchronized(documentSendLock) {
                if (!documentAuthorized(grant.uri, grant.generation)) false
                else { send(); true }
            }
        private fun documentAuthorized(uri: Uri, generation: Long): Boolean =
            SessionService.active && selectedDocument == uri && documentGeneration.get() == generation
        private const val MAX_TEXT_BYTES = 65536
        private const val MESSAGE_CHANNEL = "serviteur_messages"
        private const val MESSAGE_ID = 102
    }

    fun execute(tool: String, args: JSONObject): JSONObject {
        when (tool) {
            "app_open", "settings_open", "haptic_feedback", "notification_post", "files_selected_read_chunk", "location_refresh", "app_share_text", "app_compose_email", "app_view_url", "history_get", "history_summary", "app_dial", "app_sms_draft", "app_open_map", "screen_control_click", "screen_control_fill", "screen_control_scroll", "history_mark", "history_set_retention" -> Unit
            else -> require(args.length() == 0) { "Unexpected arguments" }
        }
        return when (tool) {
            "thermal_status" -> thermal()
            "screen_status" -> screen()
            "audio_status" -> audio()
            "connectivity_details" -> connectivity()
            "camera_inventory" -> cameras()
            "location_status" -> locationStatus()
            "location_get" -> location()
            "location_refresh" -> { require(args.length() == 1 && args.opt("provider") is String); FreshLocation.start(foreground(), args.getString("provider")) }
            "location_refresh_status" -> { foreground(); FreshLocation.status() }
            "activity_start" -> ActivityHistory.start(foreground())
            "activity_stop" -> { foreground(); ActivityHistory.stop(context) }
            "activity_status" -> ActivityHistory.status(context)
            "history_get" -> history(args, false)
            "history_summary" -> history(args, true)
            "history_clear" -> { ContextStore(context).use { it.clearAll() }; JSONObject().put("cleared",true) }
            "history_record_orientation" -> recordOrientation()
            "history_record_location" -> recordLocation()
            "history_mark" -> markHistory(args)
            "history_settings" -> ContextStore(context).use { it.settings() }
            "history_set_retention" -> {
                require(args.length() == 1 && args.opt("days") is Int)
                ContextStore(context).use { it.setRetentionDays(args.getInt("days")) }
            }
            "screen_share_status" -> ScreenCaptureService.status()
            "screen_share_snapshot" -> ScreenCaptureService.snapshot()
            "wake_status" -> WakeConfig.status(context)
            "wake_registration_token" -> { foreground(); JSONObject().put("token",WakeConfig.registrationToken(context)) }
            "app_share_selected_document", "app_view_selected_document", "app_dial", "app_sms_draft", "app_open_map" -> appIntegration(tool,args)
            "screen_control_status" -> ServiteurAccessibilityService.status(context)
            "screen_control_inspect", "screen_control_click", "screen_control_fill", "screen_control_scroll" -> ServiteurAccessibilityService.execute(tool,args)
            "apps_list" -> apps()
            "app_open" -> openApp(args)
            "app_share_text", "app_compose_email", "app_view_url" -> appIntent(tool, args)
            "settings_open" -> openSettings(args)
            "haptic_feedback" -> vibrate(args)
            "notifications_status" -> notificationStatus()
            "notification_post" -> postNotification(args)
            "files_selected_metadata" -> documentMetadata(requireDocument())
            "files_selected_read_text" -> readDocument()
            "files_selected_read_chunk" -> readChunk(args)
            else -> error("Unsupported native tool")
        }
    }
    private fun recordOrientation(): JSONObject {
        check(SessionService.active && !context.getSystemService(KeyguardManager::class.java).isDeviceLocked)
        val reading = PhysicalSensors(context).orientation()
        check(reading.optString("orientationStatus") == "ok" || reading.has("level")) { "No physical orientation observation available" }
        ContextStore(context).use { it.append("orientation",reading) }
        return JSONObject().put("recorded",true).put("kind","orientation")
            .put("source","device orientation, not human body direction")
    }
    private fun recordLocation(): JSONObject {
        val result = location()
        check(result.has("latitude") && result.has("longitude")) { "No location fix available" }
        val age = result.optLong("ageMs",Long.MAX_VALUE)
        check(age in 0..600000) { "Location fix older than 10 minutes; refresh it explicitly first" }
        ContextStore(context).use { it.append("location",result) }
        return JSONObject().put("recorded",true).put("kind","location")
            .put("ageMs",age).put("accuracyM",result.opt("accuracyM") ?: JSONObject.NULL)
    }
    private fun markHistory(args: JSONObject): JSONObject {
        require(args.length() == 2 && args.opt("label") is String && args.opt("note") is String)
        val label = args.getString("label")
        val note = args.getString("note")
        require(label.isNotBlank() && label.length <= 80 && note.length <= 1024)
        ContextStore(context).use { it.append("manual",JSONObject()
            .put("label",label).put("note",note).put("source","manual_or_user_requested")) }
        return JSONObject().put("recorded",true).put("kind","manual")
    }
    private fun history(args: JSONObject, summary: Boolean): JSONObject {
        require(args.length() == if (summary) 1 else 2)
        val since = args.getLong("sinceUnixMs")
        require(since >= 0)
        return ContextStore(context).use {
            if (summary) it.summary(since)
            else it.recent(since, args.getInt("limit"))
        }
    }
    private fun foreground(): MainActivity {
        val activity = MainActivity.visibleActivity ?: error("Open Android Serviteur first")
        check(activity.hasWindowFocus() && !context.getSystemService(KeyguardManager::class.java).isDeviceLocked) { "Device must be unlocked and Serviteur visible" }
        return activity
    }
    private fun thermal(): JSONObject {
        val power = context.getSystemService(PowerManager::class.java)
        return JSONObject().put("thermalStatus", if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus else JSONObject.NULL)
            .put("powerSaveMode", power.isPowerSaveMode)
    }
    private fun screen(): JSONObject {
        val power = context.getSystemService(PowerManager::class.java)
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        return JSONObject().put("interactive", power.isInteractive).put("deviceLocked", keyguard.isDeviceLocked)
            .put("screenCaptureSupported", true).put("screenShare",ScreenCaptureService.status())
    }
    private fun audio(): JSONObject {
        val manager = context.getSystemService(AudioManager::class.java)
        val streams = JSONArray()
        for ((name, stream) in listOf("media" to AudioManager.STREAM_MUSIC, "ring" to AudioManager.STREAM_RING,
                "alarm" to AudioManager.STREAM_ALARM, "notification" to AudioManager.STREAM_NOTIFICATION)) {
            streams.put(JSONObject().put("name", name).put("volume", manager.getStreamVolume(stream))
                .put("maximum", manager.getStreamMaxVolume(stream)).put("muted", manager.isStreamMute(stream)))
        }
        return JSONObject().put("streams", streams).put("ringerMode", manager.ringerMode)
    }
    private fun connectivity(): JSONObject {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val caps = manager.getNetworkCapabilities(manager.activeNetwork)
            ?: return JSONObject().put("connected", false)
        return JSONObject().put("connected", true)
            .put("estimatedDownstreamKbps", caps.linkDownstreamBandwidthKbps)
            .put("estimatedUpstreamKbps", caps.linkUpstreamBandwidthKbps)
            .put("metered", manager.isActiveNetworkMetered)
            .put("validated", caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED))
    }
    private fun cameras(): JSONObject {
        val manager = context.getSystemService(CameraManager::class.java)
        val cameras = JSONArray()
        for (id in manager.cameraIdList) {
            val c = manager.getCameraCharacteristics(id)
            val facing = when(c.get(CameraCharacteristics.LENS_FACING)) {
                CameraCharacteristics.LENS_FACING_FRONT -> "front"
                CameraCharacteristics.LENS_FACING_BACK -> "back"
                CameraCharacteristics.LENS_FACING_EXTERNAL -> "external"
                else -> "unknown"
            }
            cameras.put(JSONObject().put("cameraId", id).put("facing", facing)
                .put("flashAvailable", c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) ?: false)
                .put("sensorOrientationDeg", c.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: JSONObject.NULL))
        }
        return JSONObject().put("cameras", cameras).put("capturesImages", false)
    }
    private fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    private fun locationStatus(): JSONObject {
        val manager = context.getSystemService(LocationManager::class.java)
        return JSONObject().put("approximateGranted", granted(Manifest.permission.ACCESS_COARSE_LOCATION))
            .put("preciseGranted", granted(Manifest.permission.ACCESS_FINE_LOCATION))
            .put("enabledProviders", JSONArray(manager.getProviders(true)))
            .put("collectionMode", "foreground cached or cancellable one-shot fix")
            .put("refreshSupported", Build.VERSION.SDK_INT >= 30)
    }
    private fun location(): JSONObject {
        val activity = foreground()
        val precise = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        check(precise || granted(Manifest.permission.ACCESS_COARSE_LOCATION)) { "Grant location permission on the phone first" }
        val manager = context.getSystemService(LocationManager::class.java)
        val providers = manager.getProviders(true).filter { precise || it == LocationManager.NETWORK_PROVIDER }
        val refreshed = FreshLocation.latest(activity)
        val fix = (providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() } + listOfNotNull(refreshed))
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?: return JSONObject().put("status", "no_cached_fix")
        val ageMs = ((SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1000000).coerceAtLeast(0)
        return JSONObject().put("status", if (refreshed != null && fix.elapsedRealtimeNanos == refreshed.elapsedRealtimeNanos) "current_location_result" else "cached").put("latitude", fix.latitude).put("longitude", fix.longitude)
            .put("accuracyM", if (fix.hasAccuracy()) fix.accuracy.toDouble() else JSONObject.NULL)
            .put("provider", fix.provider).put("ageMs", ageMs).put("timeUnixMs", fix.time)
            .put("precisePermission", precise)
    }
    private fun apps(): JSONObject {
        foreground()
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = context.packageManager.queryIntentActivities(query, 0)
            .distinctBy { it.activityInfo.packageName }.sortedBy { it.activityInfo.packageName }
        return JSONObject().put("apps", JSONArray(apps.map {
            JSONObject().put("package", it.activityInfo.packageName)
                .put("label", it.loadLabel(context.packageManager).toString())
        }))
    }
    private fun appIntegration(tool: String,args: JSONObject): JSONObject {
        val activity = foreground()
        fun number(): String {
            val number = args.getString("number")
            require(number.length in 1..32 && number.matches(Regex("[+0-9() .-]+")))
            return number
        }
        val intent = when (tool) {
            "app_share_selected_document", "app_view_selected_document" -> {
                require(args.length() == 0)
                val uri = requireDocument()
                val type = context.contentResolver.getType(uri) ?: "application/octet-stream"
                if (tool == "app_share_selected_document") {
                    Intent(Intent.ACTION_SEND).apply {
                        setType(type)
                        putExtra(Intent.EXTRA_STREAM,uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        clipData = android.content.ClipData.newRawUri("Selected document",uri)
                    }
                } else {
                    Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri,type)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        clipData = android.content.ClipData.newRawUri("Selected document",uri)
                    }
                }
            }
            "app_dial" -> {
                require(args.length() == 1)
                Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",number(),null))
            }
            "app_sms_draft" -> {
                require(args.length() == 2)
                val recipient = number()
                val body = args.getString("text")
                require(body.length <= 2000)
                Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",recipient,null))
                    .putExtra("sms_body",body)
            }
            "app_open_map" -> {
                require(args.length() == 2)
                val lat = args.getDouble("latitude")
                val lon = args.getDouble("longitude")
                require(lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0)
                Intent(Intent.ACTION_VIEW,Uri.parse("geo:$lat,$lon?q=$lat,$lon"))
            }
            else -> error("Unsupported integration")
        }
        activity.startActivity(Intent.createChooser(intent,"Choose an app"))
        return JSONObject().put("accepted",true).put("completed",false).put("status","chooser_requested")
    }
    private fun appIntent(tool: String, args: JSONObject): JSONObject {
        val activity = foreground()
        fun field(key: String, max: Int): String {
            require(args.opt(key) is String)
            return args.getString(key).also { require(it.length <= max) }
        }
        val intent = when (tool) {
            "app_share_text" -> {
                require(args.length() == 1)
                val text = field("text", 16384)
                require(text.isNotBlank())
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
            }
            "app_compose_email" -> {
                require(args.length() == 3)
                val recipient = field("recipient", 254)
                val subject = field("subject", 200)
                val body = field("body", 16384)
                require(recipient.matches(Regex("[^\\s@,;?&#]+@[^\\s@,;?&#]+")))
                require(subject.none { it == '\r' || it == '\n' })
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", recipient, null))
                    .putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
                    .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body)
            }
            "app_view_url" -> {
                require(args.length() == 1)
                val url = field("url", 8192)
                val parsed = java.net.URI(url)
                require(parsed.scheme.equals("https", true) && !parsed.host.isNullOrBlank() && parsed.rawUserInfo == null)
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            }
            else -> error("Unsupported app action")
        }
        activity.startActivity(Intent.createChooser(intent, "Choose an app"))
        return JSONObject().put("status", "chooser_requested").put("accepted", true).put("completed", false)
    }
    private fun openApp(args: JSONObject): JSONObject {
        val activity = foreground()
        require(args.length() == 1 && args.opt("package") is String)
        val pkg = args.getString("package")
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: error("No visible launcher activity for package")
        activity.startActivity(launch)
        return JSONObject().put("accepted", true).put("package", pkg).put("status", "launch_requested")
    }
    private fun openSettings(args: JSONObject): JSONObject {
        val activity = foreground()
        require(args.length() == 1 && args.opt("panel") is String)
        val panel = args.getString("panel")
        val intent = when(panel) {
            "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "network" -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "sound" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "battery" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            "serviteur" -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
            else -> error("Unsupported settings panel")
        }
        activity.startActivity(intent)
        return JSONObject().put("accepted", true).put("panel", panel)
    }
    private fun vibrate(args: JSONObject): JSONObject {
        foreground()
        require(args.length() == 1 && args.opt("durationMs") is Number)
        val duration = args.getLong("durationMs")
        require(duration in 1..1000)
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
            else context.getSystemService(Vibrator::class.java)
        check(vibrator.hasVibrator()) { "No vibration hardware" }
        vibrator.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
        return JSONObject().put("accepted", true).put("durationMs", duration)
    }
    private fun notificationStatus(): JSONObject {
        val manager = context.getSystemService(NotificationManager::class.java)
        return JSONObject().put("enabled", manager.areNotificationsEnabled())
            .put("serviteurActiveCount", manager.activeNotifications.size).put("otherAppsAccessible", false)
    }
    private fun postNotification(args: JSONObject): JSONObject {
        require(args.length() == 2 && args.opt("title") is String && args.opt("message") is String)
        val title = args.getString("title"); val message = args.getString("message")
        require(title.isNotBlank() && title.length <= 100 && message.isNotBlank() && message.length <= 500)
        val manager = context.getSystemService(NotificationManager::class.java)
        check(manager.areNotificationsEnabled()) { "Notifications disabled" }
        manager.createNotificationChannel(NotificationChannel(MESSAGE_CHANNEL, "Serviteur messages", NotificationManager.IMPORTANCE_DEFAULT))
        check(manager.getNotificationChannel(MESSAGE_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
        manager.notify(MESSAGE_ID, Notification.Builder(context, MESSAGE_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message)).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true).build())
        return JSONObject().put("accepted", true)
    }
    private fun requireDocument(): Uri = selectedDocument ?: error("Select a document in Android Serviteur first")
    private fun documentMetadata(uri: Uri): JSONObject {
        val result = JSONObject().put("mimeType", context.contentResolver.getType(uri) ?: JSONObject.NULL)
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                result.put("name", cursor.getString(0) ?: JSONObject.NULL)
                result.put("sizeBytes", if (cursor.isNull(1)) JSONObject.NULL else cursor.getLong(1))
            }
        }
        return result
    }
    private fun readChunk(args: JSONObject): JSONObject {
        require(args.length() == 2 && args.opt("offset") is Number && args.opt("length") is Number)
        val offset = args.getLong("offset")
        val length = args.getInt("length")
        require(offset in 0..(1024L * 1024 * 1024) && length in 1..65536)
        val uri = requireDocument()
        val descriptor = context.contentResolver.openFileDescriptor(uri, "r") ?: error("Cannot open selected document")
        val result = android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { stream ->
            val channel = stream.channel
            // Seekable providers permit random access; non-seekable streams return an error.
            channel.position(offset)
            val buffer = ByteArray(length)
            var count = 0
            while (count < length) {
                check(SessionService.active && selectedDocument == uri) { "Document sharing ended" }
                val n = stream.read(buffer, count, length - count)
                if (n <= 0) break
                count += n
            }
            val bytes = buffer.copyOf(count)
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            JSONObject().put("offset", offset).put("bytesRead", count)
                .put("nextOffset", offset + count).put("eof", count < length)
                .put("base64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                .put("sha256", digest)
        }
        check(SessionService.active && selectedDocument == uri) { "Document sharing ended" }
        return result
    }
    private fun readDocument(): JSONObject {
        val uri = requireDocument()
        val generation = documentGeneration.get()
        check(documentAuthorized(uri, generation)) { "Document sharing ended" }
        val result = documentMetadata(uri)
        val mime = result.optString("mimeType")
        check(mime.startsWith("text/") || mime == "application/json") { "Text document required" }
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (true) {
                check(documentAuthorized(uri, generation)) { "Document sharing ended" }
                val n = stream.read(buf)
                if (n < 0) break
                check(documentAuthorized(uri, generation)) { "Document sharing ended" }
                check(out.size() + n <= MAX_TEXT_BYTES) { "Document exceeds text transfer size" }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: error("Cannot open selected document")
        val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
        check(documentAuthorized(uri, generation)) { "Document sharing ended" }
        return result.put("text", text).put("bytesRead", bytes.size)
    }
}
