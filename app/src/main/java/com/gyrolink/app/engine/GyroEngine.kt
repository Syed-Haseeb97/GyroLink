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
 *
 * Also supports a short sample-based bias calibration while the device is held still.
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

    // --- Calibration state ---
    private var calibrating = false
    private var calibSumX = 0.0
    private var calibSumY = 0.0
    private var calibSumZ = 0.0
    private var calibCount = 0
    private var calibStartMs = 0L
    private var calibCallback: ((Float, Float, Float) -> Unit)? = null
    private val calibDurationMs = 1200L

    fun start() {
        if (gyro == null) return
        sensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        lastTimestampNs = 0L
        smoothX = 0f
        smoothY = 0f
        calibrating = false
    }

    fun updateSettings(s: AppSettings) {
        settings = s
    }

    /**
     * Hold the phone still (preferably flat on a table). Samples gyro for ~1.2 s and
     * returns the average as the new bias via [onComplete].
     */
    fun startCalibration(onComplete: (Float, Float, Float) -> Unit) {
        if (gyro == null) {
            onComplete(0f, 0f, 0f)
            return
        }
        // Ensure listener is registered
        sensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME)
        calibrating = true
        calibSumX = 0.0
        calibSumY = 0.0
        calibSumZ = 0.0
        calibCount = 0
        calibStartMs = System.currentTimeMillis()
        calibCallback = onComplete
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.sensor.type != Sensor.TYPE_GYROSCOPE) return

        // Calibration path: accumulate raw samples, ignore aiming
        if (calibrating) {
            calibSumX += event.values[0]
            calibSumY += event.values[1]
            calibSumZ += event.values[2]
            calibCount++
            if (System.currentTimeMillis() - calibStartMs >= calibDurationMs && calibCount > 10) {
                calibrating = false
                val bx = (calibSumX / calibCount).toFloat()
                val by = (calibSumY / calibCount).toFloat()
                val bz = (calibSumZ / calibCount).toFloat()
                val cb = calibCallback
                calibCallback = null
                cb?.invoke(bx, by, bz)
            }
            return
        }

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
        val gx = event.values[0] - settings.biasX
        val gy = event.values[1] - settings.biasY
        // gz reserved for future use

        // Remap according to display rotation so that tilting the phone always feels natural
        val rotation = displayRotation()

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

    private fun displayRotation(): Int {
        return try {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.rotation
        } catch (_: Exception) {
            Surface.ROTATION_0
        }
    }
}
