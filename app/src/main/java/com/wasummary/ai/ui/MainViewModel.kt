package com.wasummary.ai.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wasummary.ai.WaSummaryApp
import com.wasummary.ai.ai.GeminiApiResult
import com.wasummary.ai.ai.SummaryOutcome
import com.wasummary.ai.backup.RestoreResult
import com.wasummary.ai.data.db.CapturedMessageEntity
import com.wasummary.ai.data.db.SummaryHistoryEntity
import com.wasummary.ai.data.prefs.AppSettings
import com.wasummary.ai.service.KeepAliveForegroundService
import com.wasummary.ai.util.MessageFormatter
import com.wasummary.ai.util.SystemHealthHelper
import com.wasummary.ai.util.SystemHealthStatus
import com.wasummary.ai.worker.SummaryScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as WaSummaryApp
    private val messageDao = app.database.capturedMessageDao()
    private val summaryDao = app.database.summaryHistoryDao()
    private val settingsRepo = app.settingsRepository
    private val keyStore = app.secureKeyStore
    private val geminiClient = app.geminiApiClient
    private val coordinator = app.summaryCoordinator
    private val backupManager = app.backupManager

    val summaries: StateFlow<List<SummaryHistoryEntity>> = summaryDao.observeAllSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allMessages: StateFlow<List<CapturedMessageEntity>> = messageDao.observeAllMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingMessages: StateFlow<List<CapturedMessageEntity>> = messageDao.observePendingMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val unsummarizedCount: StateFlow<Int> = messageDao.observeUnsummarizedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val totalMessageCount: StateFlow<Int> = messageDao.observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val totalSummaryCount: StateFlow<Int> = summaryDao.observeTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _apiKey = MutableStateFlow(keyStore.getApiKey())
    val apiKey: StateFlow<String> = _apiKey.asStateFlow()

    private val _healthStatus = MutableStateFlow(SystemHealthHelper.getStatus(app))
    val healthStatus: StateFlow<SystemHealthStatus> = _healthStatus.asStateFlow()

    private val _isSummarizing = MutableStateFlow(false)
    val isSummarizing: StateFlow<Boolean> = _isSummarizing.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _isBackupBusy = MutableStateFlow(false)
    val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

    private val _databaseSizeBytes = MutableStateFlow(backupManager.getDatabaseSizeBytes())
    val databaseSizeBytes: StateFlow<Long> = _databaseSizeBytes.asStateFlow()

    private val _restoreResultDialog = MutableStateFlow<RestoreResult?>(null)
    val restoreResultDialog: StateFlow<RestoreResult?> = _restoreResultDialog.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    fun refreshHealthStatus() {
        _healthStatus.value = SystemHealthHelper.getStatus(app)
        _databaseSizeBytes.value = backupManager.getDatabaseSizeBytes()
    }

    fun summarizeNow() {
        if (_isSummarizing.value) return
        viewModelScope.launch {
            _isSummarizing.value = true
            try {
                when (val outcome = coordinator.runSummary(postNotification = false)) {
                    is SummaryOutcome.Success -> {
                        _snackbarEvents.tryEmit(
                            "تم تلخيص ${outcome.summary.messageCount} رسالة بنجاح"
                        )
                        refreshHealthStatus()
                    }
                    SummaryOutcome.NoPendingMessages -> {
                        _snackbarEvents.tryEmit("لا توجد رسائل جديدة غير ملخصة حالياً")
                    }
                    is SummaryOutcome.Error -> {
                        _snackbarEvents.tryEmit(outcome.message)
                    }
                }
            } finally {
                _isSummarizing.value = false
            }
        }
    }

    fun copyAllPendingToClipboard() {
        viewModelScope.launch(Dispatchers.IO) {
            val pending = messageDao.getUnsummarizedMessages()
            if (pending.isEmpty()) {
                _snackbarEvents.tryEmit("لا توجد رسائل معلقة للنسخ")
                return@launch
            }
            val formatted = MessageFormatter.formatForSummary(pending)
            copyTextToClipboard("رسائل واتساب المعلقة", formatted)
            _snackbarEvents.tryEmit("تم نسخ ${pending.size} رسالة إلى الحافظة")
        }
    }

    fun copyText(label: String, text: String) {
        copyTextToClipboard(label, text)
        _snackbarEvents.tryEmit("تم النسخ إلى الحافظة")
    }

    private fun copyTextToClipboard(label: String, text: String) {
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun deleteSummary(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            summaryDao.deleteById(id)
            refreshHealthStatus()
            _snackbarEvents.tryEmit("تم حذف الملخص")
        }
    }

    fun deleteMessage(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            messageDao.deleteById(id)
            refreshHealthStatus()
        }
    }

    fun clearSummarizedMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = messageDao.deleteSummarizedMessages()
            refreshHealthStatus()
            _snackbarEvents.tryEmit("تم مسح $deleted رسالة ملخصة سابقاً")
        }
    }

    fun clearAllMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = messageDao.deleteAllMessages()
            refreshHealthStatus()
            _snackbarEvents.tryEmit("تم مسح جميع الرسائل ($deleted)")
        }
    }

    fun generateBackupFilename(): String = backupManager.generateBackupFilename()

    fun exportBackup(uri: Uri, includeApiKey: Boolean) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val result = backupManager.exportToUri(uri, includeApiKey)
                result.onSuccess { (msgCount, sumCount) ->
                    _snackbarEvents.tryEmit(
                        "تم تصدير النسخة الاحتياطية: $msgCount رسالة و $sumCount ملخص"
                    )
                }.onFailure { err ->
                    _snackbarEvents.tryEmit(
                        err.localizedMessage ?: "فشل تصدير النسخة الاحتياطية"
                    )
                }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun importBackup(uri: Uri) {
        if (_isBackupBusy.value) return
        viewModelScope.launch {
            _isBackupBusy.value = true
            try {
                val result = backupManager.importAndMergeFromUri(uri)
                result.onSuccess { stats ->
                    _apiKey.value = keyStore.getApiKey()
                    _restoreResultDialog.value = stats
                    val updatedSettings = settingsRepo.getSettingsSnapshot()
                    SummaryScheduler.syncSchedule(app, updatedSettings.intervalHours)
                    refreshHealthStatus()
                }.onFailure { err ->
                    _snackbarEvents.tryEmit(
                        err.localizedMessage ?: "فشل استيراد ملف النسخة الاحتياطية"
                    )
                }
            } finally {
                _isBackupBusy.value = false
            }
        }
    }

    fun dismissRestoreDialog() {
        _restoreResultDialog.value = null
    }

    fun saveApiKey(key: String) {
        keyStore.saveApiKey(key)
        _apiKey.value = keyStore.getApiKey()
        _snackbarEvents.tryEmit("تم حفظ مفتاح Gemini API محلياً")
    }

    fun testGeminiConnection(keyInput: String, modelInput: String) {
        if (_isTestingConnection.value) return
        viewModelScope.launch {
            _isTestingConnection.value = true
            try {
                keyStore.saveApiKey(keyInput)
                _apiKey.value = keyStore.getApiKey()
                val cleanModel = modelInput.trim().ifBlank { "gemini-2.5-flash" }
                settingsRepo.updateModelName(cleanModel)

                when (val res = geminiClient.testConnection(keyInput, cleanModel)) {
                    is GeminiApiResult.Success -> {
                        _snackbarEvents.tryEmit("تم الاتصال بـ Gemini بنجاح ($cleanModel)")
                    }
                    is GeminiApiResult.Failure -> {
                        _snackbarEvents.tryEmit(res.errorMessage)
                    }
                }
            } finally {
                _isTestingConnection.value = false
            }
        }
    }

    fun updateModelName(model: String) {
        viewModelScope.launch {
            settingsRepo.updateModelName(model)
            _snackbarEvents.tryEmit("تم تحديث النموذج")
        }
    }

    fun updateIntervalHours(hours: Int) {
        viewModelScope.launch {
            settingsRepo.updateIntervalHours(hours)
            SummaryScheduler.syncSchedule(app, hours)
            val label = if (hours <= 0) "يدوي فقط" else "كل $hours ساعة"
            _snackbarEvents.tryEmit("تم ضبط التلخيص التلقائي: $label")
        }
    }

    fun updateSystemPrompt(prompt: String) {
        viewModelScope.launch {
            settingsRepo.updateSystemPrompt(prompt)
            _snackbarEvents.tryEmit("تم حفظ التوجيه المخصص")
        }
    }

    fun resetSystemPrompt() {
        viewModelScope.launch {
            settingsRepo.resetSystemPrompt()
            _snackbarEvents.tryEmit("تمت استعادة التوجيه الافتراضي")
        }
    }

    fun toggleDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateDarkMode(enabled)
        }
    }

    fun toggleForegroundService(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateForegroundServiceEnabled(enabled)
            if (enabled) {
                KeepAliveForegroundService.start(app)
                _snackbarEvents.tryEmit("تم تفعيل الحماية في الخلفية")
            } else {
                KeepAliveForegroundService.stop(app)
                _snackbarEvents.tryEmit("تم إيقاف إشعار الخلفية")
            }
        }
    }

    fun toggleAutoClearSummarized(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateAutoClearSummarized(enabled)
        }
    }

    fun addBlacklistChat(chatTitle: String) {
        viewModelScope.launch {
            settingsRepo.addBlacklistChat(chatTitle)
        }
    }

    fun removeBlacklistChat(chatTitle: String) {
        viewModelScope.launch {
            settingsRepo.removeBlacklistChat(chatTitle)
        }
    }
}
