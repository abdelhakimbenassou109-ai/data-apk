package com.example.data.local

import com.example.model.ArchivedAppSummary
import com.example.model.ArchivedCategorySummary
import com.example.model.ArchivedInsightSummary
import com.example.model.ArchivedSnapshotSummary
import com.example.model.UsageReportBundle
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import java.io.File

class ArchiveRepository(private val archiveDao: ArchiveDao) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val summaryAdapter = moshi.adapter(ArchivedSnapshotSummary::class.java)

    val allSnapshots: Flow<List<UsageSnapshotEntity>> = archiveDao.getAllSnapshots()
    val allExportedPdfs: Flow<List<ExportedPdfEntity>> = archiveDao.getAllExportedPdfs()

    suspend fun saveSnapshot(bundle: UsageReportBundle): Long {
        val topApp = bundle.appUsages.firstOrNull()
        val summary = ArchivedSnapshotSummary(
            rangeLabel = bundle.rangeLabel,
            dailyAverageMs = bundle.dailyAverageScreenTimeMs,
            focusScore = bundle.focusScore,
            peakHour = bundle.peakHour,
            longestSessionMs = bundle.longestSessionMs,
            longestSessionApp = bundle.longestSessionAppName,
            topApps = bundle.appUsages.take(12).map { app ->
                ArchivedAppSummary(
                    appName = app.appName,
                    packageName = app.packageName,
                    categoryName = app.category.displayName,
                    screenTimeMs = app.screenTimeMs,
                    launches = app.launchCount,
                    networkBytes = app.totalNetworkBytes,
                    storageBytes = app.totalStorageBytes
                )
            },
            topCategories = bundle.categoryBreakdowns.take(8).map { cat ->
                ArchivedCategorySummary(
                    categoryName = cat.category.displayName,
                    screenTimeMs = cat.totalScreenTimeMs,
                    sharePercent = cat.sharePercent
                )
            },
            insights = bundle.insights.map { insight ->
                ArchivedInsightSummary(
                    title = insight.title,
                    metric = insight.headlineMetric,
                    description = insight.description
                )
            }
        )

        val entity = UsageSnapshotEntity(
            createdAtMs = System.currentTimeMillis(),
            rangeLabel = bundle.rangeLabel,
            startMillis = bundle.startMillis,
            endMillis = bundle.endMillis,
            totalScreenTimeMs = bundle.totalScreenTimeMs,
            unlockCount = bundle.unlockCount,
            totalLaunches = bundle.totalLaunches,
            totalWifiBytes = bundle.totalWifiBytes,
            totalMobileBytes = bundle.totalMobileBytes,
            totalStorageBytes = bundle.totalAppStorageBytes,
            appCount = bundle.appUsages.size,
            eventCount = bundle.rawEvents.size,
            focusScore = bundle.focusScore,
            topAppName = topApp?.appName ?: "None",
            topAppTimeMs = topApp?.screenTimeMs ?: 0L,
            summaryJson = summaryAdapter.toJson(summary)
        )
        return archiveDao.insertSnapshot(entity)
    }

    fun parseSnapshotSummary(json: String): ArchivedSnapshotSummary? {
        return runCatching { summaryAdapter.fromJson(json) }.getOrNull()
    }

    suspend fun deleteSnapshot(id: Long) {
        archiveDao.deleteSnapshotById(id)
    }

    suspend fun saveExportedPdfRecord(
        fileName: String,
        rangeLabel: String,
        pageCount: Int,
        fileSizeBytes: Long,
        internalFilePath: String,
        bundle: UsageReportBundle
    ): Long {
        return archiveDao.insertExportedPdf(
            ExportedPdfEntity(
                createdAtMs = System.currentTimeMillis(),
                fileName = fileName,
                rangeLabel = rangeLabel,
                pageCount = pageCount,
                fileSizeBytes = fileSizeBytes,
                internalFilePath = internalFilePath,
                totalScreenTimeMs = bundle.totalScreenTimeMs,
                appCount = bundle.appUsages.size,
                eventCount = bundle.rawEvents.size
            )
        )
    }

    suspend fun deleteExportedPdf(entity: ExportedPdfEntity) {
        runCatching { File(entity.internalFilePath).delete() }
        archiveDao.deleteExportedPdfById(entity.id)
    }
}
