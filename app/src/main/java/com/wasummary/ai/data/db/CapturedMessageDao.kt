package com.wasummary.ai.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface CapturedMessageDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: CapturedMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(messages: List<CapturedMessageEntity>): List<Long>

    @Query("SELECT EXISTS(SELECT 1 FROM captured_messages WHERE hash = :hash)")
    suspend fun existsByHash(hash: String): Boolean

    @Query("SELECT * FROM captured_messages WHERE isSummarized = 0 ORDER BY timestamp ASC")
    suspend fun getUnsummarizedMessages(): List<CapturedMessageEntity>

    @Query("SELECT COUNT(*) FROM captured_messages WHERE isSummarized = 0")
    fun observeUnsummarizedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM captured_messages")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT * FROM captured_messages ORDER BY timestamp DESC")
    fun observeAllMessages(): Flow<List<CapturedMessageEntity>>

    @Query("SELECT * FROM captured_messages WHERE isSummarized = 0 ORDER BY timestamp DESC")
    fun observePendingMessages(): Flow<List<CapturedMessageEntity>>

    @Query("SELECT * FROM captured_messages ORDER BY timestamp ASC")
    suspend fun getAllMessagesSnapshot(): List<CapturedMessageEntity>

    @Query("UPDATE captured_messages SET isSummarized = 1 WHERE id IN (:ids)")
    suspend fun markAsSummarizedChunk(ids: List<Long>)

    @Transaction
    suspend fun markAsSummarized(ids: List<Long>) {
        ids.chunked(500).forEach { chunk ->
            markAsSummarizedChunk(chunk)
        }
    }

    @Query("DELETE FROM captured_messages WHERE id IN (:ids)")
    suspend fun deleteByIdsChunk(ids: List<Long>)

    @Transaction
    suspend fun deleteByIds(ids: List<Long>) {
        ids.chunked(500).forEach { chunk ->
            deleteByIdsChunk(chunk)
        }
    }

    @Query("DELETE FROM captured_messages WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM captured_messages WHERE isSummarized = 1")
    suspend fun deleteSummarizedMessages(): Int

    @Query("DELETE FROM captured_messages")
    suspend fun deleteAllMessages(): Int
}
