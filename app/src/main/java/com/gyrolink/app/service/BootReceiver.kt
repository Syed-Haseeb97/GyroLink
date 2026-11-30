package com.gyrolink.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.gyrolink.app.GyroLinkApp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED &&
            intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val app = context.applicationContext as? GyroLinkApp ?: return
        val autoStart = runBlocking {
            app.settingsRepository.settingsFlow.first().autoStartOnBoot
        }
        if (autoStart) {
            GyroForegroundService.start(context)
        }
    }
}
