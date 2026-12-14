package com.example.data.telemetry

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import com.example.model.AppCategory
import com.example.model.AppUsageDetail
import com.example.model.DeviceTelemetrySnapshot
import com.example.model.StandbyBucketLabel
import com.example.model.TimeRangePreset
import com.example.model.UsageEventRecord
import com.example.model.UsageEventType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

data class RawTelemetryExtraction(
    val startMillis: Long,
    val endMillis: Long,
    val rangePreset: TimeRangePreset,
    val rangeLabel: String,
    val appUsages: List<AppUsageDetail>,
    val rawEvents: List<UsageEventRecord>,
    val totalWifiBytesFromBuckets: Long,
    val totalMobileBytesFromBuckets: Long,
    val deviceSnapshot: DeviceTelemetrySnapshot
)

class UsageTelemetryReader(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    suspend fun extractTelemetry(
        startMillis: Long,
        endMillis: Long,
        rangePreset: TimeRangePreset,
        rangeLabel: String,
        includeSystemApps: Boolean
    ): RawTelemetryExtraction = withContext(Dispatchers.IO) {
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val packageManager = context.packageManager

        // 1. Collect raw UsageEvents within [startMillis, endMillis]
        val rawEvents = mutableListOf<UsageEventRecord>()
        val eventBasedDurationByPkg = mutableMapOf<String, Long>()
        val launchCountByPkg = mutableMapOf<String, Int>()
        val sessionDurationsByPkg = mutableMapOf<String, MutableList<Long>>()
        val lastUsedByEventByPkg = mutableMapOf<String, Long>()
        val standbyBucketByPkg = mutableMapOf<String, StandbyBucketLabel>()
        val activeSessionStartByPkg = mutableMapOf<String, Long>()
        val appLabelCache = mutableMapOf<String, String>()

        fun resolveAppLabel(pkg: String): String {
            return appLabelCache.getOrPut(pkg) {
                runCatching {
                    val info = packageManager.getApplicationInfo(pkg, 0)
                    packageManager.getApplicationLabel(info).toString()
                }.getOrElse { formatFallbackPkgName(pkg) }
            }
        }

        var screenOnCount = 0
        var foregroundServiceEvents = 0

        val usageEvents = usageStatsManager.queryEvents(startMillis, endMillis)
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName ?: "android"
            val ts = event.timeStamp
            val mappedType = mapEventType(event.eventType)

            rawEvents.add(
                UsageEventRecord(
                    timestampMs = ts,
                    packageName = pkg,
                    appName = resolveAppLabel(pkg),
                    eventType = mappedType,
                    rawEventType = event.eventType,
                    className = event.className.orEmpty()
                )
            )

            when (mappedType) {
                UsageEventType.APP_RESUMED -> {
                    val previousStart = activeSessionStartByPkg[pkg]
                    if (previousStart == null) {
                        activeSessionStartByPkg[pkg] = ts
                        launchCountByPkg[pkg] = (launchCountByPkg[pkg] ?: 0) + 1
                    }
                    lastUsedByEventByPkg[pkg] = maxOf(lastUsedByEventByPkg[pkg] ?: 0L, ts)
                }

                UsageEventType.APP_PAUSED, UsageEventType.APP_STOPPED -> {
                    val sessionStart = activeSessionStartByPkg.remove(pkg)
                    if (sessionStart != null && ts >= sessionStart) {
                        val dur = (ts - sessionStart).coerceAtMost(8 * 3600_000L)
                        eventBasedDurationByPkg[pkg] = (eventBasedDurationByPkg[pkg] ?: 0L) + dur
                        sessionDurationsByPkg.getOrPut(pkg) { mutableListOf() }.add(dur)
                    }
                    lastUsedByEventByPkg[pkg] = maxOf(lastUsedByEventByPkg[pkg] ?: 0L, ts)
                }

                UsageEventType.SCREEN_OFF, UsageEventType.DEVICE_SHUTDOWN -> {
                    // Close any open foreground sessions on screen off
                    val iterator = activeSessionStartByPkg.entries.iterator()
                    while (iterator.hasNext()) {
                        val (openPkg, sessionStart) = iterator.next()
                        if (ts >= sessionStart) {
                            val dur = (ts - sessionStart).coerceAtMost(8 * 3600_000L)
                            eventBasedDurationByPkg[openPkg] =
                                (eventBasedDurationByPkg[openPkg] ?: 0L) + dur
                            sessionDurationsByPkg.getOrPut(openPkg) { mutableListOf() }.add(dur)
                        }
                        iterator.remove()
                    }
                }

                UsageEventType.SCREEN_ON -> screenOnCount++
                UsageEventType.FOREGROUND_SERVICE_START -> foregroundServiceEvents++
                UsageEventType.STANDBY_BUCKET_CHANGE -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        standbyBucketByPkg[pkg] = mapStandbyBucket(event.appStandbyBucket)
                    }
                }

                else -> Unit
            }
        }

        // Close any currently active foreground session up to endMillis
        val nowCap = minOf(endMillis, System.currentTimeMillis())
        for ((openPkg, sessionStart) in activeSessionStartByPkg) {
            if (nowCap > sessionStart) {
                val dur = (nowCap - sessionStart).coerceAtMost(4 * 3600_000L)
                eventBasedDurationByPkg[openPkg] = (eventBasedDurationByPkg[openPkg] ?: 0L) + dur
                sessionDurationsByPkg.getOrPut(openPkg) { mutableListOf() }.add(dur)
            }
        }

        // 2. Collect UsageStatsManager aggregated stats
        val aggregatedStats: Map<String, UsageStats> =
            usageStatsManager.queryAndAggregateUsageStats(startMillis, endMillis)

        // 3. Collect NetworkStatsManager Wi-Fi & Mobile bytes per UID
        val networkResult = readNetworkStats(startMillis, endMillis, packageManager)

        // 4. Merge package universe
        val allPackages = linkedSetOf<String>().apply {
            addAll(eventBasedDurationByPkg.keys)
            addAll(aggregatedStats.keys)
            addAll(networkResult.wifiRxByPkg.keys)
            addAll(networkResult.mobileRxByPkg.keys)
        }

        val storageStatsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        } else {
            null
        }
        var hasStorageStatsAccess = false

        val isShortWindow = (endMillis - startMillis) <= 36 * 3600_000L
        val appDetails = mutableListOf<AppUsageDetail>()

        for (pkg in allPackages) {
            val appInfo = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull()
            val isSystem = appInfo?.let { info ->
                (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
            } ?: isLikelySystemPackage(pkg)

            if (!includeSystemApps && isSystem) continue

            val stats = aggregatedStats[pkg]
            val statForegroundMs = stats?.totalTimeInForeground ?: 0L
            val eventForegroundMs = eventBasedDurationByPkg[pkg] ?: 0L

            // For today/short windows, event reconstruction avoids midnight-UTC bucket spillover.
            // For multi-day windows, fall back to aggregated UsageStats when older events rolled off.
            val screenTimeMs = if (isShortWindow) {
                if (eventForegroundMs > 0L) eventForegroundMs else statForegroundMs
            } else {
                maxOf(eventForegroundMs, statForegroundMs)
            }

            val visibleTimeMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && stats != null) {
                maxOf(stats.totalTimeVisible, screenTimeMs)
            } else {
                screenTimeMs
            }

            val fgServiceMs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && stats != null) {
                stats.totalTimeForegroundServiceUsed
            } else {
                0L
            }

            val sessions = sessionDurationsByPkg[pkg].orEmpty()
            val launches = launchCountByPkg[pkg] ?: if (screenTimeMs > 0L) 1 else 0
            val avgSessionMs = if (sessions.isNotEmpty()) {
                sessions.sum() / sessions.size
            } else if (launches > 0 && screenTimeMs > 0L) {
                screenTimeMs / launches
            } else {
                0L
            }
            val longestSessionMs = sessions.maxOrNull() ?: avgSessionMs
            val lastUsedMs = maxOf(
                lastUsedByEventByPkg[pkg] ?: 0L,
                stats?.lastTimeUsed ?: 0L
            )

            val wifiRx = networkResult.wifiRxByPkg[pkg] ?: 0L
            val wifiTx = networkResult.wifiTxByPkg[pkg] ?: 0L
            val mobileRx = networkResult.mobileRxByPkg[pkg] ?: 0L
            val mobileTx = networkResult.mobileTxByPkg[pkg] ?: 0L

            var appBytes = 0L
            var dataBytes = 0L
            var cacheBytes = 0L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && storageStatsManager != null && appInfo != null) {
                runCatching {
                    val sStats = storageStatsManager.queryStatsForPackage(
                        StorageManager.UUID_DEFAULT,
                        pkg,
                        Process.myUserHandle()
                    )
                    appBytes = sStats.appBytes
                    dataBytes = sStats.dataBytes
                    cacheBytes = sStats.cacheBytes
                    hasStorageStatsAccess = true
                }
            }

            // Skip completely empty entries with zero screen time, launches, and network
            if (screenTimeMs <= 0L && fgServiceMs <= 0L && launches == 0 &&
                (wifiRx + wifiTx + mobileRx + mobileTx) <= 0L
            ) {
                continue
            }

            val standbyBucket = standbyBucketByPkg[pkg] ?: run {
                if (usageStatsManager.isAppInactive(pkg)) {
                    StandbyBucketLabel.RARE
                } else if (screenTimeMs > 0L) {
                    StandbyBucketLabel.ACTIVE
                } else {
                    StandbyBucketLabel.WORKING_SET
                }
            }

            val pkgInfo = runCatching { packageManager.getPackageInfo(pkg, 0) }.getOrNull()
            val appName = appInfo?.let { packageManager.getApplicationLabel(it).toString() }
                ?: formatFallbackPkgName(pkg)

            appDetails.add(
                AppUsageDetail(
                    packageName = pkg,
                    appName = appName,
                    category = resolveCategory(appInfo, pkg, isSystem),
                    isSystemApp = isSystem,
                    screenTimeMs = screenTimeMs,
                    visibleTimeMs = visibleTimeMs,
                    foregroundServiceMs = fgServiceMs,
                    launchCount = launches,
                    avgSessionMs = avgSessionMs,
                    longestSessionMs = longestSessionMs,
                    lastUsedMs = lastUsedMs,
                    standbyBucket = standbyBucket,
                    wifiRxBytes = wifiRx,
                    wifiTxBytes = wifiTx,
                    mobileRxBytes = mobileRx,
                    mobileTxBytes = mobileTx,
                    appSizeBytes = appBytes,
                    dataSizeBytes = dataBytes,
                    cacheSizeBytes = cacheBytes,
                    versionName = pkgInfo?.versionName ?: "—",
                    targetSdk = appInfo?.targetSdkVersion ?: 0
                )
            )
        }

        val sortedApps = appDetails.sortedWith(
            compareByDescending<AppUsageDetail> { it.screenTimeMs }
                .thenByDescending { it.totalNetworkBytes }
                .thenBy { it.appName }
        )

        val deviceSnapshot = readDeviceTelemetrySnapshot(
            hasNetworkAccess = networkResult.hasAccess,
            hasStorageAccess = hasStorageStatsAccess,
            screenOnEventCount = screenOnCount,
            foregroundServiceEventCount = foregroundServiceEvents
        )

        RawTelemetryExtraction(
            startMillis = startMillis,
            endMillis = endMillis,
            rangePreset = rangePreset,
            rangeLabel = rangeLabel,
            appUsages = sortedApps,
            rawEvents = rawEvents.sortedByDescending { it.timestampMs },
            totalWifiBytesFromBuckets = networkResult.totalWifiBytes,
            totalMobileBytesFromBuckets = networkResult.totalMobileBytes,
            deviceSnapshot = deviceSnapshot
        )
    }

    private data class NetworkReadResult(
        val hasAccess: Boolean,
        val totalWifiBytes: Long,
        val totalMobileBytes: Long,
        val wifiRxByPkg: Map<String, Long>,
        val wifiTxByPkg: Map<String, Long>,
        val mobileRxByPkg: Map<String, Long>,
        val mobileTxByPkg: Map<String, Long>
    )

    @Suppress("DEPRECATION")
    private fun readNetworkStats(
        startMillis: Long,
        endMillis: Long,
        packageManager: PackageManager
    ): NetworkReadResult {
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return NetworkReadResult(false, 0L, 0L, emptyMap(), emptyMap(), emptyMap(), emptyMap())

        val wifiRx = mutableMapOf<String, Long>()
        val wifiTx = mutableMapOf<String, Long>()
        val mobileRx = mutableMapOf<String, Long>()
        val mobileTx = mutableMapOf<String, Long>()
        var totalWifi = 0L
        var totalMobile = 0L
        var anyAccess = false

        val uidPkgCache = mutableMapOf<Int, String?>()
        fun resolvePrimaryPkgForUid(uid: Int): String? {
            return uidPkgCache.getOrPut(uid) {
                packageManager.getPackagesForUid(uid)?.firstOrNull()
            }
        }

        fun consumeSummary(
            networkType: Int,
            rxOut: MutableMap<String, Long>,
            txOut: MutableMap<String, Long>
        ): Long {
            var total = 0L
            runCatching {
                val stats: NetworkStats = nsm.querySummary(networkType, null, startMillis, endMillis)
                anyAccess = true
                val bucket = NetworkStats.Bucket()
                while (stats.hasNextBucket()) {
                    stats.getNextBucket(bucket)
                    val rx = bucket.rxBytes.coerceAtLeast(0L)
                    val tx = bucket.txBytes.coerceAtLeast(0L)
                    total += (rx + tx)
                    val pkg = resolvePrimaryPkgForUid(bucket.uid)
                    if (pkg != null) {
                        rxOut[pkg] = (rxOut[pkg] ?: 0L) + rx
                        txOut[pkg] = (txOut[pkg] ?: 0L) + tx
                    }
                }
                stats.close()
            }
            return total
        }

        totalWifi = consumeSummary(ConnectivityManager.TYPE_WIFI, wifiRx, wifiTx)
        totalMobile = consumeSummary(ConnectivityManager.TYPE_MOBILE, mobileRx, mobileTx)

        return NetworkReadResult(
            hasAccess = anyAccess,
            totalWifiBytes = totalWifi,
            totalMobileBytes = totalMobile,
            wifiRxByPkg = wifiRx,
            wifiTxByPkg = wifiTx,
            mobileRxByPkg = mobileRx,
            mobileTxByPkg = mobileTx
        )
    }

    @SuppressLint("BatteryLife")
    private fun readDeviceTelemetrySnapshot(
        hasNetworkAccess: Boolean,
        hasStorageAccess: Boolean,
        screenOnEventCount: Int,
        foregroundServiceEventCount: Int
    ): DeviceTelemetrySnapshot {
        val batteryIntent = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = powerManager?.isPowerSaveMode ?: false

        val statFs = StatFs(Environment.getDataDirectory().path)
        val totalStorage = statFs.totalBytes
        val availableStorage = statFs.availableBytes

        return DeviceTelemetrySnapshot(
            deviceModel = Build.MODEL ?: "Android Device",
            manufacturer = Build.MANUFACTURER?.replaceFirstChar { it.uppercase() } ?: "Android",
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTemperatureC = tempTenths / 10f,
            isPowerSaveMode = isPowerSave,
            internalStorageTotalBytes = totalStorage,
            internalStorageAvailableBytes = availableStorage,
            extractedAtMs = System.currentTimeMillis(),
            hasNetworkStatsAccess = hasNetworkAccess,
            hasStorageStatsAccess = hasStorageAccess,
            screenOnEventCount = screenOnEventCount,
            foregroundServiceEventCount = foregroundServiceEventCount
        )
    }

    private fun mapEventType(rawType: Int): UsageEventType {
        return when (rawType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventType.APP_RESUMED
            UsageEvents.Event.ACTIVITY_PAUSED -> UsageEventType.APP_PAUSED
            UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventType.APP_STOPPED
            UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventType.SCREEN_ON
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventType.SCREEN_OFF
            UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventType.UNLOCKED
            UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventType.KEYGUARD_SHOWN
            UsageEvents.Event.USER_INTERACTION -> UsageEventType.USER_INTERACTION
            UsageEvents.Event.FOREGROUND_SERVICE_START -> UsageEventType.FOREGROUND_SERVICE_START
            UsageEvents.Event.FOREGROUND_SERVICE_STOP -> UsageEventType.FOREGROUND_SERVICE_STOP
            UsageEvents.Event.STANDBY_BUCKET_CHANGED -> UsageEventType.STANDBY_BUCKET_CHANGE
            UsageEvents.Event.DEVICE_STARTUP -> UsageEventType.DEVICE_STARTUP
            UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventType.DEVICE_SHUTDOWN
            UsageEvents.Event.SHORTCUT_INVOCATION -> UsageEventType.SHORTCUT_INVOCATION
            else -> UsageEventType.OTHER
        }
    }

    private fun mapStandbyBucket(bucket: Int): StandbyBucketLabel {
        return when (bucket) {
            UsageStatsManager.STANDBY_BUCKET_ACTIVE -> StandbyBucketLabel.ACTIVE
            UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> StandbyBucketLabel.WORKING_SET
            UsageStatsManager.STANDBY_BUCKET_FREQUENT -> StandbyBucketLabel.FREQUENT
            UsageStatsManager.STANDBY_BUCKET_RARE -> StandbyBucketLabel.RARE
            45 -> StandbyBucketLabel.RESTRICTED // STANDBY_BUCKET_RESTRICTED (API 30)
            5 -> StandbyBucketLabel.EXEMPTED
            else -> StandbyBucketLabel.UNKNOWN
        }
    }

    private fun resolveCategory(
        appInfo: ApplicationInfo?,
        pkg: String,
        isSystem: Boolean
    ): AppCategory {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return AppCategory.PRODUCTIVITY
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.GAMES
                ApplicationInfo.CATEGORY_VIDEO -> return AppCategory.ENTERTAINMENT
                ApplicationInfo.CATEGORY_AUDIO -> return AppCategory.AUDIO
                ApplicationInfo.CATEGORY_NEWS -> return AppCategory.NEWS_READING
                ApplicationInfo.CATEGORY_MAPS -> return AppCategory.MAPS_TRAVEL
                ApplicationInfo.CATEGORY_IMAGE -> return AppCategory.PHOTO_VIDEO
            }
        }
        val lower = pkg.lowercase()
        return when {
            lower.contains("whatsapp") || lower.contains("messaging") ||
                lower.contains("telegram") || lower.contains("slack") ||
                lower.contains("discord") || lower.contains("dialer") ||
                lower.contains("signal") -> AppCategory.COMMUNICATION

            lower.contains("instagram") || lower.contains("tiktok") ||
                lower.contains("twitter") || lower.contains("facebook") ||
                lower.contains("reddit") || lower.contains("snapchat") -> AppCategory.SOCIAL

            lower.contains("youtube") || lower.contains("netflix") ||
                lower.contains("twitch") || lower.contains("disney") -> AppCategory.ENTERTAINMENT

            lower.contains("spotify") || lower.contains("music") ||
                lower.contains("podcast") -> AppCategory.AUDIO

            lower.contains("docs") || lower.contains("sheets") ||
                lower.contains("notion") || lower.contains("calendar") ||
                lower.contains("gmail") || lower.contains("mail") ||
                lower.contains("chrome") || lower.contains("browser") -> AppCategory.PRODUCTIVITY

            lower.contains("maps") || lower.contains("uber") ||
                lower.contains("waze") -> AppCategory.MAPS_TRAVEL

            lower.contains("camera") || lower.contains("photos") ||
                lower.contains("gallery") -> AppCategory.PHOTO_VIDEO

            isSystem -> AppCategory.SYSTEM_OTHER
            else -> AppCategory.SYSTEM_OTHER
        }
    }

    private fun isLikelySystemPackage(pkg: String): Boolean {
        return pkg == "android" ||
            pkg.startsWith("com.android.systemui") ||
            pkg.startsWith("com.android.settings") ||
            pkg.startsWith("com.google.android.gms") ||
            pkg.contains("launcher")
    }

    private fun formatFallbackPkgName(pkg: String): String {
        val tail = pkg.substringAfterLast('.')
        return tail.replaceFirstChar { it.uppercase() }.ifBlank { pkg }
    }

    companion object {
        fun computeWindowForPreset(preset: TimeRangePreset): Pair<Long, Long> {
            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = when (preset) {
                TimeRangePreset.TODAY -> cal.timeInMillis
                TimeRangePreset.LAST_7_DAYS -> cal.apply { add(Calendar.DAY_OF_YEAR, -6) }.timeInMillis
                TimeRangePreset.LAST_30_DAYS -> cal.apply { add(Calendar.DAY_OF_YEAR, -29) }.timeInMillis
                TimeRangePreset.CUSTOM -> cal.apply { add(Calendar.DAY_OF_YEAR, -6) }.timeInMillis
            }
            return start to now
        }
    }
}
