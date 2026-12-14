package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.PdfReportGenerator
import com.example.data.telemetry.AnalyticsAggregator
import com.example.data.telemetry.RawTelemetryExtraction
import com.example.model.AppCategory
import com.example.model.AppUsageDetail
import com.example.model.DeviceTelemetrySnapshot
import com.example.model.PdfSectionConfig
import com.example.model.StandbyBucketLabel
import com.example.model.TimeRangePreset
import com.example.model.UsageEventRecord
import com.example.model.UsageEventType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app_name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ClearTrace", appName)
    }

    @Test
    fun `aggregator and pdf generator produce valid multi-page dossier`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val now = System.currentTimeMillis()
        val start = now - 6 * 3600_000L

        val raw = RawTelemetryExtraction(
            startMillis = start,
            endMillis = now,
            rangePreset = TimeRangePreset.TODAY,
            rangeLabel = "Today",
            appUsages = listOf(
                AppUsageDetail(
                    packageName = "com.example.reader",
                    appName = "Editorial Reader",
                    category = AppCategory.NEWS_READING,
                    isSystemApp = false,
                    screenTimeMs = 3_600_000L,
                    visibleTimeMs = 3_600_000L,
                    foregroundServiceMs = 120_000L,
                    launchCount = 6,
                    avgSessionMs = 600_000L,
                    longestSessionMs = 1_500_000L,
                    lastUsedMs = now - 60_000L,
                    standbyBucket = StandbyBucketLabel.ACTIVE,
                    wifiRxBytes = 25_000_000L,
                    wifiTxBytes = 2_000_000L,
                    mobileRxBytes = 1_500_000L,
                    mobileTxBytes = 250_000L,
                    appSizeBytes = 42_000_000L,
                    dataSizeBytes = 12_000_000L,
                    cacheSizeBytes = 4_000_000L,
                    versionName = "2.1.0",
                    targetSdk = 36
                )
            ),
            rawEvents = listOf(
                UsageEventRecord(
                    timestampMs = start + 1000L,
                    packageName = "android",
                    appName = "Android System",
                    eventType = UsageEventType.UNLOCKED,
                    rawEventType = 18,
                    className = ""
                ),
                UsageEventRecord(
                    timestampMs = start + 2000L,
                    packageName = "com.example.reader",
                    appName = "Editorial Reader",
                    eventType = UsageEventType.APP_RESUMED,
                    rawEventType = 1,
                    className = "com.example.reader.MainActivity"
                ),
                UsageEventRecord(
                    timestampMs = start + 602_000L,
                    packageName = "com.example.reader",
                    appName = "Editorial Reader",
                    eventType = UsageEventType.APP_PAUSED,
                    rawEventType = 2,
                    className = "com.example.reader.MainActivity"
                )
            ),
            totalWifiBytesFromBuckets = 27_000_000L,
            totalMobileBytesFromBuckets = 1_750_000L,
            deviceSnapshot = DeviceTelemetrySnapshot(
                deviceModel = "Pixel",
                manufacturer = "Google",
                androidVersion = "16",
                sdkInt = 36,
                batteryPercent = 84,
                isCharging = false,
                batteryTemperatureC = 30.2f,
                isPowerSaveMode = false,
                internalStorageTotalBytes = 128_000_000_000L,
                internalStorageAvailableBytes = 64_000_000_000L,
                extractedAtMs = now,
                hasNetworkStatsAccess = true,
                hasStorageStatsAccess = true,
                screenOnEventCount = 3,
                foregroundServiceEventCount = 2
            )
        )

        val bundle = AnalyticsAggregator().buildReportBundle(raw)
        assertEquals(3_600_000L, bundle.totalScreenTimeMs)
        assertEquals(1, bundle.unlockCount)
        assertTrue(bundle.insights.isNotEmpty())

        val pdfResult = PdfReportGenerator(context).generateReportPdf(bundle, PdfSectionConfig())
        assertTrue(pdfResult.file.exists())
        assertTrue(pdfResult.pageCount >= 4)
        assertTrue(pdfResult.fileSizeBytes > 1000L)
    }
}
