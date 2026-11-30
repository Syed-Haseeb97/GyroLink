package com.gyrolink.app.data

import kotlinx.serialization.Serializable

@Serializable
data class GameProfile(
    val name: String,
    val sensitivityX: Float = 1.8f,
    val sensitivityY: Float = 1.8f,
    val invertY: Boolean = false,
    val deadzone: Float = 0.015f,
    val smoothing: Float = 0.35f,
    val lookRegionLeft: Float = 0.55f,
    val lookRegionTop: Float = 0.15f,
    val lookRegionRight: Float = 0.95f,
    val lookRegionBottom: Float = 0.75f
)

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
    val showRegionPreview: Boolean = true,
    val linkSensitivityXY: Boolean = true,
    val lookRegionLeft: Float = 0.55f,     // fraction of screen width
    val lookRegionTop: Float = 0.15f,
    val lookRegionRight: Float = 0.95f,
    val lookRegionBottom: Float = 0.75f,
    val activeProfileName: String = "Default",
    val profiles: List<GameProfile> = listOf(
        GameProfile("Default"),
        GameProfile("Free Fire", sensitivityX = 2.2f, sensitivityY = 2.2f),
        GameProfile("COD Mobile", sensitivityX = 1.6f, sensitivityY = 1.6f, deadzone = 0.02f)
    ),
    val biasX: Float = 0f,
    val biasY: Float = 0f,
    val biasZ: Float = 0f
) {
    fun toProfile(name: String = activeProfileName): GameProfile = GameProfile(
        name = name,
        sensitivityX = sensitivityX,
        sensitivityY = sensitivityY,
        invertY = invertY,
        deadzone = deadzone,
        smoothing = smoothing,
        lookRegionLeft = lookRegionLeft,
        lookRegionTop = lookRegionTop,
        lookRegionRight = lookRegionRight,
        lookRegionBottom = lookRegionBottom
    )

    fun applyProfile(p: GameProfile): AppSettings = copy(
        activeProfileName = p.name,
        sensitivityX = p.sensitivityX,
        sensitivityY = p.sensitivityY,
        invertY = p.invertY,
        deadzone = p.deadzone,
        smoothing = p.smoothing,
        lookRegionLeft = p.lookRegionLeft,
        lookRegionTop = p.lookRegionTop,
        lookRegionRight = p.lookRegionRight,
        lookRegionBottom = p.lookRegionBottom
    )
}
