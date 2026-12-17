package com.wasummary.ai.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "captured_messages",
    indices = [
        Index(value = ["hash"], unique = true),
        Index(value = ["isSummarized"]),
        Index(value = ["timestamp"])
    ]
)
data class CapturedMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val hash: String,
    val chatTitle: String,
    val senderName: String,
    val messageText: String,
    val isGroup: Boolean,
    val timestamp: Long,
    val isSummarized: Boolean = false
)
