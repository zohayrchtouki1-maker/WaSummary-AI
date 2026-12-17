package com.wasummary.ai.backup

import android.content.Context
import android.net.Uri
import com.google.gson.GsonBuilder
import com.wasummary.ai.data.db.CapturedMessageEntity
import com.wasummary.ai.data.db.SummaryHistoryEntity
import com.wasummary.ai.data.db.WaSummaryDatabase
import com.wasummary.ai.data.prefs.SecureKeyStore
import com.wasummary.ai.data.prefs.SettingsRepository
import com.wasummary.ai.util.HashUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupPayload(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val messages: List<BackupMessage> = emptyList(),
    val summaries: List<BackupSummary> = emptyList(),
    val settings: BackupSettings? = null,
    val apiKey: String? = null
)

data class BackupMessage(
    val hash: String? = null,
    val chatTitle: String = "",
    val senderName: String = "",
    val messageText: String = "",
    val isGroup: Boolean = false,
    val timestamp: Long = 0L,
    val isSummarized: Boolean = false
)

data class BackupSummary(
    val summaryText: String = "",
    val messageCount: Int = 0,
    val createdAt: Long = 0L,
    val modelUsed: String = ""
)

data class BackupSettings(
    val modelName: String? = null,
    val intervalHours: Int? = null,
    val systemPrompt: String? = null,
    val isDarkMode: Boolean? = null,
    val foregroundServiceEnabled: Boolean? = null,
    val autoClearSummarized: Boolean? = null,
    val chatBlacklist: List<String>? = null
)

data class RestoreResult(
    val addedMessages: Int,
    val addedSummaries: Int,
    val skippedMessages: Int,
    val skippedSummaries: Int
)

class BackupManager(
    private val context: Context,
    private val database: WaSummaryDatabase,
    private val settingsRepository: SettingsRepository,
    private val secureKeyStore: SecureKeyStore
) {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun generateBackupFilename(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US)
        return "WaSummary_Backup_${formatter.format(Date())}.json"
    }

    suspend fun exportToUri(uri: Uri, includeApiKey: Boolean): Result<Pair<Int, Int>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val messages = database.capturedMessageDao().getAllMessagesSnapshot()
                val summaries = database.summaryHistoryDao().getAllSummariesSnapshot()
                val settings = settingsRepository.getSettingsSnapshot()

                val payload = BackupPayload(
                    version = 1,
                    exportedAt = System.currentTimeMillis(),
                    messages = messages.map {
                        BackupMessage(
                            hash = it.hash,
                            chatTitle = it.chatTitle,
                            senderName = it.senderName,
                            messageText = it.messageText,
                            isGroup = it.isGroup,
                            timestamp = it.timestamp,
                            isSummarized = it.isSummarized
                        )
                    },
                    summaries = summaries.map {
                        BackupSummary(
                            summaryText = it.summaryText,
                            messageCount = it.messageCount,
                            createdAt = it.createdAt,
                            modelUsed = it.modelUsed
                        )
                    },
                    settings = BackupSettings(
                        modelName = settings.modelName,
                        intervalHours = settings.intervalHours,
                        systemPrompt = settings.systemPrompt,
                        isDarkMode = settings.isDarkMode,
                        foregroundServiceEnabled = settings.foregroundServiceEnabled,
                        autoClearSummarized = settings.autoClearSummarized,
                        chatBlacklist = settings.chatBlacklist.toList()
                    ),
                    apiKey = if (includeApiKey) {
                        secureKeyStore.getApiKey().takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                )

                val json = gson.toJson(payload)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                } ?: throw IllegalStateException("تعذر فتح ملف التصدير للكتابة.")

                messages.size to summaries.size
            }
        }

    suspend fun importAndMergeFromUri(uri: Uri): Result<RestoreResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawJson = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.bufferedReader(Charsets.UTF_8).readText()
                } ?: throw IllegalStateException("تعذر قراءة ملف النسخة الاحتياطية.")

                val payload = gson.fromJson(rawJson, BackupPayload::class.java)
                    ?: throw IllegalArgumentException("ملف JSON غير صالح.")

                val messageDao = database.capturedMessageDao()
                val summaryDao = database.summaryHistoryDao()

                var addedMessages = 0
                var skippedMessages = 0
                for (item in payload.messages) {
                    if (item.messageText.isBlank()) {
                        skippedMessages++
                        continue
                    }
                    val computedHash = item.hash?.takeIf { it.isNotBlank() }
                        ?: HashUtils.computeMessageHash(
                            chatTitle = item.chatTitle,
                            senderName = item.senderName,
                            messageText = item.messageText,
                            timestampMillis = item.timestamp
                        )
                    val rowId = messageDao.insertIgnore(
                        CapturedMessageEntity(
                            hash = computedHash,
                            chatTitle = item.chatTitle,
                            senderName = item.senderName,
                            messageText = item.messageText,
                            isGroup = item.isGroup,
                            timestamp = item.timestamp,
                            isSummarized = item.isSummarized
                        )
                    )
                    if (rowId != -1L) {
                        addedMessages++
                    } else {
                        skippedMessages++
                    }
                }

                var addedSummaries = 0
                var skippedSummaries = 0
                for (summary in payload.summaries) {
                    if (summary.summaryText.isBlank()) {
                        skippedSummaries++
                        continue
                    }
                    val exists = summaryDao.existsByCreatedAtAndCount(
                        createdAt = summary.createdAt,
                        messageCount = summary.messageCount
                    )
                    if (!exists) {
                        summaryDao.insert(
                            SummaryHistoryEntity(
                                summaryText = summary.summaryText,
                                messageCount = summary.messageCount,
                                createdAt = summary.createdAt,
                                modelUsed = summary.modelUsed.ifBlank { SettingsRepository.DEFAULT_MODEL_NAME }
                            )
                        )
                        addedSummaries++
                    } else {
                        skippedSummaries++
                    }
                }

                payload.settings?.let { s ->
                    settingsRepository.mergeSettingsFromBackup(
                        modelName = s.modelName,
                        intervalHours = s.intervalHours,
                        systemPrompt = s.systemPrompt,
                        isDarkMode = s.isDarkMode,
                        foregroundServiceEnabled = s.foregroundServiceEnabled,
                        autoClearSummarized = s.autoClearSummarized,
                        chatBlacklist = s.chatBlacklist?.toSet()
                    )
                }

                val importedKey = payload.apiKey?.trim()
                if (!importedKey.isNullOrBlank() && !secureKeyStore.hasApiKey()) {
                    secureKeyStore.saveApiKey(importedKey)
                }

                RestoreResult(
                    addedMessages = addedMessages,
                    addedSummaries = addedSummaries,
                    skippedMessages = skippedMessages,
                    skippedSummaries = skippedSummaries
                )
            }
        }

    fun getDatabaseSizeBytes(): Long {
        val dbFile = context.getDatabasePath(WaSummaryDatabase.DATABASE_NAME)
        val walFile = context.getDatabasePath("${WaSummaryDatabase.DATABASE_NAME}-wal")
        val shmFile = context.getDatabasePath("${WaSummaryDatabase.DATABASE_NAME}-shm")
        return listOf(dbFile, walFile, shmFile).sumOf { file ->
            if (file.exists()) file.length() else 0L
        }
    }
}
