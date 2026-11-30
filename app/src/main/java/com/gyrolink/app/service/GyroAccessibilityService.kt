package com.gyrolink.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import com.gyrolink.app.engine.GyroRuntimeState
import kotlin.math.abs

/**
 * Injects continuous touch-drag gestures inside the user-defined look region.
 * When the virtual finger approaches the edge it lifts and recenters so rotation stays unlimited.
 */
class GyroAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: GyroAccessibilityService? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    /** ~12 ms ≈ 80 Hz for lower perceived latency. */
    private val tickMs = 12L

    private var fingerX = 0f
    private var fingerY = 0f
    private var isGestureActive = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            processDeltas()
            handler.postDelayed(this, tickMs)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        resetFingerToCenter()
        handler.post(tickRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tickRunnable)
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    private fun processDeltas() {
        if (!GyroRuntimeState.aimingEnabled.value) {
            if (isGestureActive) {
                isGestureActive = false
            }
            return
        }

        val (dx, dy) = GyroRuntimeState.consumeDeltas()
        if (abs(dx) < 0.2f && abs(dy) < 0.2f) return

        val metrics = resources.displayMetrics
        val settings = GyroRuntimeState.settings.value

        val left = settings.lookRegionLeft * metrics.widthPixels
        val top = settings.lookRegionTop * metrics.heightPixels
        val right = settings.lookRegionRight * metrics.widthPixels
        val bottom = settings.lookRegionBottom * metrics.heightPixels

        val centerX = (left + right) / 2f
        val centerY = (top + bottom) / 2f
        val margin = 20f

        if (!isGestureActive) {
            fingerX = centerX
            fingerY = centerY
            isGestureActive = true
        }

        val nextX = (fingerX + dx).coerceIn(left + margin, right - margin)
        val nextY = (fingerY + dy).coerceIn(top + margin, bottom - margin)

        val path = Path().apply {
            moveTo(fingerX, fingerY)
            lineTo(nextX, nextY)
        }

        // willContinue = true keeps the stroke continuous across frames
        val stroke = GestureDescription.StrokeDescription(path, 0, tickMs, true)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()

        dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                fingerX = nextX
                fingerY = nextY

                val nearEdge = nextX <= left + margin * 2 ||
                        nextX >= right - margin * 2 ||
                        nextY <= top + margin * 2 ||
                        nextY >= bottom - margin * 2
                if (nearEdge) {
                    fingerX = centerX
                    fingerY = centerY
                    isGestureActive = false
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                isGestureActive = false
            }
        }, null)
    }

    private fun resetFingerToCenter() {
        val metrics: DisplayMetrics = resources.displayMetrics
        val s = GyroRuntimeState.settings.value
        fingerX = (s.lookRegionLeft + s.lookRegionRight) / 2f * metrics.widthPixels
        fingerY = (s.lookRegionTop + s.lookRegionBottom) / 2f * metrics.heightPixels
        isGestureActive = false
    }
}
