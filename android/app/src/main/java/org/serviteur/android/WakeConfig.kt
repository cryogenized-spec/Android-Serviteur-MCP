package org.serviteur.android

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONObject
import org.json.JSONArray
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** FCM is disabled until an owner imports their Firebase Android app config and opts in. */
object WakeConfig {
    private const val PREFS = "serviteur_wake"
    private const val MAX_CONFIG_BYTES = 32_000
    private val configImportGeneration = AtomicLong()
    @Volatile var statusMessage = "not_configured"
        private set
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)

    @Synchronized fun init(context: Context) {
        val json = prefs(context).getString("firebase_options",null) ?: return
        try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                val o = JSONObject(json)
                val options = FirebaseOptions.Builder().setApplicationId(o.getString("applicationId"))
                    .setApiKey(o.getString("apiKey")).setProjectId(o.getString("projectId"))
                    .setGcmSenderId(o.getString("senderId")).build()
                FirebaseApp.initializeApp(context,options)
            }
            statusMessage = "configured"
        } catch (_: Exception) { statusMessage = "invalid_firebase_configuration" }
    }

    fun beginConfigImport(): Long = configImportGeneration.incrementAndGet()

    internal fun readClientConfig(input: InputStream): String {
        val bytes = ByteArray(MAX_CONFIG_BYTES + 1)
        var length = 0
        while (length < bytes.size) {
            val count = input.read(bytes, length, bytes.size - length)
            if (count < 0) break
            check(count > 0) { "Cannot read configuration" }
            length += count
        }
        require(length <= MAX_CONFIG_BYTES) { "Configuration exceeds size limit" }
        return String(bytes, 0, length, Charsets.UTF_8)
    }

    /** Import only a Firebase Android *client* config. Never a service-account private key. */
    // Serialized with reset/enable/disable after the SAF bytes have been
    // read on a worker. Competing imports cannot each see an empty config and
    // initialize different Firebase projects under the same app process.
    @Synchronized fun configure(context: Context, raw: String, generation: Long): JSONObject {
        check(generation == configImportGeneration.get()) { "Firebase configuration import superseded" }
        require(raw.length in 10..MAX_CONFIG_BYTES && !raw.contains("private_key"))
        val root = JSONObject(raw)
        val project = root.getJSONObject("project_info")
        val projectId = project.getString("project_id")
        val sender = project.getString("project_number")
        val clients = root.getJSONArray("client")
        var selected: JSONObject? = null
        for (i in 0 until clients.length()) {
            val item = clients.getJSONObject(i)
            val pkg = item.getJSONObject("client_info").getJSONObject("android_client_info").getString("package_name")
            if (pkg == context.packageName) { selected = item; break }
        }
        val client = selected ?: error("Firebase config does not match this Android package")
        val appId = client.getJSONObject("client_info").getString("mobilesdk_app_id")
        val key = client.getJSONArray("api_key").getJSONObject(0).getString("current_key")
        require(projectId.length <= 255 && sender.matches(Regex("[0-9]{5,30}"))
            && appId.startsWith("1:") && key.length in 20..255)
        val options = JSONObject().put("applicationId",appId).put("apiKey",key)
            .put("projectId",projectId).put("senderId",sender)
        val old = prefs(context).getString("firebase_options",null)
        require(old == null || old == options.toString()) {
            "Disable FCM wake and use Reset Firebase configuration before importing another project or API key"
        }
        check(prefs(context).edit().putString("firebase_options",options.toString()).commit())
        init(context)
        return status(context)
    }

    /** Explicit reset without removing encrypted device pairing or local activity history. */
    @Synchronized fun resetConfiguration(context: Context): JSONObject {
        check(!prefs(context).getBoolean("enabled", false)) { "Disable FCM wake first" }
        configImportGeneration.incrementAndGet()
        FirebaseApp.getApps(context).forEach { it.delete() }
        check(prefs(context).edit().remove("firebase_options").remove("fcm_token")
            .remove("seen_nonces").commit()) { "Could not clear Firebase configuration" }
        statusMessage = "not_configured"
        return status(context)
    }

    @Synchronized fun enable(context: Context): JSONObject {
        check(prefs(context).contains("firebase_options"))
        init(context)
        check(FirebaseApp.getApps(context).isNotEmpty()) { "Firebase could not initialize" }
        check(PairingStore(context).load()?.valid() == true) { "Save encrypted device pairing before enabling remote wake" }
        if (Build.VERSION.SDK_INT >= 33)
            check(context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        check(prefs(context).edit().putBoolean("enabled",true).commit())
        FirebaseMessaging.getInstance().isAutoInitEnabled = true
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                synchronized(this) {
                    if (prefs(context).getBoolean("enabled", false)) {
                        prefs(context).edit().putString("fcm_token", token).apply()
                        statusMessage = "token_ready"
                    }
                }
            }.addOnFailureListener {
                synchronized(this) {
                    if (prefs(context).getBoolean("enabled", false))
                        statusMessage = "registration_failed"
                }
            }
        return status(context)
    }
    @Synchronized fun disable(context: Context): JSONObject {
        check(prefs(context).edit().putBoolean("enabled",false).remove("seen_nonces").remove("last_nonce").remove("fcm_token").commit())
        runCatching {
            FirebaseMessaging.getInstance().isAutoInitEnabled = false
            FirebaseMessaging.getInstance().deleteToken()
        }
        statusMessage = "disabled"
        return status(context)
    }
    @Synchronized fun status(context: Context): JSONObject = JSONObject()
        .put("configured",prefs(context).contains("firebase_options"))
        .put("enabled",prefs(context).getBoolean("enabled",false))
        .put("tokenReady",prefs(context).contains("fcm_token"))
        .put("projectId",runCatching { JSONObject(prefs(context).getString("firebase_options","{}")).optString("projectId") }.getOrDefault(""))
        .put("status",statusMessage)
        .put("deliveryGuaranteed",false)
        .put("requiresLiveFirebaseProjectAndSender",true)

    fun registrationToken(context: Context): String {
        check(prefs(context).getBoolean("enabled",false))
        return prefs(context).getString("fcm_token",null) ?: error("FCM registration pending")
    }

    @Synchronized fun onToken(context: Context, token: String) {
        if (prefs(context).getBoolean("enabled",false)) {
            prefs(context).edit().putString("fcm_token",token).apply()
            statusMessage = "token_ready"
        }
    }

    fun handleMessage(context: Context, message: RemoteMessage) {
        if (!prefs(context).getBoolean("enabled",false)) return
        if (message.data["command"] != "wake_v1") return
        val timestamp = message.data["timestamp"]?.toLongOrNull() ?: return
        val nonce = message.data["nonce"] ?: return
        val signature = message.data["signature"] ?: return
        if (!nonce.matches(Regex("[a-f0-9]{24,64}")) || !signature.matches(Regex("[a-f0-9]{64}"))) return
        if (kotlin.math.abs(System.currentTimeMillis()-timestamp) > 120000L) return
        val saved = PairingStore(context).load() ?: return
        if (!saved.valid()) return
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(saved.token.toByteArray(StandardCharsets.UTF_8),"HmacSHA256"))
        val value = ("wake_v1:" + timestamp + ":" + nonce).toByteArray(StandardCharsets.UTF_8)
        val calculated = mac.doFinal(value)
        val provided = ByteArray(32) { i -> signature.substring(2*i,2*i+2).toInt(16).toByte() }
        if (!MessageDigest.isEqual(calculated,provided)) return
        val local = prefs(context)
        synchronized(this) {
            val now = System.currentTimeMillis()
            val seen = runCatching { JSONArray(local.getString("seen_nonces","[]")) }.getOrDefault(JSONArray())
            val retained = JSONArray()
            for (i in 0 until seen.length()) {
                val entry = seen.optJSONObject(i) ?: continue
                val prior = entry.optString("nonce")
                val whenMs = entry.optLong("timeMs")
                if (prior == nonce && kotlin.math.abs(now - whenMs) < 240000L) return
                if (now - whenMs in 0..240000L) retained.put(entry)
            }
            // A full cache must fail closed; never discard live replay evidence.
            if (retained.length() >= 256) return
            retained.put(JSONObject().put("nonce",nonce).put("timeMs",now))
            check(local.edit().putString("seen_nonces",retained.toString()).commit())
        }
        if (SessionService.active) return
        // Android may deny background FGS starts, especially if FCM priority is downgraded.
        if (message.priority == RemoteMessage.PRIORITY_HIGH) {
            try {
                context.startForegroundService(Intent(context,SessionService::class.java)
                    .setAction(SessionService.ACTION_CONNECT)
                    .putExtra("endpoint",saved.endpoint).putExtra("token",saved.token))
                statusMessage = "wake_requested"
                return
            } catch (_: Exception) { statusMessage = "background_start_denied" }
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("serviteur_wake","Serviteur connection requests",NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context,503,Intent(context,MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        manager.notify(503,Notification.Builder(context,"serviteur_wake")
            .setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("Serviteur connection requested")
            .setContentText("Tap to open Android Serviteur and connect")
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

class ServiteurApplication: Application() {
    override fun onCreate() {
        super.onCreate()
        WakeConfig.init(this)
        // Avoid orphaned Play Services activity updates after an Android process restart.
        ActivityHistory.stop(this)
    }
}

class ServiteurFirebaseService: FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        WakeConfig.onToken(this,token)
    }
    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        try { WakeConfig.handleMessage(this,message) } catch (_: Exception) { }
    }
}
