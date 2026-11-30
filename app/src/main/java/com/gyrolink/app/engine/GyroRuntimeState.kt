package com.gyrolink.app.engine

import com.gyrolink.app.data.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Shared runtime state between the Application, ForegroundService, AccessibilityService and UI.
 */
object GyroRuntimeState {

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _aimingEnabled = MutableStateFlow(false)
    val aimingEnabled: StateFlow<Boolean> = _aimingEnabled.asStateFlow()

    private val _serviceRunning = MutableStateFlow(false)
    val serviceRunning: StateFlow<Boolean> = _serviceRunning.asStateFlow()

    /** Live preview deltas for the sensitivity preview crosshair (not consumed by accessibility). */
    private val _previewDx = MutableStateFlow(0f)
    private val _previewDy = MutableStateFlow(0f)
    val previewDx: StateFlow<Float> = _previewDx.asStateFlow()
    val previewDy: StateFlow<Float> = _previewDy.asStateFlow()

    /** Pixel deltas produced by GyroEngine; consumed by AccessibilityService. */
    @Volatile
    var pendingDx: Float = 0f

    @Volatile
    var pendingDy: Float = 0f

    fun updateFromSettings(settings: AppSettings) {
        _settings.value = settings
    }

    fun setAimingEnabled(enabled: Boolean) {
        _aimingEnabled.value = enabled
        if (!enabled) {
            pendingDx = 0f
            pendingDy = 0f
        }
    }

    fun toggleAiming() {
        setAimingEnabled(!_aimingEnabled.value)
    }

    fun setServiceRunning(running: Boolean) {
        _serviceRunning.value = running
        if (!running) {
            setAimingEnabled(false)
        }
    }

    fun consumeDeltas(): Pair<Float, Float> {
        val dx = pendingDx
        val dy = pendingDy
        pendingDx = 0f
        pendingDy = 0f
        return dx to dy
    }

    fun addDeltas(dx: Float, dy: Float) {
        pendingDx += dx
        pendingDy += dy
    }

    fun setPreviewDeltas(dx: Float, dy: Float) {
        _previewDx.value = dx
        _previewDy.value = dy
    }
}
