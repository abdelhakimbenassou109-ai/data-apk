package com.example

import com.example.data.telemetry.AnalyticsAggregator
import com.example.data.telemetry.RawTelemetryExtraction
import com.example.model.AppCategory
import com.example.model.AppUsageDetail
import com.example.model.DeviceTelemetrySnapshot
import com.example.model.StandbyBucketLabel
import com.example.model.TimeRangePreset
import com.example.model.UsageEventRecord
import com.example.model.UsageEventType
import com.example.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun formatters_formatDurationsAndBytesAccurately() {
        assertEquals("1h 5m", Formatters.formatDuration(3_900_000L))
        assertEquals("10m 05s", Formatters.formatDurationPrecise(605_000L))
        assertEquals("2.0 MB", Formatters.formatBytes(2L * 1024L * 1024L))
    }

    @Test
    fun analyticsAggregator_computesMetricsAndInsights() {
        val now = 1_765_700_000_000L
        val start = now - 4 * 3600_000L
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
                    launchCount = 4,
                    avgSessionMs = 900_000L,
                    longestSessionMs = 1_500_000L,
                    lastUsedMs = now - 60_000L,
                    standbyBucket = StandbyBucketLabel.ACTIVE,
                    wifiRxBytes = 10_000_000L,
                    wifiTxBytes = 1_000_000L,
                    mobileRxBytes = 500_000L,
                    mobileTxBytes = 100_000L,
                    appSizeBytes = 20_000_000L,
                    dataSizeBytes = 5_000_000L,
                    cacheSizeBytes = 1_000_000L,
                    versionName = "1.0",
                    targetSdk = 36
                )
            ),
            rawEvents = listOf(
                UsageEventRecord(start + 1000L, "android", "Android", UsageEventType.UNLOCKED, 18, ""),
                UsageEventRecord(start + 2000L, "com.example.reader", "Editorial Reader", UsageEventType.APP_RESUMED, 1, "Main"),
                UsageEventRecord(start + 902_000L, "com.example.reader", "Editorial Reader", UsageEventType.APP_PAUSED, 2, "Main")
            ),
            totalWifiBytesFromBuckets = 11_000_000L,
            totalMobileBytesFromBuckets = 600_000L,
            deviceSnapshot = DeviceTelemetrySnapshot(
                deviceModel = "Pixel",
                manufacturer = "Google",
                androidVersion = "16",
                sdkInt = 36,
                batteryPercent = 90,
                isCharging = false,
                batteryTemperatureC = 29.0f,
                isPowerSaveMode = false,
                internalStorageTotalBytes = 128_000_000_000L,
                internalStorageAvailableBytes = 64_000_000_000L,
                extractedAtMs = now,
                hasNetworkStatsAccess = true,
                hasStorageStatsAccess = true,
                screenOnEventCount = 2,
                foregroundServiceEventCount = 1
            )
        )

        val bundle = AnalyticsAggregator().buildReportBundle(raw)
        assertEquals(3_600_000L, bundle.totalScreenTimeMs)
        assertEquals(1, bundle.unlockCount)
        assertEquals(4, bundle.totalLaunches)
        assertEquals(11_600_000L, bundle.totalNetworkBytes)
        assertEquals(26_000_000L, bundle.totalAppStorageBytes)
        assertTrue(bundle.insights.isNotEmpty())
        assertEquals(24, bundle.hourlyActivity.size)
    }
}
