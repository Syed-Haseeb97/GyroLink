package com.gyrolink.app

import android.app.Application
import com.gyrolink.app.data.SettingsRepository
import com.gyrolink.app.engine.GyroRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class GyroLinkApp : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)

        appScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                GyroRuntimeState.updateFromSettings(settings)
            }
        }
    }
}
