package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArchiveDao {
    @Query("SELECT * FROM usage_snapshots ORDER BY createdAtMs DESC")
    fun getAllSnapshots(): Flow<List<UsageSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: UsageSnapshotEntity): Long

    @Query("DELETE FROM usage_snapshots WHERE id = :id")
    suspend fun deleteSnapshotById(id: Long)

    @Query("SELECT * FROM exported_pdfs ORDER BY createdAtMs DESC")
    fun getAllExportedPdfs(): Flow<List<ExportedPdfEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportedPdf(pdf: ExportedPdfEntity): Long

    @Query("DELETE FROM exported_pdfs WHERE id = :id")
    suspend fun deleteExportedPdfById(id: Long)
}
