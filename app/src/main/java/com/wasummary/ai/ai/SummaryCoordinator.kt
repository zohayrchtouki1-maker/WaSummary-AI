package com.wasummary.ai.ai

import android.content.Context
import com.wasummary.ai.data.db.SummaryHistoryEntity
import com.wasummary.ai.data.db.WaSummaryDatabase
import com.wasummary.ai.data.prefs.SecureKeyStore
import com.wasummary.ai.data.prefs.SettingsRepository
import com.wasummary.ai.util.SummaryNotificationHelper
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed class SummaryOutcome {
    data class Success(val summary: SummaryHistoryEntity) : SummaryOutcome()
    data object NoPendingMessages : SummaryOutcome()
    data class Error(val message: String, val isRetryable: Boolean) : SummaryOutcome()
}

class SummaryCoordinator(
    private val context: Context,
    private val database: WaSummaryDatabase,
    private val settingsRepository: SettingsRepository,
    private val secureKeyStore: SecureKeyStore,
    private val geminiApiClient: GeminiApiClient
) {
    private val runMutex = Mutex()

    suspend fun runSummary(postNotification: Boolean): SummaryOutcome = runMutex.withLock {
        val messageDao = database.capturedMessageDao()
        val summaryDao = database.summaryHistoryDao()

        val pendingMessages = messageDao.getUnsummarizedMessages()
        if (pendingMessages.isEmpty()) {
            return@withLock SummaryOutcome.NoPendingMessages
        }

        val apiKey = secureKeyStore.getApiKey()
        if (apiKey.isBlank()) {
            return@withLock SummaryOutcome.Error(
                message = "يرجى إدخال مفتاح Gemini API في الإعدادات أولاً.",
                isRetryable = false
            )
        }

        val settings = settingsRepository.getSettingsSnapshot()
        val apiResult = geminiApiClient.summarizeMessages(
            apiKey = apiKey,
            modelName = settings.modelName,
            systemPrompt = settings.systemPrompt,
            messages = pendingMessages
        )

        return@withLock when (apiResult) {
            is GeminiApiResult.Failure -> SummaryOutcome.Error(
                message = apiResult.errorMessage,
                isRetryable = apiResult.isRetryable
            )
            is GeminiApiResult.Success -> {
                val now = System.currentTimeMillis()
                val entity = SummaryHistoryEntity(
                    summaryText = apiResult.text,
                    messageCount = pendingMessages.size,
                    createdAt = now,
                    modelUsed = settings.modelName
                )
                val insertedId = summaryDao.insert(entity)
                val saved = entity.copy(id = insertedId)

                val ids = pendingMessages.map { it.id }
                if (settings.autoClearSummarized) {
                    messageDao.deleteByIds(ids)
                } else {
                    messageDao.markAsSummarized(ids)
                }

                if (postNotification) {
                    SummaryNotificationHelper.showSummaryNotification(
                        context = context,
                        summaryId = insertedId,
                        summaryText = saved.summaryText,
                        messageCount = saved.messageCount
                    )
                }

                SummaryOutcome.Success(saved)
            }
        }
    }
}
