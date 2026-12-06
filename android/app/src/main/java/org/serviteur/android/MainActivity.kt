package org.serviteur.android

import android.app.Activity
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
                            else -> throw IllegalArgumentException("Unsupported tool")
                        }
                        ws.send(JSONObject().put("id", id).put("result", data).toString())
                    } catch (_: Exception) { /* Invalid or unsupported requests are not executed. */ }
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
