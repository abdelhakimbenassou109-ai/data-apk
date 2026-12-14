package com.example.model

import com.squareup.moshi.JsonClass

enum class TimeRangePreset(val label: String) {
    TODAY("Today"),
    LAST_7_DAYS("7 Days"),
    LAST_30_DAYS("30 Days"),
    CUSTOM("Custom")
}

enum class AppCategory(val displayName: String) {
    SOCIAL("Social"),
    COMMUNICATION("Communication"),
    PRODUCTIVITY("Productivity"),
    ENTERTAINMENT("Video & Media"),
    GAMES("Games"),
    AUDIO("Audio & Music"),
    NEWS_READING("News & Reading"),
    MAPS_TRAVEL("Maps & Navigation"),
    PHOTO_VIDEO("Photo & Creativity"),
    SYSTEM_OTHER("System & Utilities")
}

enum class StandbyBucketLabel(val displayName: String) {
    ACTIVE("Active"),
    WORKING_SET("Working Set"),
    FREQUENT("Frequent"),
    RARE("Rare"),
    RESTRICTED("Restricted"),
    EXEMPTED("Exempted"),
    UNKNOWN("Unknown")
}

enum class UsageEventType(val label: String, val isSessionBoundary: Boolean = false) {
    APP_RESUMED("App Resumed", true),
    APP_PAUSED("App Paused", true),
    APP_STOPPED("App Stopped", true),
    SCREEN_ON("Screen Interactive"),
    SCREEN_OFF("Screen Off"),
    UNLOCKED("Device Unlocked"),
    KEYGUARD_SHOWN("Lockscreen Shown"),
    USER_INTERACTION("User Interaction"),
    FOREGROUND_SERVICE_START("Service Started"),
    FOREGROUND_SERVICE_STOP("Service Stopped"),
    STANDBY_BUCKET_CHANGE("Standby Bucket Changed"),
    DEVICE_STARTUP("Device Startup"),
    DEVICE_SHUTDOWN("Device Shutdown"),
    SHORTCUT_INVOCATION("Shortcut Invoked"),
    OTHER("System Event")
}

enum class InsightTone {
    POSITIVE,
    NEUTRAL,
    ATTENTION
}

enum class ThemeModePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class AppUsageDetail(
    val packageName: String,
    val appName: String,
    val category: AppCategory,
    val isSystemApp: Boolean,
    val screenTimeMs: Long,
    val visibleTimeMs: Long,
    val foregroundServiceMs: Long,
    val launchCount: Int,
    val avgSessionMs: Long,
    val longestSessionMs: Long,
    val lastUsedMs: Long,
    val standbyBucket: StandbyBucketLabel,
    val wifiRxBytes: Long,
    val wifiTxBytes: Long,
    val mobileRxBytes: Long,
    val mobileTxBytes: Long,
    val appSizeBytes: Long,
    val dataSizeBytes: Long,
    val cacheSizeBytes: Long,
    val versionName: String,
    val targetSdk: Int
) {
    val totalWifiBytes: Long get() = wifiRxBytes + wifiTxBytes
    val totalMobileBytes: Long get() = mobileRxBytes + mobileTxBytes
    val totalNetworkBytes: Long get() = totalWifiBytes + totalMobileBytes
    val totalStorageBytes: Long get() = appSizeBytes + dataSizeBytes + cacheSizeBytes
}

data class UsageEventRecord(
    val timestampMs: Long,
    val packageName: String,
    val appName: String,
    val eventType: UsageEventType,
    val rawEventType: Int,
    val className: String
)

data class HourlyActivityPoint(
    val hourOfDay: Int,
    val screenTimeMs: Long,
    val unlocks: Int,
    val launches: Int
)

data class DailyUsagePoint(
    val dayStartMs: Long,
    val label: String,
    val screenTimeMs: Long,
    val unlocks: Int,
    val launches: Int
)

data class CategoryBreakdown(
    val category: AppCategory,
    val totalScreenTimeMs: Long,
    val sharePercent: Float,
    val appCount: Int,
    val totalNetworkBytes: Long
)

data class BehavioralInsight(
    val id: String,
    val title: String,
    val headlineMetric: String,
    val description: String,
    val tone: InsightTone
)

data class DeviceTelemetrySnapshot(
    val deviceModel: String,
    val manufacturer: String,
    val androidVersion: String,
    val sdkInt: Int,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTemperatureC: Float,
    val isPowerSaveMode: Boolean,
    val internalStorageTotalBytes: Long,
    val internalStorageAvailableBytes: Long,
    val extractedAtMs: Long,
    val hasNetworkStatsAccess: Boolean,
    val hasStorageStatsAccess: Boolean,
    val screenOnEventCount: Int,
    val foregroundServiceEventCount: Int
)

data class UsageReportBundle(
    val startMillis: Long,
    val endMillis: Long,
    val rangePreset: TimeRangePreset,
    val rangeLabel: String,
    val totalScreenTimeMs: Long,
    val totalVisibleTimeMs: Long,
    val totalForegroundServiceMs: Long,
    val dailyAverageScreenTimeMs: Long,
    val unlockCount: Int,
    val screenOnCount: Int,
    val totalLaunches: Int,
    val avgSessionMs: Long,
    val longestSessionMs: Long,
    val longestSessionAppName: String,
    val peakHour: Int,
    val focusScore: Int,
    val totalWifiBytes: Long,
    val totalMobileBytes: Long,
    val totalAppStorageBytes: Long,
    val hourlyActivity: List<HourlyActivityPoint>,
    val dailyUsage: List<DailyUsagePoint>,
    val categoryBreakdowns: List<CategoryBreakdown>,
    val insights: List<BehavioralInsight>,
    val appUsages: List<AppUsageDetail>,
    val rawEvents: List<UsageEventRecord>,
    val deviceSnapshot: DeviceTelemetrySnapshot
) {
    val totalNetworkBytes: Long get() = totalWifiBytes + totalMobileBytes
}

@JsonClass(generateAdapter = true)
data class ArchivedSnapshotSummary(
    val rangeLabel: String,
    val dailyAverageMs: Long,
    val focusScore: Int,
    val peakHour: Int,
    val longestSessionMs: Long,
    val longestSessionApp: String,
    val topApps: List<ArchivedAppSummary>,
    val topCategories: List<ArchivedCategorySummary>,
    val insights: List<ArchivedInsightSummary>
)

@JsonClass(generateAdapter = true)
data class ArchivedAppSummary(
    val appName: String,
    val packageName: String,
    val categoryName: String,
    val screenTimeMs: Long,
    val launches: Int,
    val networkBytes: Long,
    val storageBytes: Long
)

@JsonClass(generateAdapter = true)
data class ArchivedCategorySummary(
    val categoryName: String,
    val screenTimeMs: Long,
    val sharePercent: Float
)

@JsonClass(generateAdapter = true)
data class ArchivedInsightSummary(
    val title: String,
    val metric: String,
    val description: String
)

data class PdfSectionConfig(
    val includeExecutiveSummary: Boolean = true,
    val includeVisualCharts: Boolean = true,
    val includeBehavioralInsights: Boolean = true,
    val includeFullAppTable: Boolean = true,
    val includeNetworkAndStorage: Boolean = true,
    val includeRawEventLog: Boolean = true,
    val includeSystemApps: Boolean = true
)
