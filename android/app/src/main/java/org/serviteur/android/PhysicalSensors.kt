package org.serviteur.android

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.acos
import kotlin.math.sqrt

/** Short, foreground-only observations. No persistent sensor subscriptions or history. */
class PhysicalSensors(context: Context) {
    private val manager = context.getSystemService(SensorManager::class.java)
    private data class Kind(val type: Int, val key: String, val units: String)
    private val kinds = listOf(
        Kind(Sensor.TYPE_ACCELEROMETER, "accelerometer", "m/s²"),
        Kind(Sensor.TYPE_LINEAR_ACCELERATION, "linearAcceleration", "m/s²"),
        Kind(Sensor.TYPE_GRAVITY, "gravity", "m/s²"),
        Kind(Sensor.TYPE_GYROSCOPE, "gyroscope", "rad/s"),
        Kind(Sensor.TYPE_MAGNETIC_FIELD, "magneticField", "µT"),
        Kind(Sensor.TYPE_ROTATION_VECTOR, "rotationVector", "unitless"),
        Kind(Sensor.TYPE_GAME_ROTATION_VECTOR, "gameRotationVector", "unitless"),
        Kind(Sensor.TYPE_LIGHT, "light", "lux"),
        Kind(Sensor.TYPE_PROXIMITY, "proximity", "cm"),
        Kind(Sensor.TYPE_PRESSURE, "pressure", "hPa"),
        Kind(Sensor.TYPE_AMBIENT_TEMPERATURE, "ambientTemperature", "°C"),
        Kind(Sensor.TYPE_RELATIVE_HUMIDITY, "relativeHumidity", "%")
    )

    fun inventory(): JSONObject {
        val sensors = JSONArray()
        for (kind in kinds) {
            val sensor = manager.getDefaultSensor(kind.type)
            val entry = JSONObject().put("key", kind.key).put("type", kind.type)
                .put("units", kind.units).put("available", sensor != null)
            if (sensor != null) {
                entry.put("name", sensor.name).put("vendor", sensor.vendor)
                    .put("resolution", sensor.resolution.toDouble())
                    .put("maximumRange", sensor.maximumRange.toDouble())
                    .put("powerMa", sensor.power.toDouble())
                    .put("minDelayUs", sensor.minDelay)
            }
            sensors.put(entry)
        }
        val discovered = JSONArray(manager.getSensorList(Sensor.TYPE_ALL).map { sensor ->
            JSONObject().put("name", sensor.name).put("vendor", sensor.vendor)
                .put("type", sensor.type).put("stringType", sensor.stringType)
                .put("reportingMode", sensor.reportingMode).put("wakeUp", sensor.isWakeUpSensor)
                .put("powerMa", if (sensor.power.isFinite()) sensor.power.toDouble() else JSONObject.NULL)
                .put("minDelayUs", sensor.minDelay)
        })
        return JSONObject().put("sensors", sensors).put("allDiscoveredSensors", discovered)
            .put("coordinateFrame", "Android natural device orientation: +X right, +Y top, +Z out of screen")
    }

