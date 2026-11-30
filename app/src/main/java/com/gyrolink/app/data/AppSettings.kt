package com.gyrolink.app.data

import kotlinx.serialization.Serializable

/**
 * Persistent user settings and the currently active look-region / sensitivity profile.
 */
@Serializable
data class AppSettings(
    val sensitivityX: Float = 1.8f,
    val sensitivityY: Float = 1.8f,
    val invertY: Boolean = false,
    val deadzone: Float = 0.015f,
    val smoothing: Float = 0.35f,          // 0 = raw, 1 = very smooth (EMA alpha)
    val holdToAim: Boolean = false,
    val autoStartOnBoot: Boolean = false,
    val lookRegionLeft: Float = 0.55f,     // fraction of screen width
    val lookRegionTop: Float = 0.15f,
    val lookRegionRight: Float = 0.95f,
    val lookRegionBottom: Float = 0.75f,
    val activeProfileName: String = "Default",
    val biasX: Float = 0f,
    val biasY: Float = 0f,
    val biasZ: Float = 0f
)
