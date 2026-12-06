package org.serviteur.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.Context
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.app.KeyguardManager
import android.util.Base64
import android.view.WindowManager
import java.io.ByteArrayOutputStream
import org.json.JSONObject

/** Android MediaProjection consent and an ongoing stop action are mandatory. No silent screen capture. */
class ScreenCaptureService : Service() {
    companion object {
        const val ACTION_START = "org.serviteur.android.START_SCREEN"
        const val ACTION_STOP = "org.serviteur.android.STOP_SCREEN"
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_RESULT_DATA = "resultData"
        private const val CHANNEL = "serviteur_screen_share"
        private const val NOTIFICATION_ID = 212
        @Volatile private var activeService: ScreenCaptureService? = null
        @Volatile private var state = "stopped"

        fun status(): JSONObject = JSONObject().put("state",state)
            .put("sharing", activeService != null && state == "active")
            .put("requiresAndroidConsent",true).put("capturesOtherApps",true)
            .put("screenContentCanBeSensitive",true)
        fun stop(context: Context) {
            context.startService(Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP))
        }
        fun snapshot(): JSONObject {
            check(SessionService.active)
            val service = activeService ?: error("Approve screen sharing on the phone first")
            return service.readFrame()
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var startedElapsed = 0L

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL,"Serviteur screen sharing",NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows when Android screen sharing is active; stop at any time"
            })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START || !SessionService.active || activeService != null) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            state = "starting"
            val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val stop = PendingIntent.getService(this, 2,
                Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Android Serviteur: screen sharing")
                .setContentText("Your screen is being shared on request. Tap Stop to end sharing.")
                .setContentIntent(open).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build())
                .build()
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(NOTIFICATION_ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            else startForeground(NOTIFICATION_ID,notification)

            val code = intent.getIntExtra(EXTRA_RESULT_CODE,0)
            val permission = if (Build.VERSION.SDK_INT >= 33)
                intent.getParcelableExtra(EXTRA_RESULT_DATA,Intent::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
            check(code == android.app.Activity.RESULT_OK && permission != null)
            val manager = getSystemService(MediaProjectionManager::class.java)
            val capture = manager.getMediaProjection(code, permission)
                ?: error("Android did not grant screen capture")
            projection = capture
            capture.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { main.post { stopSelf() } }
                override fun onCapturedContentResize(width: Int, height: Int) {
                    // A projection token creates only one display. Resize the existing display.
                    main.post { if (projection === capture && width > 0 && height > 0) resize(width,height) }
                }
            }, main)
            val wm = getSystemService(WindowManager::class.java)
            val rect = if (Build.VERSION.SDK_INT >= 30) wm.maximumWindowMetrics.bounds
                else @Suppress("DEPRECATION") android.graphics.Rect(0,0,resources.displayMetrics.widthPixels,resources.displayMetrics.heightPixels)
            val width = rect.width().coerceAtLeast(1)
            val height = rect.height().coerceAtLeast(1)
            val density = resources.displayMetrics.densityDpi
            reader = ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2)
            display = capture.createVirtualDisplay("Serviteur screen",width,height,density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader!!.surface,null,main)
            activeService = this
            startedElapsed = SystemClock.elapsedRealtime()
            state = "active"
        } catch (_: Exception) {
            state = "failed"
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun resize(width: Int,height: Int) {
        val old = reader
        val virtual = display ?: return
        val next = ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2)
        reader = next
        virtual.resize(width,height,resources.displayMetrics.densityDpi)
        virtual.setSurface(next.surface)
        old?.close()
    }

    private fun readFrame(): JSONObject {
        check(activeService === this && state == "active")
        check(!getSystemService(KeyguardManager::class.java).isDeviceLocked) { "Unlock phone to share the screen" }
        val source = reader ?: error("Capture is not ready")
        var image = source.acquireLatestImage()
        val deadline = SystemClock.elapsedRealtime() + 2200
        while (image == null && SystemClock.elapsedRealtime() < deadline) {
            Thread.sleep(100)
            check(activeService === this && SessionService.active)
            image = source.acquireLatestImage()
        }
        val frame = image ?: error("No screen frame available")
        try {
            val width = frame.width
            val height = frame.height
            val plane = frame.planes.first()
            check(plane.pixelStride == 4 && width > 0 && height > 0)
            val raw = plane.buffer
            val row = ByteArray(width * 4)
            val pixels = java.nio.ByteBuffer.allocate(width * height * 4)
            for (y in 0 until height) {
                raw.position(y * plane.rowStride)
                raw.get(row,0,row.size)
                pixels.put(row)
            }
            pixels.flip()
            val bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
            try {
                bitmap.copyPixelsFromBuffer(pixels)
                val ratio = minOf(1.0,1280.0 / maxOf(width,height))
                val scaled = if (ratio < 1.0) Bitmap.createScaledBitmap(bitmap,
                    maxOf(1,(width*ratio).toInt()),maxOf(1,(height*ratio).toInt()),true) else bitmap
                try {
                    val stream = ByteArrayOutputStream()
                    check(scaled.compress(Bitmap.CompressFormat.JPEG,70,stream))
                    val bytes = stream.toByteArray()
                    check(bytes.size <= 1_500_000)
                    check(activeService === this && SessionService.active)
                    return JSONObject().put("mimeType","image/jpeg")
                        .put("base64",Base64.encodeToString(bytes,Base64.NO_WRAP))
                        .put("width",scaled.width).put("height",scaled.height)
                        .put("sharingStartedElapsedMs",startedElapsed)
                } finally { if (scaled !== bitmap) scaled.recycle() }
            } finally { bitmap.recycle() }
        } finally { frame.close() }
    }

    override fun onDestroy() {
        if (activeService === this) activeService = null
        display?.release(); display = null
        reader?.close(); reader = null
        val old = projection
        projection = null
        runCatching { old?.stop() }
        state = "stopped"
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
