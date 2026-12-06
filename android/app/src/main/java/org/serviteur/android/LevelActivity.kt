package org.serviteur.android

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.sqrt

/** Local bubble level. No network, recording, or background sensor subscription. */
class LevelActivity : Activity(), SensorEventListener {
    private lateinit var manager: SensorManager
    private lateinit var label: TextView
    private lateinit var bubble: BubbleView
    private var sensor: Sensor? = null
    private var filtered: FloatArray? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        manager = getSystemService(SensorManager::class.java)
        sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        label = TextView(this).apply {
            text = "Place the phone screen-up on a stable surface. Remove uneven cases if needed."
            textSize = 17f
            setPadding(24, 24, 24, 24)
        }
        bubble = BubbleView(this)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(label)
        panel.addView(bubble, LinearLayout.LayoutParams(-1, 0, 1f))
        panel.addView(Button(this).apply { text = "Close level"; setOnClickListener { finish() } })
        setContentView(panel)
    }

    override fun onResume() {
        super.onResume()
        filtered = null
        bubble.valid = false
        bubble.invalidate()
        val selected = sensor
        if (selected == null || !manager.registerListener(this, selected, SensorManager.SENSOR_DELAY_UI)) {
            label.text = "Gravity / accelerometer sensor unavailable"
        }
    }

    override fun onPause() {
        manager.unregisterListener(this)
        super.onPause()
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    override fun onSensorChanged(event: SensorEvent) {
        if (event.values.size < 3 || event.values.take(3).any { !it.isFinite() }) return
        val values = filtered ?: event.values.copyOf(3).also { filtered = it }
        for (i in 0..2) values[i] = values[i] * 0.75f + event.values[i] * 0.25f
        val x = values[0].toDouble()
        val y = values[1].toDouble()
        val z = values[2].toDouble()
        val length = sqrt(x*x + y*y + z*z)
        if (!length.isFinite() || length < 1.0) { bubble.valid = false; bubble.invalidate(); return }
        if (sensor?.type == Sensor.TYPE_ACCELEROMETER && abs(length - SensorManager.GRAVITY_EARTH) > 1.0) {
            bubble.valid = false; bubble.invalidate(); label.text = "Hold still for a level reading"; return
        }
        val xTilt = Math.toDegrees(asin((x/length).coerceIn(-1.0,1.0)))
        val yTilt = Math.toDegrees(asin((y/length).coerceIn(-1.0,1.0)))
        if (z <= 0 || abs(xTilt) > 60 || abs(yTilt) > 60) {
            bubble.valid = false; bubble.invalidate(); label.text = "Place the phone approximately horizontal, screen-up"; return
        }
        bubble.dx = (xTilt/15.0).toFloat().coerceIn(-1f,1f)
        bubble.dy = (-yTilt/15.0).toFloat().coerceIn(-1f,1f)
        bubble.level = abs(xTilt) <= 0.5 && abs(yTilt) <= 0.5
        bubble.valid = true
        bubble.invalidate()
        label.text = String.format(Locale.US, "X axis: %+.2f°  |  Y axis: %+.2f°\n%s · %s",
            xTilt, yTilt, if (bubble.level) "Near level" else "Adjust surface",
            if (sensor?.type == Sensor.TYPE_GRAVITY) "Gravity sensor" else "Accelerometer estimate")
    }

    private class BubbleView(context: Context): View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var dx = 0f
        var dy = 0f
        var valid = false
        var level = false
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width/2f
            val cy = height/2f
            val radius = minOf(width,height)*0.37f
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(24,31,40)
            canvas.drawCircle(cx,cy,radius,paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.color = Color.rgb(147,161,176)
            canvas.drawCircle(cx,cy,radius,paint)
            canvas.drawCircle(cx,cy,radius*0.24f,paint)
            canvas.drawLine(cx-radius,cy,cx+radius,cy,paint)
            canvas.drawLine(cx,cy-radius,cx,cy+radius,paint)
            if (valid) {
                val norm = sqrt(dx*dx+dy*dy).coerceAtLeast(1f)
                paint.style = Paint.Style.FILL
                paint.color = if (level) Color.rgb(90,220,155) else Color.rgb(244,189,65)
                canvas.drawCircle(cx+dx/norm*radius*0.76f,cy+dy/norm*radius*0.76f,radius*0.17f,paint)
            }
        }
    }
}
