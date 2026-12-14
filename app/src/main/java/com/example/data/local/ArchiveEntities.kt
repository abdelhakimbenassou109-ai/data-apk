package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "usage_snapshots")
data class UsageSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMs: Long,
    val rangeLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val totalScreenTimeMs: Long,
    val unlockCount: Int,
    val totalLaunches: Int,
    val totalWifiBytes: Long,
    val totalMobileBytes: Long,
    val totalStorageBytes: Long,
    val appCount: Int,
    val eventCount: Int,
    val focusScore: Int,
    val topAppName: String,
    val topAppTimeMs: Long,
    val summaryJson: String
)

@Entity(tableName = "exported_pdfs")
data class ExportedPdfEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAtMs: Long,
    val fileName: String,
    val rangeLabel: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val internalFilePath: String,
    val totalScreenTimeMs: Long,
    val appCount: Int,
    val eventCount: Int
)
