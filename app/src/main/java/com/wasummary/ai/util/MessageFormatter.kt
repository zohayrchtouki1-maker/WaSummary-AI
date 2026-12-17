package com.wasummary.ai.util

import com.wasummary.ai.data.db.CapturedMessageEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object MessageFormatter {

    fun formatForSummary(messages: List<CapturedMessageEntity>): String {
        if (messages.isEmpty()) return ""
        val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
        val grouped = messages
            .sortedBy { it.timestamp }
            .groupBy { it.chatTitle }

        return buildString {
            grouped.entries.forEachIndexed { index, (chatTitle, chatMessages) ->
                if (index > 0) append("\n\n")
                val groupTag = if (chatMessages.any { it.isGroup }) " [مجموعة]" else " [خاص]"
                append("=== ").append(chatTitle).append(groupTag).append(" ===\n")
                chatMessages.forEach { msg ->
                    val timeStr = timeFormat.format(Date(msg.timestamp))
                    append("[")
                        .append(timeStr)
                        .append("] ")
                        .append(msg.senderName)
                        .append(": ")
                        .append(msg.messageText)
                        .append('\n')
                }
            }
        }.trim()
    }

    fun formatTimestamp(timestampMillis: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return format.format(Date(timestampMillis))
    }

    fun formatTimeOnly(timestampMillis: Long): String {
        val format = SimpleDateFormat("HH:mm", Locale.US)
        return format.format(Date(timestampMillis))
    }

    fun formatBytesReadable(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
