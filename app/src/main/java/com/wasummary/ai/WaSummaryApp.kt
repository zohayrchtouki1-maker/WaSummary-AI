package com.wasummary.ai

import android.app.Application
import com.wasummary.ai.ai.GeminiApiClient
import com.wasummary.ai.ai.SummaryCoordinator
import com.wasummary.ai.backup.BackupManager
import com.wasummary.ai.data.db.WaSummaryDatabase
import com.wasummary.ai.data.prefs.SecureKeyStore
import com.wasummary.ai.data.prefs.SettingsRepository
import com.wasummary.ai.service.KeepAliveForegroundService
import com.wasummary.ai.util.SummaryNotificationHelper
import com.wasummary.ai.worker.SummaryScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WaSummaryApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: WaSummaryDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var secureKeyStore: SecureKeyStore
        private set
    lateinit var geminiApiClient: GeminiApiClient
        private set
    lateinit var summaryCoordinator: SummaryCoordinator
        private set
    lateinit var backupManager: BackupManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = WaSummaryDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        secureKeyStore = SecureKeyStore(this)
        geminiApiClient = GeminiApiClient()
        summaryCoordinator = SummaryCoordinator(
            context = this,
            database = database,
            settingsRepository = settingsRepository,
            secureKeyStore = secureKeyStore,
            geminiApiClient = geminiApiClient
        )
        backupManager = BackupManager(
            context = this,
            database = database,
            settingsRepository = settingsRepository,
            secureKeyStore = secureKeyStore
        )

        SummaryNotificationHelper.ensureChannels(this)

        appScope.launch {
            val settings = settingsRepository.getSettingsSnapshot()
            SummaryScheduler.syncSchedule(this@WaSummaryApp, settings.intervalHours)
            if (settings.foregroundServiceEnabled) {
                KeepAliveForegroundService.start(this@WaSummaryApp)
            }
        }
    }
}
