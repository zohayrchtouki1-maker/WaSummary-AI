package com.wasummary.ai.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wasummary.ai.data.prefs.SettingsRepository
import com.wasummary.ai.worker.SummaryScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsRepository(appContext).getSettingsSnapshot()
                if (settings.foregroundServiceEnabled) {
                    KeepAliveForegroundService.start(appContext)
                }
                SummaryScheduler.syncSchedule(appContext, settings.intervalHours)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
