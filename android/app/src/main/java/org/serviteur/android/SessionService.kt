package org.serviteur.android

import android.Manifest
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.StatFs
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.FutureTask

/** Explicitly started, visible device session; bounded reconnect backoff only within the running service. No boot or silent restart. */
class SessionService : Service() {
    companion object {
        const val ACTION_CONNECT = "org.serviteur.android.CONNECT"
        const val ACTION_STOP = "org.serviteur.android.STOP"
        const val CHANNEL = "serviteur_session"
        private const val NOTIFICATION_ID = 101
        @Volatile var sessionStatus = "Disconnected"
            private set
        @Volatile var active = false
            private set

        /** Eligibility alone does not mean an Android 14+ dismissible FGS notification exists. */
        fun notificationEligible(context: Context): Boolean {
            val manager = context.getSystemService(NotificationManager::class.java)
            return (Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
                manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        /** Fail closed if the owner's actual notification (and Disconnect action) disappeared. */
        fun notificationVisibilityAllowed(context: Context): Boolean {
            if (!active || !notificationEligible(context)) return false
            val manager = context.getSystemService(NotificationManager::class.java)
            return runCatching {
                manager.activeNotifications.any {
                    it.id == NOTIFICATION_ID && it.notification.channelId == CHANNEL
                }
            }.getOrDefault(false)
        }
    }
    private val main = Handler(Looper.getMainLooper())
    private var notificationPoll: Runnable? = null
    private var notificationPublicationDeadlineMs = 0L
    private val notificationWatch = object : Runnable {
        override fun run() {
            if (!active) return
            if (!sessionNotificationAvailable()) {
                finishSession("Session notification dismissed or disabled; disconnected")
            } else {
                main.postDelayed(this, 1500L)
            }
        }
    }
    private val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
        .pingInterval(60, TimeUnit.SECONDS).build()
    private val physicalSensors by lazy { PhysicalSensors(this) }
    private val nativeTools by lazy { NativeTools(this) }
    private val vaultTools by lazy { VaultTools(this) }
    private val incomingFiles by lazy { IncomingFiles(this) }
    @Volatile private var socket: WebSocket? = null
    private var currentPairing: Pairing? = null
    private var failures = 0
    private var retry: Runnable? = null
    private var lastNetwork: Network? = null
    private var connectionCallback: ConnectivityManager.NetworkCallback? = null
    private fun watchNetwork() {
        val manager = getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post {
                    val old = lastNetwork
                    lastNetwork = network
                    if (!active) return@post
                    if (old != null && old != network) {
                        socket?.let { recover(it) }
                    }
                    val pairing = currentPairing
                    if (socket == null && pairing != null) {
                        retry?.let(main::removeCallbacks)
                        retry = null
                        connectWhenNotificationPosted(pairing)
                    }
                }
            }
            override fun onLost(network: Network) {
                main.post { if (lastNetwork == network) lastNetwork = null }
            }
        }
        runCatching {
            manager.registerDefaultNetworkCallback(callback)
            connectionCallback = callback
        }
    }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    /** FCM may start this service directly; MainActivity checks are not sufficient. */
    private fun sessionNotificationAvailable(): Boolean = notificationVisibilityAllowed(this)


    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        IncomingFiles.cleanStale(this)
        watchNetwork()
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Android Serviteur session", NotificationManager.IMPORTANCE_LOW)
            .apply { description = "Shows when the remote device session is active" })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishSession("Disconnected")
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_CONNECT) {
            if (!active) stopSelf()
            return START_NOT_STICKY
        }
        if (active) return START_NOT_STICKY
        if (!notificationEligible(this)) {
            sessionStatus = "Notifications disabled; session not started"
            stopSelf()
            return START_NOT_STICKY
        }
        val pairing = Pairing(intent.getStringExtra("endpoint").orEmpty(), intent.getStringExtra("token").orEmpty())
        active = true
        sessionStatus = "Connecting…"
        try {
            require(pairing.valid())
            currentPairing = pairing
            startForeground(NOTIFICATION_ID, notification(sessionStatus))
            // Android's system-server posts the FGS notification asynchronously.
            // Wait off the network/worker threads until it is observable, without
            // permitting a single remote command before actual publication.
            notificationPublicationDeadlineMs = android.os.SystemClock.elapsedRealtime() + 5000L
            connectWhenNotificationPosted(pairing)
        } catch (_: Exception) {
            finishSession("Unable to start session; check connection settings")
        }
        return START_NOT_STICKY
    }

    /**
     * Bound initial publication wait. Checking activeNotifications immediately
     * after startForeground() is a race with Android's AMS handler.
     * This polls on the main Looper without blocking owner controls. Never
     * start the socket before the notification and Disconnect action exist.
     */
    private fun connectWhenNotificationPosted(pairing: Pairing) {
        if (!active || currentPairing !== pairing || socket != null) return
        if (!notificationEligible(this)) {
            finishSession("Notifications disabled; session not started")
            return
        }
        if (sessionNotificationAvailable()) {
            notificationPoll?.let(main::removeCallbacks)
            notificationPoll = null
            main.removeCallbacks(notificationWatch)
            main.postDelayed(notificationWatch, 1500L)
            try { connectSocket(pairing) }
            catch (_: Exception) { finishSession("Unable to establish visible connection") }
            return
        }
        if (android.os.SystemClock.elapsedRealtime() >= notificationPublicationDeadlineMs) {
            finishSession("Session notification was not posted; disconnected")
            return
        }
        notificationPoll?.let(main::removeCallbacks)
        val task = Runnable { notificationPoll = null; connectWhenNotificationPosted(pairing) }
        notificationPoll = task
        main.postDelayed(task, 125L)
    }

    private fun connectSocket(pairing: Pairing) {
        check(active && currentPairing === pairing && socket == null)
        check(sessionNotificationAvailable()) { "Visible session notification is required" }
        val request = Request.Builder().url(pairing.endpoint).header("Authorization", "Bearer " + pairing.token).build()
            socket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    main.post {
                        if (socket !== ws) { ws.cancel(); return@post }
                        if (!sessionNotificationAvailable()) {
                            finishSession("Session notification dismissed; disconnected")
                            return@post
                        }
                        failures = 0
                        sessionStatus = "Connected · device and browser session"
                        notifications.notify(NOTIFICATION_ID, notification(sessionStatus))
                    }
                }
                override fun onMessage(ws: WebSocket, text: String) {
                    if (socket !== ws || !active) return
                    // FCM sessions must never execute a command while their notification is hidden.
                    if (!sessionNotificationAvailable()) {
                        main.post { if (socket === ws && active) finishSession("Notifications disabled; session disconnected") }
                        return
                    }
                    val request = runCatching { JSONObject(text) }.getOrNull() ?: return
                    val id = request.optString("id")
                    if (id.isBlank()) return
                    val reply = JSONObject().put("id", id)
                    val tool = request.optString("tool")
                    val selectedDocumentResult = tool in setOf("files_selected_read_text", "files_selected_read_chunk", "files_selected_metadata")
                    val documentGrant = if (selectedDocumentResult) NativeTools.documentGrant() else null
                    val selectedVaultResult = tool in VaultTools.names && tool != "vault_status"
                    val vaultGrant = if (selectedVaultResult) VaultTools.vaultGrant() else null
                    try {
                        check(sessionNotificationAvailable()) { "Visible session notification is required" }
                        val args = request.optJSONObject("arguments") ?: JSONObject()
                        require(tool in listOf("sensor_read", "sensor_sample", "browser_click", "browser_fill", "browser_tab_select", "browser_tab_close") || tool == "browser_navigate" || tool == "browser_scroll" || tool in NativeTools.names || tool in VaultTools.names || tool in IncomingFiles.names || args.length() == 0)
                        val data = when (tool) {
                            "device_status" -> JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL).put("androidVersion", Build.VERSION.RELEASE).put("sdk", Build.VERSION.SDK_INT)
                            "battery_status" -> battery()
                            "network_status" -> network()
                            "storage_status" -> storage()
                            "display_status" -> displayInfo()
                            "memory_status" -> memory()
                            "device_capabilities" -> capabilities()
                            "sensors_list" -> physicalSensors.inventory()
                            "sensors_snapshot" -> physicalSensors.snapshot()
                            "orientation_get" -> physicalSensors.orientation()
                            "sensor_read" -> { require(args.length() == 1 && args.opt("sensor") is String); physicalSensors.readSensor(args.getString("sensor")) }
                            "sensor_sample" -> { require(args.length() == 3 && args.opt("sensor") is String && args.opt("durationMs") is Number && args.opt("rateHz") is Number); physicalSensors.sampleSensor(args.getString("sensor"), args.getInt("durationMs"), args.getInt("rateHz")) }
                            "level_measure" -> physicalSensors.level()
                            "compass_get" -> physicalSensors.compass()
                            "browser_screenshot" -> BrowserActivity.captureVisible()
                            "browser_inspect", "browser_click", "browser_fill" -> BrowserActivity.pageCommand(tool, args)
                            "browser_status", "browser_scroll", "browser_navigate", "browser_back", "browser_forward", "browser_reload", "browser_stop", "browser_tabs_list", "browser_tab_new", "browser_tab_select", "browser_tab_close" -> {
                                val task = FutureTask<JSONObject> {
                                    check(active && socket === ws && sessionNotificationAvailable())
                                    BrowserActivity.execute(tool, args)
                                }
                                check(main.post(task))
                                try { task.get(3, TimeUnit.SECONDS) } finally { task.cancel(false) }
                            }
                            in VaultTools.names -> vaultTools.execute(tool, args)
                            in IncomingFiles.names -> incomingFiles.execute(tool, args)
                            in NativeTools.names -> {
                                if (tool in listOf("app_open", "apps_list", "app_share_text", "app_compose_email", "app_view_url", "app_share_selected_document", "app_view_selected_document", "app_dial", "app_sms_draft", "app_open_map", "settings_open", "haptic_feedback", "location_get", "location_refresh", "location_refresh_status", "activity_start", "activity_stop",
                                    "screen_control_inspect", "screen_control_click", "screen_control_fill", "screen_control_scroll", "history_record_location", "wake_registration_token")) {
                                    val task = FutureTask<JSONObject> {
                                        check(active && socket === ws && sessionNotificationAvailable())
                                        nativeTools.execute(tool, args)
                                    }
                                    check(main.post(task))
                                    try { task.get(3, TimeUnit.SECONDS) } finally { task.cancel(false) }
                                } else nativeTools.execute(tool, args)
                            }
                            else -> throw IllegalArgumentException("Unsupported tool")
                        }
                        reply.put("result", data)
                    } catch (failure: Exception) {
                        val cause = if (failure is java.util.concurrent.ExecutionException) failure.cause else failure
                        // Only fixed, non-secret diagnostic reasons may leave the device.
                        val reason = if (tool == "wake_registration_token") when (cause?.message) {
                            "Open Android Serviteur first" -> "wake_registration_activity_not_visible"
                            "Device must be unlocked and Serviteur visible" -> "wake_registration_activity_not_focused_or_locked"
                            "FCM registration pending" -> "wake_registration_token_pending"
                            else -> "wake_registration_failed"
                        } else "Tool unavailable, permission denied, invalid arguments or execution failed; check the tool requirements and the handset"
                        reply.put("error", reason)
                    }
                    if (socket === ws && active && sessionNotificationAvailable()) {
                        if (selectedDocumentResult) {
                            // Clear sharing and final socket enqueue use one monitor. No
                            // obsolete document bytes can be sent after revocation returns.
                            val sent = documentGrant?.let { grant ->
                                NativeTools.sendWhileDocumentAuthorized(grant) {
                                    if (socket === ws && active && sessionNotificationAvailable()) ws.send(reply.toString())
                                }
                            } ?: false
                            if (!sent && socket === ws && active && sessionNotificationAvailable())
                                ws.send(JSONObject().put("id", id).put("error", "Document sharing ended").toString())
                        } else if (selectedVaultResult) {
                            // The same short gate used by Clear vault is held through the
                            // final socket enqueue. A revoked grant never leaks contents
                            // or even filenames after the user's revoke action returns.
                            val sent = vaultGrant?.let { grant ->
                                VaultTools.sendWhileVaultAuthorized(grant) {
                                    if (socket === ws && active && sessionNotificationAvailable())
                                        ws.send(reply.toString())
                                }
                            } ?: false
                            if (!sent && socket === ws && active && sessionNotificationAvailable())
                                ws.send(JSONObject().put("id", id).put("error", "Vault sharing ended").toString())
                        } else ws.send(reply.toString())
                    } else if (active && !sessionNotificationAvailable())
                        main.post { if (socket === ws) finishSession("Notifications disabled; session disconnected") }
                }
                override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                    ws.close(1000, "Session ended")
                }
                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    main.post { if (socket === ws) { if (code == 1000 || code == 1008) finishSession("Disconnected by gateway") else recover(ws) } }
                }
                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    main.post {
                        if (socket === ws) {
                            val code = response?.code
                            if (code == 401 || code == 403 || code == 404 || code == 400 || code == 426) finishSession("Connection rejected (HTTP " + code + ")")
                            else recover(ws)
                        }
                    }
                }
            })
    }

    private fun recover(failed: WebSocket) {
        if (!active || socket !== failed) return
        if (!sessionNotificationAvailable()) {
            finishSession("Session notification dismissed; disconnected")
            return
        }
        socket = null
        failed.cancel()
        // Transport failure ends data sharing; reconnection does not replay commands or restore document grants.
        NativeTools.selectedDocument = null
        VaultTools.tree = null
        VaultTools.writable = false
        IncomingFiles.reset()
        ActivityHistory.stop(this)
        ScreenCaptureService.stop(this)
        ServiteurAccessibilityService.revokeSession()
        FreshLocation.clear()
        BrowserActivity.endPageSharing()
        val pairing = currentPairing ?: run { finishSession("Disconnected"); return }
        val delay = minOf(60_000L, 1000L shl failures.coerceIn(0, 6))
        failures = (failures + 1).coerceAtMost(6)
        sessionStatus = "Reconnecting in " + delay / 1000 + "s · sharing cleared"
        notifications.notify(NOTIFICATION_ID, notification(sessionStatus))
        retry?.let { main.removeCallbacks(it) }
        val task = Runnable {
            retry = null
            if (active && currentPairing === pairing && socket == null) {
                sessionStatus = "Connecting…"
                notifications.notify(NOTIFICATION_ID, notification(sessionStatus))
                try { connectSocket(pairing) } catch (_: Exception) { finishSession("Unable to reconnect") }
            }
        }
        retry = task
        main.postDelayed(task, delay)
    }

    private fun notification(message: String): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 2, Intent(this, SessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Android Serviteur")
            .setContentText(message)
            .setContentIntent(open)
            .setOngoing(true)
            .setDeleteIntent(stop)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Disconnect", stop).build())
            .apply {
                if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .build()
    }

    private fun finishSession(message: String) {
        active = false
        main.removeCallbacks(notificationWatch)
        notificationPoll?.let(main::removeCallbacks)
        notificationPoll = null
        retry?.let { main.removeCallbacks(it) }
        retry = null
        currentPairing = null
        failures = 0
        NativeTools.selectedDocument = null
        VaultTools.tree = null
        VaultTools.writable = false
        IncomingFiles.reset()
        ActivityHistory.stop(this)
        ScreenCaptureService.stop(this)
        ServiteurAccessibilityService.revokeSession()
        FreshLocation.clear()
        BrowserActivity.endPageSharing()
        val old = socket
        socket = null
        old?.cancel()
        sessionStatus = message
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        active = false
        main.removeCallbacks(notificationWatch)
        notificationPoll?.let(main::removeCallbacks)
        notificationPoll = null
        retry?.let { main.removeCallbacks(it) }
        retry = null
        currentPairing = null
        failures = 0
        NativeTools.selectedDocument = null
        VaultTools.tree = null
        VaultTools.writable = false
        IncomingFiles.reset()
        ActivityHistory.stop(this)
        ScreenCaptureService.stop(this)
        ServiteurAccessibilityService.revokeSession()
        FreshLocation.clear()
        BrowserActivity.endPageSharing()
        val old = socket
        socket = null
        old?.cancel()
        if (sessionStatus.startsWith("Connected") || sessionStatus.startsWith("Connecting") || sessionStatus.startsWith("Reconnecting")) sessionStatus = "Disconnected"
        stopForeground(STOP_FOREGROUND_REMOVE)
        connectionCallback?.let { callback ->
            runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback) }
        }
        connectionCallback = null
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
        super.onDestroy()
    }

    private fun network(): JSONObject {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        val transports = JSONArray()
        if (caps != null) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports.put("wifi")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports.put("cellular")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports.put("ethernet")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports.put("vpn")
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports.put("bluetooth")
        }
        return JSONObject().put("connected", caps != null).put("transports", transports)
            .put("validated", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ?: false)
            .put("metered", cm.isActiveNetworkMetered)
    }
    private fun storage(): JSONObject {
        val fs = StatFs(Environment.getDataDirectory().absolutePath)
        return JSONObject().put("totalBytes", fs.totalBytes).put("availableBytes", fs.availableBytes)
    }
    private fun displayInfo(): JSONObject {
        val metrics = resources.displayMetrics
        return JSONObject().put("widthPx", metrics.widthPixels).put("heightPx", metrics.heightPixels)
            .put("densityDpi", metrics.densityDpi).put("orientation", resources.configuration.orientation)
    }
    private fun memory(): JSONObject {
        val info = ActivityManager.MemoryInfo()
        getSystemService(ActivityManager::class.java).getMemoryInfo(info)
        return JSONObject().put("totalBytes", info.totalMem).put("availableBytes", info.availMem).put("lowMemory", info.lowMemory)
    }
    private fun capabilities(): JSONObject {
        val features = JSONArray()
        packageManager.systemAvailableFeatures.mapNotNull { it.name }.sorted().forEach { features.put(it) }
        val names = JSONArray(listOf("device_status", "battery_status", "network_status", "storage_status", "display_status", "memory_status", "device_capabilities", "sensors_list", "sensors_snapshot", "orientation_get", "browser_status", "browser_navigate", "browser_back", "browser_forward", "browser_reload", "browser_stop", "browser_screenshot", "browser_scroll", "sensor_read", "sensor_sample", "level_measure", "compass_get", "browser_inspect", "browser_click", "browser_fill", "browser_tabs_list", "browser_tab_new", "browser_tab_select", "browser_tab_close") + NativeTools.names + VaultTools.names + IncomingFiles.names)
        return JSONObject().put("sdk", Build.VERSION.SDK_INT).put("features", features).put("tools", names)
            .put("supportedAbis", JSONArray(Build.SUPPORTED_ABIS.toList()))
            .put("supported64BitAbis", JSONArray(Build.SUPPORTED_64_BIT_ABIS.toList()))
            .put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL)
            .put("sessionMode", "foreground_service").put("crossAppControl", false).put("embeddedBrowser", true).put("nativeAppLaunch", true).put("selectedDocumentAccess", true)
    }
    private fun battery(): JSONObject {
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val charging = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return JSONObject()
            .put("percent", if (level >= 0 && scale > 0) level * 100 / scale else JSONObject.NULL)
            .put("charging", charging == BatteryManager.BATTERY_STATUS_CHARGING || charging == BatteryManager.BATTERY_STATUS_FULL)
            .put("temperatureC", b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.div(10.0) ?: JSONObject.NULL)
    }

}
