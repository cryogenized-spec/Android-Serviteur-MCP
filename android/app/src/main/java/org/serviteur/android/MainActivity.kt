package org.serviteur.android

import android.app.Activity
import android.app.ActivityManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.os.StatFs
import org.json.JSONArray
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.*
import okhttp3.*
import org.json.JSONObject

class MainActivity : Activity() {
    private val client = OkHttpClient()
    private val physicalSensors by lazy { PhysicalSensors(this) }
    @Volatile private var socket: WebSocket? = null
    private lateinit var status: TextView
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        val endpoint = EditText(this).apply { hint = "wss://gateway.example/device"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        val token = EditText(this).apply { hint = "Device token"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; isSaveEnabled = false }
        status = TextView(this).apply { text = "Disconnected" }
        panel.addView(TextView(this).apply { text = "Android Serviteur · Phase 1\nRead-only device session" })
        panel.addView(endpoint)
        panel.addView(token)
        panel.addView(Button(this).apply { text = "Connect"; setOnClickListener { connect(endpoint.text.toString().trim(), token.text.toString()) } })
        panel.addView(Button(this).apply { text = "Disconnect"; setOnClickListener { disconnect() } })
        panel.addView(status)
        setContentView(panel)
    }
    private fun display(message: String) = runOnUiThread { status.text = message }
    private fun disconnect() {
        val old = socket
        socket = null
        old?.close(1000, "User session ended")
        display("Disconnected")
    }
    private fun connect(url: String, token: String) {
        disconnect()
        if (!url.startsWith("wss://") || token.isBlank()) { display("Enter a secure WebSocket URL and token"); return }
        try {
            val request = Request.Builder().url(url).header("Authorization", "Bearer " + token).build()
            display("Connecting…")
            socket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    if (socket !== ws) { ws.close(1000, "Session ended"); return }
                    display("Connected · read-only session")
                }
                override fun onMessage(ws: WebSocket, text: String) {
                    if (socket !== ws) return
                    try {
                        val req = JSONObject(text)
                        val id = req.getString("id")
                        val data = when (req.getString("tool")) {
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
                            else -> throw IllegalArgumentException("Unsupported tool")
                        }
                        if (socket === ws) ws.send(JSONObject().put("id", id).put("result", data).toString())
                    } catch (_: Exception) {
                        val id = runCatching { JSONObject(text).getString("id") }.getOrNull()
                        if (id != null) ws.send(JSONObject().put("id", id).put("error", "Tool execution failed or unsupported").toString())
                    }
                }
                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    if (socket === ws) { socket = null; display("Connection failed" + (response?.let { " (HTTP " + it.code + ")" } ?: "")) }
                }
                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    if (socket === ws) { socket = null; display("Disconnected") }
                }
            })
        } catch (_: Exception) { display("Invalid connection settings") }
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
        val names = JSONArray(listOf("device_status", "battery_status", "network_status", "storage_status", "display_status", "memory_status", "device_capabilities", "sensors_list", "sensors_snapshot", "orientation_get"))
        return JSONObject().put("sdk", Build.VERSION.SDK_INT).put("features", features).put("tools", names)
            .put("sessionMode", "foreground_activity").put("crossAppControl", false).put("embeddedBrowser", false)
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
    override fun onStop() { disconnect(); super.onStop() }
    override fun onDestroy() { client.dispatcher.executorService.shutdown(); client.connectionPool.evictAll(); super.onDestroy() }
}
