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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gyrolink_settings")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val SENSITIVITY_X = floatPreferencesKey("sensitivity_x")
        val SENSITIVITY_Y = floatPreferencesKey("sensitivity_y")
        val INVERT_Y = booleanPreferencesKey("invert_y")
        val DEADZONE = floatPreferencesKey("deadzone")
        val SMOOTHING = floatPreferencesKey("smoothing")
        val HOLD_TO_AIM = booleanPreferencesKey("hold_to_aim")
        val AUTO_START = booleanPreferencesKey("auto_start_on_boot")
        val SHOW_REGION = booleanPreferencesKey("show_region_preview")
        val LINK_XY = booleanPreferencesKey("link_sensitivity_xy")
        val LOOK_LEFT = floatPreferencesKey("look_left")
        val LOOK_TOP = floatPreferencesKey("look_top")
        val LOOK_RIGHT = floatPreferencesKey("look_right")
        val LOOK_BOTTOM = floatPreferencesKey("look_bottom")
        val PROFILE_NAME = stringPreferencesKey("active_profile_name")
        val PROFILES_JSON = stringPreferencesKey("profiles_json")
        val BIAS_X = floatPreferencesKey("bias_x")
        val BIAS_Y = floatPreferencesKey("bias_y")
        val BIAS_Z = floatPreferencesKey("bias_z")
    }

    private fun defaultProfilesJson(): String = json.encodeToString(
        listOf(
            GameProfile("Default"),
            GameProfile("Free Fire", sensitivityX = 2.2f, sensitivityY = 2.2f),
            GameProfile("COD Mobile", sensitivityX = 1.6f, sensitivityY = 1.6f, deadzone = 0.02f)
        )
    )

    private fun readProfiles(raw: String?): List<GameProfile> {
        if (raw.isNullOrBlank()) return AppSettings().profiles
        return try {
            json.decodeFromString<List<GameProfile>>(raw)
        } catch (_: Exception) {
            AppSettings().profiles
        }
    }

    private fun fromPrefs(prefs: Preferences): AppSettings {
        return AppSettings(
            sensitivityX = prefs[Keys.SENSITIVITY_X] ?: 1.8f,
            sensitivityY = prefs[Keys.SENSITIVITY_Y] ?: 1.8f,
            invertY = prefs[Keys.INVERT_Y] ?: false,
            deadzone = prefs[Keys.DEADZONE] ?: 0.015f,
            smoothing = prefs[Keys.SMOOTHING] ?: 0.35f,
            holdToAim = prefs[Keys.HOLD_TO_AIM] ?: false,
            autoStartOnBoot = prefs[Keys.AUTO_START] ?: false,
            showRegionPreview = prefs[Keys.SHOW_REGION] ?: true,
            linkSensitivityXY = prefs[Keys.LINK_XY] ?: true,
            lookRegionLeft = prefs[Keys.LOOK_LEFT] ?: 0.55f,
            lookRegionTop = prefs[Keys.LOOK_TOP] ?: 0.15f,
            lookRegionRight = prefs[Keys.LOOK_RIGHT] ?: 0.95f,
            lookRegionBottom = prefs[Keys.LOOK_BOTTOM] ?: 0.75f,
            activeProfileName = prefs[Keys.PROFILE_NAME] ?: "Default",
            profiles = readProfiles(prefs[Keys.PROFILES_JSON]),
            biasX = prefs[Keys.BIAS_X] ?: 0f,
            biasY = prefs[Keys.BIAS_Y] ?: 0f,
            biasZ = prefs[Keys.BIAS_Z] ?: 0f
        )
    }

    private fun writePrefs(prefs: androidx.datastore.preferences.core.MutablePreferences, s: AppSettings) {
        prefs[Keys.SENSITIVITY_X] = s.sensitivityX
        prefs[Keys.SENSITIVITY_Y] = s.sensitivityY
        prefs[Keys.INVERT_Y] = s.invertY
        prefs[Keys.DEADZONE] = s.deadzone
        prefs[Keys.SMOOTHING] = s.smoothing
        prefs[Keys.HOLD_TO_AIM] = s.holdToAim
        prefs[Keys.AUTO_START] = s.autoStartOnBoot
        prefs[Keys.SHOW_REGION] = s.showRegionPreview
        prefs[Keys.LINK_XY] = s.linkSensitivityXY
        prefs[Keys.LOOK_LEFT] = s.lookRegionLeft
        prefs[Keys.LOOK_TOP] = s.lookRegionTop
        prefs[Keys.LOOK_RIGHT] = s.lookRegionRight
        prefs[Keys.LOOK_BOTTOM] = s.lookRegionBottom
        prefs[Keys.PROFILE_NAME] = s.activeProfileName
        prefs[Keys.PROFILES_JSON] = json.encodeToString(s.profiles)
        prefs[Keys.BIAS_X] = s.biasX
        prefs[Keys.BIAS_Y] = s.biasY
        prefs[Keys.BIAS_Z] = s.biasZ
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { fromPrefs(it) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val next = transform(fromPrefs(prefs))
            writePrefs(prefs, next)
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

    suspend fun saveCurrentAsProfile(name: String) {
        update { current ->
            val profile = current.toProfile(name.trim().ifBlank { "Profile" })
            val others = current.profiles.filterNot { it.name.equals(profile.name, ignoreCase = true) }
            current.copy(
                activeProfileName = profile.name,
                profiles = others + profile
            )
        }
    }

    suspend fun loadProfile(name: String) {
        update { current ->
            val p = current.profiles.find { it.name == name } ?: return@update current
            current.applyProfile(p)
        }
    }

    suspend fun deleteProfile(name: String) {
        update { current ->
            if (current.profiles.size <= 1) return@update current
            val remaining = current.profiles.filterNot { it.name == name }
            if (remaining.isEmpty()) return@update current
            val nextActive = if (current.activeProfileName == name) remaining.first() else null
            if (nextActive != null) current.copy(profiles = remaining).applyProfile(nextActive)
            else current.copy(profiles = remaining)
        }
    }
}