    private data class Reading(val values: FloatArray, val accuracy: Int, val timestampNs: Long)
    private fun capture(requested: List<Kind>): Pair<Map<Int, Reading>, Map<Int, String>> {
        val readings = mutableMapOf<Int, Reading>()
        val errors = mutableMapOf<Int, String>()
        val available = requested.mapNotNull { kind ->
            manager.getDefaultSensor(kind.type)?.let { kind to it }
                ?: run { errors[kind.type] = "not_available"; null }
        }
        if (available.isEmpty()) return readings to errors
        val lock = Any()
        val pending = available.map { it.first.type }.toMutableSet()
        val latch = CountDownLatch(pending.size)
        val thread = HandlerThread("serviteur-sensor-snapshot").apply { start() }
        val handler = Handler(thread.looper)
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            override fun onSensorChanged(event: SensorEvent) {
                synchronized(lock) {
                    if (!pending.remove(event.sensor.type)) return
                    readings[event.sensor.type] = Reading(event.values.copyOf(), event.accuracy, event.timestamp)
                    latch.countDown()
                }
            }
        }
        try {
            for ((kind, sensor) in available) {
                val registered = runCatching {
                    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
                }.getOrDefault(false)
                if (!registered) synchronized(lock) {
                    if (pending.remove(kind.type)) {
                        errors[kind.type] = "registration_failed"
                        latch.countDown()
                    }
                }
            }
            latch.await(1800, TimeUnit.MILLISECONDS)
        } finally {
            manager.unregisterListener(listener)
            thread.quitSafely()
        }
        return synchronized(lock) {
            pending.forEach { errors[it] = "no_sample_before_timeout" }
            pending.clear()
            readings.toMap() to errors.toMap()
        }
    }

    private fun readingJson(r: Reading): JSONObject {
        val values = JSONArray()
        r.values.forEach { values.put(if (it.isFinite()) it.toDouble() else JSONObject.NULL) }
        return JSONObject().put("values", values).put("accuracyCode", r.accuracy)
            .put("sensorTimestampElapsedNs", r.timestampNs.toString())
            .put("ageMs", ((SystemClock.elapsedRealtimeNanos() - r.timestampNs) / 1_000_000L).coerceAtLeast(0L))
    }

    fun snapshot(): JSONObject {
        val (readings, errors) = capture(kinds)
        val result = JSONObject()
        for (kind in kinds) {
            val r = readings[kind.type]
            result.put(kind.key, (if (r == null) JSONObject().put("status", errors[kind.type] ?: "unavailable")
                else readingJson(r).put("status", "ok")).put("units", kind.units))
        }
        return JSONObject().put("capturedAtUnixMs", System.currentTimeMillis())
            .put("coordinateFrame", "Android natural device orientation")
            .put("readings", result)
    }

    fun readSensor(key: String): JSONObject {
        val kind = kinds.firstOrNull { it.key == key } ?: error("Unknown sensor key")
        val (readings, errors) = capture(listOf(kind))
        val reading = readings[kind.type]
        return (if (reading == null) JSONObject().put("status", errors[kind.type] ?: "unavailable")
            else readingJson(reading).put("status", "ok"))
            .put("sensor", key).put("units", kind.units)
    }

    /** Bounded observation window; the caller receives actual sample timing, not the requested rate as fact. */
    fun sampleSensor(key: String, durationMs: Int, rateHz: Int): JSONObject {
        require(durationMs in 100..3000 && rateHz in 1..50)
        val kind = kinds.firstOrNull { it.key == key } ?: error("Unknown sensor key")
        val result = JSONObject().put("sensor", key).put("units", kind.units)
            .put("requestedDurationMs", durationMs).put("requestedRateHz", rateHz)
        val sensor = manager.getDefaultSensor(kind.type)
            ?: return result.put("status", "not_available")
        val lock = Any()
        val readings = mutableListOf<Reading>()
        val thread = HandlerThread("serviteur-sensor-window").apply { start() }
        val handler = Handler(thread.looper)
        var collecting = true
        val finished = CountDownLatch(1)
        val startNs = SystemClock.elapsedRealtimeNanos()
        val listener = object : SensorEventListener {
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            override fun onSensorChanged(event: SensorEvent) {
                synchronized(lock) {
                    if (!collecting || !SessionService.active || event.timestamp < startNs) return
                    if (readings.size >= 150) return
                    val previous = readings.lastOrNull()
                    if (previous != null && event.timestamp - previous.timestampNs < 1_000_000_000L / rateHz * 9 / 10) return
                    readings.add(Reading(event.values.copyOf(), event.accuracy, event.timestamp))
                }
            }
        }
        try {
            val registered = manager.registerListener(listener, sensor, 1_000_000 / rateHz, handler)
            if (!registered) return result.put("status", "registration_failed")
            handler.postDelayed({ finished.countDown() }, durationMs.toLong())
            finished.await(durationMs.toLong() + 500, TimeUnit.MILLISECONDS)
        } finally {
            synchronized(lock) { collecting = false }
            manager.unregisterListener(listener)
            thread.quitSafely()
        }
        val samples = synchronized(lock) { readings.toList() }
        val span = if (samples.size > 1) (samples.last().timestampNs - samples.first().timestampNs) / 1_000_000_000.0 else 0.0
        return result.put("status", if (samples.isEmpty()) "no_samples" else "ok")
            .put("count", samples.size).put("observedSpanMs", span * 1000.0)
            .put("observedRateHz", if (span > 0) (samples.size - 1) / span else JSONObject.NULL)
            .put("samples", JSONArray(samples.map { readingJson(it) }))
    }

    fun level(): JSONObject {
        val orientation = orientation()
        return orientation.optJSONObject("level")?.put("status", "ok")
            ?: JSONObject().put("status", "unavailable")
    }

    fun compass(): JSONObject {
        val orientation = orientation()
        val heading = orientation.opt("azimuthDeg")
        return JSONObject().put("status", if (heading is Number) "ok" else "unavailable")
            .put("headingDeg", heading ?: JSONObject.NULL)
            .put("reference", orientation.optString("headingReference", "unavailable"))
            .put("estimatedHeadingAccuracyDeg", orientation.opt("estimatedHeadingAccuracyDeg") ?: JSONObject.NULL)
            .put("coordinateFrame", "device top edge; magnetic north, not true north")
    }

    fun orientation(): JSONObject {
        val selected = kinds.filter { it.type in listOf(Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER) }
        val (readings, _) = capture(selected)
        val result = JSONObject().put("capturedAtUnixMs", System.currentTimeMillis())
            .put("coordinateFrame", "Android natural device orientation; not human gaze")
        val absolute = readings[Sensor.TYPE_ROTATION_VECTOR]
        val rotation = absolute ?: readings[Sensor.TYPE_GAME_ROTATION_VECTOR]
        if (rotation != null) {
            val matrix = FloatArray(9)
            val angles = FloatArray(3)
            SensorManager.getRotationMatrixFromVector(matrix, rotation.values)
            SensorManager.getOrientation(matrix, angles)
            val azimuth = Math.toDegrees(angles[0].toDouble())
            result.put("orientationStatus", "ok")
                .put("azimuthDeg", if (absolute != null) (azimuth + 360.0) % 360.0 else JSONObject.NULL)
                .put("headingReference", if (absolute != null) "magnetic_north" else "relative_yaw_only")
                .put("pitchDeg", Math.toDegrees(angles[1].toDouble()))
                .put("rollDeg", Math.toDegrees(angles[2].toDouble()))
                .put("rotationSample", readingJson(rotation))
            if (absolute != null && rotation.values.size >= 5 && rotation.values[4].isFinite() && rotation.values[4] >= 0f) {
                result.put("estimatedHeadingAccuracyDeg", Math.toDegrees(rotation.values[4].toDouble()))
            }
        } else result.put("orientationStatus", "rotation_vector_unavailable")
        val gravity = readings[Sensor.TYPE_GRAVITY]
        val level = gravity ?: readings[Sensor.TYPE_ACCELEROMETER]
        if (level != null && level.values.size >= 3) {
            val x = level.values[0].toDouble()
            val y = level.values[1].toDouble()
            val z = level.values[2].toDouble()
            val magnitude = sqrt(x*x + y*y + z*z)
            if (magnitude.isFinite() && magnitude > 0.001) {
                result.put("level", JSONObject()
                    .put("source", if (gravity != null) "gravity" else "accelerometer_stationary_only")
                    .put("screenPlaneTiltFromHorizontalDeg", Math.toDegrees(acos((kotlin.math.abs(z) / magnitude).coerceIn(0.0, 1.0))))
                    .put("topEdgeAxisTiltFromHorizontalDeg", Math.toDegrees(kotlin.math.asin((kotlin.math.abs(y) / magnitude).coerceIn(0.0, 1.0))))
                    .put("rightEdgeAxisTiltFromHorizontalDeg", Math.toDegrees(kotlin.math.asin((kotlin.math.abs(x) / magnitude).coerceIn(0.0, 1.0))))
                    .put("sample", readingJson(level)))
            }
        }
        return result
    }
}
