package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [UsageSnapshotEntity::class, ExportedPdfEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ClearTraceDatabase : RoomDatabase() {
    abstract fun archiveDao(): ArchiveDao

    companion object {
        @Volatile
        private var INSTANCE: ClearTraceDatabase? = null

        fun getInstance(context: Context): ClearTraceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClearTraceDatabase::class.java,
                    "cleartrace_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
