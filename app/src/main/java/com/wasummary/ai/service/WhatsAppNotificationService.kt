package com.wasummary.ai.service

import android.app.Notification
import android.content.ComponentName
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.wasummary.ai.data.db.CapturedMessageEntity
import com.wasummary.ai.data.db.WaSummaryDatabase
import com.wasummary.ai.data.prefs.SettingsRepository
import com.wasummary.ai.util.HashUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class WhatsAppNotificationService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var database: WaSummaryDatabase
    private lateinit var settingsRepository: SettingsRepository

    @Volatile
    private var blacklistedChatsLower: Set<String> = emptySet()

    override fun onCreate() {
        super.onCreate()
        database = WaSummaryDatabase.getInstance(applicationContext)
        settingsRepository = SettingsRepository(applicationContext)

        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                blacklistedChatsLower = settings.chatBlacklist
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .toSet()
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        runCatching {
            requestRebind(ComponentName(this, WhatsAppNotificationService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName !in WHATSAPP_PACKAGES) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extracted = extractMessages(notification, sbn.postTime)
        if (extracted.isEmpty()) return

        serviceScope.launch {
            val dao = database.capturedMessageDao()
            val blacklist = blacklistedChatsLower
            for (item in extracted) {
                if (item.chatTitle.lowercase() in blacklist) continue
                if (isGarbageContent(item.messageText, item.chatTitle)) continue

                val hash = HashUtils.computeMessageHash(
                    chatTitle = item.chatTitle,
                    senderName = item.senderName,
                    messageText = item.messageText,
                    timestampMillis = item.timestamp
                )

                if (!dao.existsByHash(hash)) {
                    dao.insertIgnore(
                        CapturedMessageEntity(
                            hash = hash,
                            chatTitle = item.chatTitle,
                            senderName = item.senderName,
                            messageText = item.messageText,
                            isGroup = item.isGroup,
                            timestamp = item.timestamp,
                            isSummarized = false
                        )
                    )
                }
            }
        }
    }

    private fun extractMessages(
        notification: Notification,
        postTime: Long
    ): List<ExtractedMessage> {
        val extras = notification.extras ?: Bundle.EMPTY
        val messagingStyle = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(notification)

        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val conversationTitle = messagingStyle.conversationTitle?.toString()?.trim()
            val userDisplayName = messagingStyle.user.name?.toString()?.trim()
            val isGroupConversation = messagingStyle.isGroupConversation ||
                !conversationTitle.isNullOrBlank()

            val results = mutableListOf<ExtractedMessage>()
            for (msg in messagingStyle.messages) {
                val rawText = msg.text?.toString()?.trim().orEmpty()
                val mediaLabel = mapMimeTypeToPlaceholder(msg.dataMimeType)
                val finalMessageText = when {
                    rawText.isNotBlank() && mediaLabel != null && !rawText.contains(mediaLabel) ->
                        "$mediaLabel $rawText"
                    rawText.isNotBlank() -> rawText
                    mediaLabel != null -> mediaLabel
                    else -> ""
                }
                if (finalMessageText.isBlank()) continue

                val sender = msg.person?.name?.toString()?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: conversationTitle?.takeIf { it.isNotBlank() }
                    ?: extractTitleFallback(extras)
                    ?: continue

                if (userDisplayName != null && sender == userDisplayName &&
                    finalMessageText.isBlank()
                ) {
                    continue
                }

                val chatTitle = cleanChatTitle(
                    conversationTitle?.takeIf { it.isNotBlank() }
                        ?: extractTitleFallback(extras)
                        ?: sender
                )

                val timestamp = if (msg.timestamp > 0L) msg.timestamp else postTime

                results.add(
                    ExtractedMessage(
                        chatTitle = chatTitle,
                        senderName = cleanSenderName(sender),
                        messageText = finalMessageText,
                        isGroup = isGroupConversation && chatTitle != sender,
                        timestamp = timestamp
                    )
                )
            }
            if (results.isNotEmpty()) {
                return results
            }
        }

        // Fallback when MessagingStyle is absent: prioritize BIG_TEXT and TEXT_LINES
        val title = cleanChatTitle(extractTitleFallback(extras) ?: return emptyList())
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim() }
            ?.filter { it.isNotBlank() }
        val plainText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()

        val rawLines: List<String> = when {
            !bigText.isNullOrBlank() -> listOf(bigText)
            !textLines.isNullOrEmpty() -> textLines
            !plainText.isNullOrBlank() -> listOf(plainText)
            else -> emptyList()
        }

        if (rawLines.isEmpty()) return emptyList()

        val fallbackResults = mutableListOf<ExtractedMessage>()
        val isConversation = !extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            .isNullOrBlank()

        for (line in rawLines) {
            if (isGarbageContent(line, title)) continue
            val colonIdx = line.indexOf(": ")
            if (colonIdx in 1..40 && isConversation) {
                val sender = line.substring(0, colonIdx).trim()
                val body = line.substring(colonIdx + 2).trim()
                if (body.isNotBlank()) {
                    fallbackResults.add(
                        ExtractedMessage(
                            chatTitle = title,
                            senderName = cleanSenderName(sender),
                            messageText = body,
                            isGroup = true,
                            timestamp = postTime
                        )
                    )
                    continue
                }
            }

            fallbackResults.add(
                ExtractedMessage(
                    chatTitle = title,
                    senderName = title,
                    messageText = line,
                    isGroup = isConversation,
                    timestamp = postTime
                )
            )
        }

        return fallbackResults
    }

    private fun extractTitleFallback(extras: Bundle): String? {
        return extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
    }

    private fun cleanChatTitle(rawTitle: String): String {
        return rawTitle
            .replace(COUNT_SUFFIX_REGEX, "")
            .trim()
            .ifBlank { rawTitle.trim() }
    }

    private fun cleanSenderName(rawSender: String): String {
        return rawSender
            .replace(COUNT_SUFFIX_REGEX, "")
            .trim()
            .ifBlank { rawSender.trim() }
    }

    private fun mapMimeTypeToPlaceholder(mimeType: String?): String? {
        val mime = mimeType?.lowercase()?.trim() ?: return null
        return when {
            mime.startsWith("audio/") -> "🎤 Voice message"
            mime.startsWith("image/") -> "📷 Photo"
            mime.startsWith("video/") -> "🎥 Video"
            mime.startsWith("application/") || mime.startsWith("text/") -> "📄 Document"
            else -> null
        }
    }

    private fun isGarbageContent(text: String, title: String): Boolean {
        val normalized = text.trim().lowercase()
        val normalizedTitle = title.trim().lowercase()
        if (normalized.isBlank()) return true

        if (GARBAGE_EXACT_OR_CONTAINS.any { normalized.contains(it) || normalizedTitle.contains(it) }) {
            return true
        }
        if (SUMMARY_COUNT_ONLY_REGEX.matches(normalized)) {
            return true
        }
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    private data class ExtractedMessage(
        val chatTitle: String,
        val senderName: String,
        val messageText: String,
        val isGroup: Boolean,
        val timestamp: Long
    )

    companion object {
        private val WHATSAPP_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b"
        )

        private val COUNT_SUFFIX_REGEX =
            Regex("""\s*\(\d+\s+(?:messages?|new messages?|رسائل|رسالة)\)\s*$""", RegexOption.IGNORE_CASE)

        private val SUMMARY_COUNT_ONLY_REGEX = Regex(
            """^\d+\s+(?:new\s+)?(?:messages?|messages?\s+from\s+\d+\s+chats?|رسائل(?:\s+جديدة)?|رسالة(?:\s+جديدة)?)$""",
            RegexOption.IGNORE_CASE
        )

        private val GARBAGE_EXACT_OR_CONTAINS = listOf(
            "checking for new messages",
            "whatsapp web is currently active",
            "linked devices",
            "backup in progress",
            "backing up messages",
            "restoring media",
            "ongoing voice call",
            "ongoing video call",
            "incoming voice call",
            "incoming video call",
            "calling…",
            "ringing…",
            "missed voice call",
            "this message was deleted",
            "you deleted this message",
            "جاري البحث عن رسائل جديدة",
            "يتم التحقق من وجود رسائل جديدة",
            "واتساب ويب نشط حالياً",
            "جاري النسخ الاحتياطي",
            "مكالمة صوتية جارية",
            "مكالمة فيديو جارية",
            "مكالمة واردة",
            "تم حذف هذه الرسالة"
        )
    }
}
