package com.gyrolink.app.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import com.gyrolink.app.data.AppSettings
import kotlin.math.abs

/**
 * Reads gyroscope, remaps axes for display rotation, applies bias / deadzone / EMA smoothing
 * and sensitivity, then pushes pixel deltas into [GyroRuntimeState].
 */
class GyroEngine(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var settings: AppSettings = GyroRuntimeState.settings.value

    private var smoothX = 0f
    private var smoothY = 0f
    private var lastTimestampNs = 0L

    /** Scale factor converting rad/s * dt into approximate screen pixels. Tuned for typical phones. */
    private val basePixelScale = 280f

    fun start() {
        if (gyro == null) return
        sensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        lastTimestampNs = 0L
        smoothX = 0f
        smoothY = 0f
    }

    fun updateSettings(s: AppSettings) {
        settings = s
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_GYROSCOPE) return
        if (!GyroRuntimeState.aimingEnabled.value) return

        val now = event.timestamp
        if (lastTimestampNs == 0L) {
            lastTimestampNs = now
            return
        }
        val dt = (now - lastTimestampNs) / 1_000_000_000f
        lastTimestampNs = now
        if (dt <= 0f || dt > 0.1f) return // ignore huge jumps

        // Raw rad/s, subtract bias
        var gx = event.values[0] - settings.biasX
        var gy = event.values[1] - settings.biasY
        var gz = event.values[2] - settings.biasZ

        // Remap according to display rotation so that tilting the phone always feels natural
        val rotation = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            contextDisplayRotation()
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        }

        val (rx, ry) = when (rotation) {
            Surface.ROTATION_90 -> Pair(gy, -gx)
            Surface.ROTATION_180 -> Pair(-gx, -gy)
            Surface.ROTATION_270 -> Pair(-gy, gx)
            else -> Pair(gx, gy) // ROTATION_0
        }

        // Deadzone
        val dxRaw = if (abs(rx) < settings.deadzone) 0f else rx
        val dyRaw = if (abs(ry) < settings.deadzone) 0f else ry

        // EMA smoothing (alpha = 1 - smoothing)
        val alpha = (1f - settings.smoothing).coerceIn(0.05f, 1f)
        smoothX = smoothX + alpha * (dxRaw - smoothX)
        smoothY = smoothY + alpha * (dyRaw - smoothY)

        var pixelDx = smoothX * dt * basePixelScale * settings.sensitivityX
        var pixelDy = smoothY * dt * basePixelScale * settings.sensitivityY

        if (settings.invertY) pixelDy = -pixelDy

        GyroRuntimeState.addDeltas(pixelDx, pixelDy)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun contextDisplayRotation(): Int {
        return try {
            windowManager.defaultDisplay.rotation
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }
}
