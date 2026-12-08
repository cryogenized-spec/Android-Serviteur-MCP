package org.serviteur.android

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.*

class MainActivity : Activity() {
    companion object {
        @Volatile var visibleActivity: MainActivity? = null
            private set
        private const val LOCATION_PERMISSION = 102
        private const val SELECT_DOCUMENT = 103
        private const val SELECT_VAULT = 104
        private const val SAVE_INCOMING = 105
        private const val ACTIVITY_PERMISSION = 106
        private const val SCREEN_SHARE_REQUEST = 107
        private const val IMPORT_FIREBASE_CONFIG = 108
    }
    private var pendingExportId: String? = null
    private var pendingFirebaseImport: Long? = null
    private lateinit var endpoint: EditText
    private lateinit var token: EditText
    private lateinit var remember: CheckBox
    private lateinit var status: TextView
    private lateinit var notice: TextView
    private lateinit var connectButton: Button
    private lateinit var disconnectButton: Button
    private val store by lazy { PairingStore(this) }
    private val ui = Handler(Looper.getMainLooper())
    private val notificationPermission = 101
    private val refresh = object : Runnable {
        override fun run() {
            val locationState = FreshLocation.status().optString("state", "idle")
            status.text = SessionService.sessionStatus + if (locationState == "idle") "" else "\nLocation: " + locationState.replace('_', ' ')
            status.append("\nActivity history: " + ActivityHistory.status(applicationContext).optString("state"))
            status.append("\nScreen sharing: " + ScreenCaptureService.status().optString("state"))
            status.append("\nFCM wake: " + WakeConfig.statusMessage)
            status.append("\nScreen interaction: " + if (ServiteurAccessibilityService.status(applicationContext).optBoolean("localControlEnabled")) "local opt-in enabled" else "disabled")
            val active = SessionService.active
            connectButton.isEnabled = !active
            disconnectButton.isEnabled = active
            endpoint.isEnabled = !active
            token.isEnabled = !active
            remember.isEnabled = !active
            ui.postDelayed(this, 500)
        }
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        pendingExportId = state?.getString("pendingExportId")
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 48, 32, 32)
        }
        endpoint = EditText(this).apply {
            hint = "wss://gateway.example/device"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            isSaveEnabled = false
        }
        token = EditText(this).apply {
            hint = "Device token"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            isSaveEnabled = false
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }
        remember = CheckBox(this).apply { text = "Remember pairing securely on this device" }
        status = TextView(this)
        notice = TextView(this)
        connectButton = Button(this).apply { text = "Connect"; setOnClickListener { requestConnect() } }
        disconnectButton = Button(this).apply { text = "Disconnect"; setOnClickListener { disconnect() } }
        panel.addView(TextView(this).apply { text = "Android Serviteur\nDevice, browser, vault and file transfer" })
        panel.addView(endpoint)
        panel.addView(token)
        panel.addView(remember)
        panel.addView(connectButton)
        panel.addView(disconnectButton)
        panel.addView(Button(this).apply {
            text = "Forget saved pairing"
            setOnClickListener {
                disconnect()
                try {
                    WakeConfig.disable(applicationContext)
                    store.clear()
                    endpoint.text.clear()
                    token.text.clear()
                    remember.isChecked = false
                    notice.text = "Saved pairing removed"
                } catch (_: Exception) { notice.text = "Could not completely remove saved pairing" }
            }
        })
        panel.addView(Button(this).apply {
            text = "Grant physical activity permission"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= 29) requestPermissions(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), ACTIVITY_PERMISSION)
                else notice.text = "Physical activity permission not required on this Android version"
            }
        })
        panel.addView(Button(this).apply {
            text = "Start local activity history"
            setOnClickListener {
                notice.text = runCatching { ActivityHistory.start(this@MainActivity).optString("state") }
                    .getOrElse { "Connect first and grant physical activity permission" }
            }
        })
        panel.addView(Button(this).apply {
            text = "Stop local activity history"
            setOnClickListener { notice.text = ActivityHistory.stop(applicationContext).optString("state") }
        })
        panel.addView(Button(this).apply {
            text = "Start Android screen sharing"
            setOnClickListener {
                if (!SessionService.active) { notice.text = "Connect first"; return@setOnClickListener }
                try {
                    val projection = getSystemService(android.media.projection.MediaProjectionManager::class.java)
                    startActivityForResult(projection.createScreenCaptureIntent(),SCREEN_SHARE_REQUEST)
                } catch (_: Exception) { notice.text = "Android screen-sharing consent unavailable" }
            }
        })
        panel.addView(Button(this).apply {
            text = "Stop Android screen sharing"
            setOnClickListener { ScreenCaptureService.stop(applicationContext); notice.text = "Stopping screen sharing" }
        })
        panel.addView(Button(this).apply {
            text = "Import Firebase Android app configuration"
            setOnClickListener {
                if (pendingFirebaseImport != null) {
                    notice.text = "Still reading Firebase client configuration…"
                    return@setOnClickListener
                }
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                },IMPORT_FIREBASE_CONFIG)
            }
        })
        panel.addView(Button(this).apply {
            text = "Enable FCM connection wake"
            setOnClickListener {
                notice.text = runCatching { WakeConfig.enable(applicationContext).toString() }
                    .getOrElse { "Import Firebase config and save encrypted pairing first" }
            }
        })
        panel.addView(Button(this).apply {
            text = "Disable FCM connection wake"
            setOnClickListener { notice.text = WakeConfig.disable(applicationContext).toString() }
        })
        panel.addView(Button(this).apply {
            text = "Reset Firebase configuration (wake must be disabled)"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Reset Firebase client configuration?")
                    .setMessage("Only Firebase wake settings will be reset. Saved pairing and local activity history will be preserved. Disable FCM wake first.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Reset") { _, _ ->
                        val appContext = applicationContext
                        val interruptedImport = pendingFirebaseImport
                        Thread {
                            val outcome = runCatching { WakeConfig.resetConfiguration(appContext) }
                            runOnUiThread {
                                if (isFinishing || isDestroyed) return@runOnUiThread
                                if (outcome.isSuccess && pendingFirebaseImport == interruptedImport) {
                                    pendingFirebaseImport = null
                                }
                                notice.text = outcome.fold({ it.toString() },
                                    { "Disable FCM wake before resetting configuration" })
                            }
                        }.start()
                    }.show()
            }
        })
        panel.addView(Button(this).apply {
            text = "Open Android Accessibility settings"
            setOnClickListener {
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })
        panel.addView(Button(this).apply {
            text = "Enable local screen control"
            setOnClickListener {
                ServiteurAccessibilityService.setUserEnabled(this@MainActivity,true)
                notice.text = "Screen interaction enabled locally; Android Accessibility grant also required"
            }
        })
        panel.addView(Button(this).apply {
            text = "Disable local screen control"
            setOnClickListener {
                ServiteurAccessibilityService.setUserEnabled(this@MainActivity,false)
                notice.text = "Screen interaction disabled"
            }
        })
        panel.addView(Button(this).apply {
            text = "Cycle history retention (7 / 30 / 90 days)"
            setOnClickListener {
                val current = ContextStore(this@MainActivity).use { it.retentionDays() }
                val next = when (current) { 7 -> 30; 30 -> 90; else -> 7 }
                val setting = ContextStore(this@MainActivity).use { it.setRetentionDays(next) }
                notice.text = "Local history retention: " + setting.getInt("retentionDays") + " days"
            }
        })
        panel.addView(Button(this).apply {
            text = "Delete local activity and physical history"
            setOnClickListener {
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("Delete local physical history?")
                    .setMessage("This deletes all stored classifications and manually recorded physical context from this handset.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Delete") { _, _ ->
                        ContextStore(this@MainActivity).use { it.clearAll() }
                        notice.text = "All local history deleted"
                    }.show()
            }
        })
        panel.addView(Button(this).apply { text = "Open bubble level"; setOnClickListener { startActivity(Intent(this@MainActivity, LevelActivity::class.java)) } })
        panel.addView(Button(this).apply { text = "Open Serviteur browser"; setOnClickListener { startActivity(Intent(this@MainActivity, BrowserActivity::class.java)) } })
        panel.addView(Button(this).apply {
            text = "Enable location access (while using Serviteur)"
            setOnClickListener {
                requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), LOCATION_PERMISSION)
            }
        })
        panel.addView(Button(this).apply {
            text = "Refresh location"
            setOnClickListener {
                notice.text = runCatching { FreshLocation.start(this@MainActivity, "automatic").optString("state") }
                    .getOrElse { "Connect, grant Android location permission and keep Serviteur visible" }
            }
        })
        panel.addView(Button(this).apply {
            text = "Select a document for the active session"
            setOnClickListener {
                if (!SessionService.active) { notice.text = "Connect first"; return@setOnClickListener }
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }, SELECT_DOCUMENT)
            }
        })
        panel.addView(Button(this).apply {
            text = "Clear shared document"
            setOnClickListener {
                NativeTools.selectedDocument = null
                notice.text = "Document no longer shared"
            }
        })
        panel.addView(Button(this).apply {
            text = "Select Obsidian vault folder"
            setOnClickListener {
                if (!SessionService.active) { notice.text = "Connect first"; return@setOnClickListener }
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }, SELECT_VAULT)
            }
        })
        panel.addView(Button(this).apply {
            text = "Clear shared vault"
            setOnClickListener {
                VaultTools.setShare(null)
                notice.text = "Vault no longer shared"
            }
        })
        panel.addView(Button(this).apply {
            text = "Save received file"
            setOnClickListener {
                val pending = IncomingFiles.pendingExport()
                if (pending == null) { notice.text = "No verified incoming file to save"; return@setOnClickListener }
                pendingExportId = pending.first
                try {
                    startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = pending.third
                        putExtra(Intent.EXTRA_TITLE, pending.second)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    }, SAVE_INCOMING)
                } catch (_: Exception) {
                    pendingExportId = null
                    notice.text = "No document provider available"
                }
            }
        })
        panel.addView(status)
        panel.addView(notice)
        panel.addView(TextView(this).apply {
            text = "An active session remains connected when you switch apps. Use Disconnect here or in the ongoing notification. No automatic restart after the service stops."
        })
        setContentView(ScrollView(this).apply { addView(panel) })
        try {
            store.load()?.let {
                endpoint.setText(it.endpoint)
                token.setText(it.token)
                remember.isChecked = true
            }
        } catch (_: Exception) { notice.text = "Saved pairing is unavailable; enter credentials again or forget the pairing." }
    }

    private fun currentPairing() = Pairing(endpoint.text.toString().trim(), token.text.toString())

    private fun requestConnect() {
        if (SessionService.active) return
        if (!currentPairing().valid()) {
            notice.text = "Enter a secure WebSocket URL and a valid device token"
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), notificationPermission)
            return
        }
        startSession()
    }

    private fun startSession() {
        if (SessionService.active) return
        val pairing = currentPairing()
        if (!pairing.valid()) { notice.text = "Connection settings are invalid"; return }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(SessionService.CHANNEL, "Android Serviteur session", NotificationManager.IMPORTANCE_LOW))
        if (!manager.areNotificationsEnabled() || manager.getNotificationChannel(SessionService.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
            notice.text = "Enable Android Serviteur session notifications so the active connection remains visible."
            return
        }
        try {
            if (remember.isChecked) store.save(pairing) else store.clear()
        } catch (_: Exception) {
            notice.text = "Unable to update secure pairing storage; session not started."
            return
        }
        try {
            startForegroundService(Intent(this, SessionService::class.java)
                .setAction(SessionService.ACTION_CONNECT)
                .putExtra("endpoint", pairing.endpoint)
                .putExtra("token", pairing.token))
            notice.text = ""
            connectButton.isEnabled = false
        } catch (_: Exception) { notice.text = "Android did not allow the foreground session to start." }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == ACTIVITY_PERMISSION) {
            notice.text = if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) "Physical activity permission granted" else "Physical activity permission denied"
            return
        }
        if (requestCode == LOCATION_PERMISSION) {
            notice.text = if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) "Location permission granted; location refresh is available while Serviteur is visible" else "Location permission not granted"
            return
        }
        if (requestCode != notificationPermission) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startSession()
        else notice.text = "Notification permission is required for a visible remote session."
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pendingExportId", pendingExportId)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == IMPORT_FIREBASE_CONFIG) {
            if (resultCode != RESULT_OK) return
            val uri = data?.data ?: return
            if (uri.scheme != "content") {
                notice.text = "Select an Android document provider configuration"
                return
            }
            notice.text = "Reading Firebase client configuration…"
            val appContext = applicationContext
            val generation = WakeConfig.beginConfigImport()
            pendingFirebaseImport = generation
            // A SAF document provider may block indefinitely; never read it on
            // the UI thread that also handles Disconnect and notification actions.
            Thread {
                val outcome = runCatching {
                    val config = appContext.contentResolver.openInputStream(uri)?.use(WakeConfig::readClientConfig)
                        ?: error("Cannot read configuration")
                    WakeConfig.configure(appContext, config, generation)
                }
                runOnUiThread {
                    if (pendingFirebaseImport != generation) return@runOnUiThread
                    pendingFirebaseImport = null
                    if (!isFinishing && !isDestroyed) {
                        notice.text = outcome.fold({ "Firebase app configured: " + it.optString("projectId") },
                            { "Invalid Firebase Android config or conflicting project" })
                    }
                }
            }.start()
            return
        }
        if (requestCode == SCREEN_SHARE_REQUEST) {
            if (resultCode != RESULT_OK || data == null || !SessionService.active) {
                notice.text = "Screen sharing not started"; return
            }
            try {
                startForegroundService(Intent(this,ScreenCaptureService::class.java)
                    .setAction(ScreenCaptureService.ACTION_START)
                    .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE,resultCode)
                    .putExtra(ScreenCaptureService.EXTRA_RESULT_DATA,data))
                notice.text = "Starting Android-approved screen sharing; use Stop to end it"
            } catch (_: Exception) { notice.text = "Unable to start screen sharing foreground service" }
            return
        }
        if (requestCode == SAVE_INCOMING) {
            val id = pendingExportId
            pendingExportId = null
            val uri = data?.data
            if (resultCode != RESULT_OK || id == null || uri == null) return
            notice.text = "Saving received file…"
            Thread {
                val saved = runCatching { IncomingFiles.save(applicationContext, id, uri) }.getOrDefault("failed")
                runOnUiThread {
                    notice.text = when (saved) {
                        "verified" -> "Received file saved and checksum verified"
                        "written_unverified" -> "Received file saved; provider did not allow readback verification"
                        else -> "Save failed; check the destination. A partial document may remain."
                    }
                }
            }.start()
            return
        }
        if (requestCode == SELECT_VAULT) {
            if (resultCode != RESULT_OK || !SessionService.active) return
            val uri = data?.data ?: return
            if (uri.scheme != "content" || !android.provider.DocumentsContract.isTreeUri(uri)) return
            VaultTools.setShare(uri, (data.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0)
            notice.text = "Vault shared with the active session; clear or disconnect to stop access"
            return
        }
        if (requestCode != SELECT_DOCUMENT || resultCode != RESULT_OK || !SessionService.active) return
        val uri = data?.data ?: return
        if (uri.scheme != "content") return
        NativeTools.selectedDocument = uri
        notice.text = "Selected document is available to this session until cleared or disconnected"
    }

    override fun onResume() {
        super.onResume()
        visibleActivity = this
    }

    override fun onPause() {
        if (visibleActivity === this) { visibleActivity = null; FreshLocation.clear() }
        super.onPause()
    }

    private fun disconnect() {
        NativeTools.selectedDocument = null
        VaultTools.setShare(null)
        if (SessionService.active) {
            stopService(Intent(this, SessionService::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        ui.removeCallbacks(refresh)
        refresh.run()
    }

    override fun onStop() {
        ui.removeCallbacks(refresh)
        super.onStop()
    }
}
