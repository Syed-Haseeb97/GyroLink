package com.gyrolink.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gyrolink_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SENSITIVITY_X = floatPreferencesKey("sensitivity_x")
        val SENSITIVITY_Y = floatPreferencesKey("sensitivity_y")
        val INVERT_Y = booleanPreferencesKey("invert_y")
        val DEADZONE = floatPreferencesKey("deadzone")
        val SMOOTHING = floatPreferencesKey("smoothing")
        val HOLD_TO_AIM = booleanPreferencesKey("hold_to_aim")
        val AUTO_START = booleanPreferencesKey("auto_start_on_boot")
        val LOOK_LEFT = floatPreferencesKey("look_left")
        val LOOK_TOP = floatPreferencesKey("look_top")
        val LOOK_RIGHT = floatPreferencesKey("look_right")
        val LOOK_BOTTOM = floatPreferencesKey("look_bottom")
        val PROFILE_NAME = stringPreferencesKey("active_profile_name")
        val BIAS_X = floatPreferencesKey("bias_x")
        val BIAS_Y = floatPreferencesKey("bias_y")
        val BIAS_Z = floatPreferencesKey("bias_z")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            sensitivityX = prefs[Keys.SENSITIVITY_X] ?: 1.8f,
            sensitivityY = prefs[Keys.SENSITIVITY_Y] ?: 1.8f,
            invertY = prefs[Keys.INVERT_Y] ?: false,
            deadzone = prefs[Keys.DEADZONE] ?: 0.015f,
            smoothing = prefs[Keys.SMOOTHING] ?: 0.35f,
            holdToAim = prefs[Keys.HOLD_TO_AIM] ?: false,
            autoStartOnBoot = prefs[Keys.AUTO_START] ?: false,
            lookRegionLeft = prefs[Keys.LOOK_LEFT] ?: 0.55f,
            lookRegionTop = prefs[Keys.LOOK_TOP] ?: 0.15f,
            lookRegionRight = prefs[Keys.LOOK_RIGHT] ?: 0.95f,
            lookRegionBottom = prefs[Keys.LOOK_BOTTOM] ?: 0.75f,
            activeProfileName = prefs[Keys.PROFILE_NAME] ?: "Default",
            biasX = prefs[Keys.BIAS_X] ?: 0f,
            biasY = prefs[Keys.BIAS_Y] ?: 0f,
            biasZ = prefs[Keys.BIAS_Z] ?: 0f
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = AppSettings(
                sensitivityX = prefs[Keys.SENSITIVITY_X] ?: 1.8f,
                sensitivityY = prefs[Keys.SENSITIVITY_Y] ?: 1.8f,
                invertY = prefs[Keys.INVERT_Y] ?: false,
                deadzone = prefs[Keys.DEADZONE] ?: 0.015f,
                smoothing = prefs[Keys.SMOOTHING] ?: 0.35f,
                holdToAim = prefs[Keys.HOLD_TO_AIM] ?: false,
                autoStartOnBoot = prefs[Keys.AUTO_START] ?: false,
                lookRegionLeft = prefs[Keys.LOOK_LEFT] ?: 0.55f,
                lookRegionTop = prefs[Keys.LOOK_TOP] ?: 0.15f,
                lookRegionRight = prefs[Keys.LOOK_RIGHT] ?: 0.95f,
                lookRegionBottom = prefs[Keys.LOOK_BOTTOM] ?: 0.75f,
                activeProfileName = prefs[Keys.PROFILE_NAME] ?: "Default",
                biasX = prefs[Keys.BIAS_X] ?: 0f,
                biasY = prefs[Keys.BIAS_Y] ?: 0f,
                biasZ = prefs[Keys.BIAS_Z] ?: 0f
            )
            val next = transform(current)
            prefs[Keys.SENSITIVITY_X] = next.sensitivityX
            prefs[Keys.SENSITIVITY_Y] = next.sensitivityY
            prefs[Keys.INVERT_Y] = next.invertY
            prefs[Keys.DEADZONE] = next.deadzone
            prefs[Keys.SMOOTHING] = next.smoothing
            prefs[Keys.HOLD_TO_AIM] = next.holdToAim
            prefs[Keys.AUTO_START] = next.autoStartOnBoot
            prefs[Keys.LOOK_LEFT] = next.lookRegionLeft
            prefs[Keys.LOOK_TOP] = next.lookRegionTop
            prefs[Keys.LOOK_RIGHT] = next.lookRegionRight
            prefs[Keys.LOOK_BOTTOM] = next.lookRegionBottom
            prefs[Keys.PROFILE_NAME] = next.activeProfileName
            prefs[Keys.BIAS_X] = next.biasX
            prefs[Keys.BIAS_Y] = next.biasY
            prefs[Keys.BIAS_Z] = next.biasZ
        }
    }

    suspend fun setBias(x: Float, y: Float, z: Float) {
        update { it.copy(biasX = x, biasY = y, biasZ = z) }
    }

    suspend fun setLookRegion(left: Float, top: Float, right: Float, bottom: Float) {
        update {
            it.copy(
                lookRegionLeft = left.coerceIn(0f, 1f),
                lookRegionTop = top.coerceIn(0f, 1f),
                lookRegionRight = right.coerceIn(0f, 1f),
                lookRegionBottom = bottom.coerceIn(0f, 1f)
            )
        }
    }
}
