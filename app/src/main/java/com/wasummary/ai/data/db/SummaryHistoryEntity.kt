package com.wasummary.ai.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "summary_history",
    indices = [
        Index(value = ["createdAt"])
    ]
)
data class SummaryHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val summaryText: String,
    val messageCount: Int,
    val createdAt: Long,
    val modelUsed: String
)
