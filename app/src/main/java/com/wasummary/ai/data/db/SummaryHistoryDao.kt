package com.wasummary.ai.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SummaryHistoryDao {

    @Insert
    suspend fun insert(summary: SummaryHistoryEntity): Long

    @Query("SELECT * FROM summary_history ORDER BY createdAt DESC")
    fun observeAllSummaries(): Flow<List<SummaryHistoryEntity>>

    @Query("SELECT * FROM summary_history ORDER BY createdAt DESC")
    suspend fun getAllSummariesSnapshot(): List<SummaryHistoryEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM summary_history WHERE createdAt = :createdAt AND messageCount = :messageCount)")
    suspend fun existsByCreatedAtAndCount(createdAt: Long, messageCount: Int): Boolean

    @Query("SELECT COUNT(*) FROM summary_history")
    fun observeTotalCount(): Flow<Int>

    @Query("DELETE FROM summary_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM summary_history")
    suspend fun deleteAll()
}
