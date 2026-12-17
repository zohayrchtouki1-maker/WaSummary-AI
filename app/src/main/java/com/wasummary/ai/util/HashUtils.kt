package com.wasummary.ai.util

import java.security.MessageDigest

object HashUtils {

    fun computeMessageHash(
        chatTitle: String,
        senderName: String,
        messageText: String,
        timestampMillis: Long
    ): String {
        val roundedMinute = timestampMillis / 60_000L
        val raw = "${chatTitle.trim()}|${senderName.trim()}|${messageText.trim()}|$roundedMinute"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }
}
