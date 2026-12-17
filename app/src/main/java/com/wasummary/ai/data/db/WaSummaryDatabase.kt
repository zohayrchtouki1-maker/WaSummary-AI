package com.wasummary.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CapturedMessageEntity::class,
        SummaryHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class WaSummaryDatabase : RoomDatabase() {

    abstract fun capturedMessageDao(): CapturedMessageDao
    abstract fun summaryHistoryDao(): SummaryHistoryDao

    companion object {
        const val DATABASE_NAME = "wasummary_local.db"

        @Volatile
        private var INSTANCE: WaSummaryDatabase? = null

        fun getInstance(context: Context): WaSummaryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WaSummaryDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
