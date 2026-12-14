package com.example.data.telemetry

import com.example.model.BehavioralInsight
import com.example.model.CategoryBreakdown
import com.example.model.DailyUsagePoint
import com.example.model.HourlyActivityPoint
import com.example.model.InsightTone
import com.example.model.UsageEventType
import com.example.model.UsageReportBundle
import com.example.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

class AnalyticsAggregator {

    fun buildReportBundle(raw: RawTelemetryExtraction): UsageReportBundle {
        val apps = raw.appUsages
        val eventsChronological = raw.rawEvents.asReversed()

        val totalScreenTimeMs = apps.sumOf { it.screenTimeMs }
        val totalVisibleTimeMs = apps.sumOf { it.visibleTimeMs }
        val totalFgServiceMs = apps.sumOf { it.foregroundServiceMs }
        val totalLaunches = apps.sumOf { it.launchCount }

        val unlockCount = eventsChronological.count { it.eventType == UsageEventType.UNLOCKED }
        val effectiveUnlocks = if (unlockCount > 0) unlockCount else raw.deviceSnapshot.screenOnEventCount

        val daySpan = (((raw.endMillis - raw.startMillis) / 86_400_000.0).coerceAtLeast(1.0)).roundToInt()
            .coerceAtLeast(1)
        val dailyAverageMs = totalScreenTimeMs / daySpan

        // Hourly & Daily distribution from chronological events
        val hourlyMs = LongArray(24)
        val hourlyUnlocks = IntArray(24)
        val hourlyLaunches = IntArray(24)

        val dailyMs = linkedMapOf<Long, Long>()
        val dailyUnlocks = linkedMapOf<Long, Int>()
        val dailyLaunches = linkedMapOf<Long, Int>()

        // Initialize day buckets cleanly across the range
        val dayCal = Calendar.getInstance().apply {
            timeInMillis = raw.startMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        while (dayCal.timeInMillis <= raw.endMillis) {
            val dayKey = dayCal.timeInMillis
            dailyMs[dayKey] = 0L
            dailyUnlocks[dayKey] = 0
            dailyLaunches[dayKey] = 0
            dayCal.add(Calendar.DAY_OF_YEAR, 1)
        }

        val tempCal = Calendar.getInstance()
        fun dayFloor(ts: Long): Long {
            tempCal.timeInMillis = ts
            tempCal.set(Calendar.HOUR_OF_DAY, 0)
            tempCal.set(Calendar.MINUTE, 0)
            tempCal.set(Calendar.SECOND, 0)
            tempCal.set(Calendar.MILLISECOND, 0)
            return tempCal.timeInMillis
        }

        fun hourOf(ts: Long): Int {
            tempCal.timeInMillis = ts
            return tempCal.get(Calendar.HOUR_OF_DAY)
        }

        val activeStarts = mutableMapOf<String, Long>()
        for (ev in eventsChronological) {
            val h = hourOf(ev.timestampMs)
            val d = dayFloor(ev.timestampMs)
            when (ev.eventType) {
                UsageEventType.UNLOCKED -> {
                    hourlyUnlocks[h]++
                    dailyUnlocks[d] = (dailyUnlocks[d] ?: 0) + 1
                }

                UsageEventType.APP_RESUMED -> {
                    if (!activeStarts.containsKey(ev.packageName)) {
                        activeStarts[ev.packageName] = ev.timestampMs
                        hourlyLaunches[h]++
                        dailyLaunches[d] = (dailyLaunches[d] ?: 0) + 1
                    }
                }

                UsageEventType.APP_PAUSED, UsageEventType.APP_STOPPED -> {
                    val startTs = activeStarts.remove(ev.packageName)
                    if (startTs != null && ev.timestampMs >= startTs) {
                        val dur = (ev.timestampMs - startTs).coerceAtMost(8 * 3600_000L)
                        val midTs = startTs + dur / 2
                        val midHour = hourOf(midTs)
                        val midDay = dayFloor(midTs)
                        hourlyMs[midHour] += dur
                        dailyMs[midDay] = (dailyMs[midDay] ?: 0L) + dur
                    }
                }

                UsageEventType.SCREEN_OFF, UsageEventType.DEVICE_SHUTDOWN -> {
                    for ((_, startTs) in activeStarts) {
                        if (ev.timestampMs >= startTs) {
                            val dur = (ev.timestampMs - startTs).coerceAtMost(8 * 3600_000L)
                            val midTs = startTs + dur / 2
                            hourlyMs[hourOf(midTs)] += dur
                            val midDay = dayFloor(midTs)
                            dailyMs[midDay] = (dailyMs[midDay] ?: 0L) + dur
                        }
                    }
                    activeStarts.clear()
                }

                else -> Unit
            }
        }

        val hourlyActivity = (0..23).map { hour ->
            HourlyActivityPoint(
                hourOfDay = hour,
                screenTimeMs = hourlyMs[hour],
                unlocks = hourlyUnlocks[hour],
                launches = hourlyLaunches[hour]
            )
        }

        val dayLabelFormat = SimpleDateFormat("EEE d", Locale.getDefault())
        val dailyUsage = dailyMs.keys.sorted().map { dayKey ->
            DailyUsagePoint(
                dayStartMs = dayKey,
                label = dayLabelFormat.format(Date(dayKey)),
                screenTimeMs = dailyMs[dayKey] ?: 0L,
                unlocks = dailyUnlocks[dayKey] ?: 0,
                launches = dailyLaunches[dayKey] ?: 0
            )
        }

        val categoryBreakdowns = apps
            .filter { it.screenTimeMs > 0L || it.totalNetworkBytes > 0L }
            .groupBy { it.category }
            .map { (category, groupApps) ->
                val catTime = groupApps.sumOf { it.screenTimeMs }
                val share = if (totalScreenTimeMs > 0L) {
                    (catTime.toFloat() / totalScreenTimeMs.toFloat()) * 100f
                } else {
                    0f
                }
                CategoryBreakdown(
                    category = category,
                    totalScreenTimeMs = catTime,
                    sharePercent = share,
                    appCount = groupApps.size,
                    totalNetworkBytes = groupApps.sumOf { it.totalNetworkBytes }
                )
            }
            .sortedByDescending { it.totalScreenTimeMs }

        val longestApp = apps.maxByOrNull { it.longestSessionMs }
        val avgSessionMs = if (totalLaunches > 0) totalScreenTimeMs / totalLaunches else 0L

        val peakHourPoint = hourlyActivity.maxByOrNull { it.screenTimeMs }
        val peakHour = peakHourPoint?.hourOfDay ?: 12

        // Focus Score (0..100): rewards longer uninterrupted sessions and fewer rapid pickups per hour
        val avgSessionMinutes = (avgSessionMs / 60_000f)
        val pickupsPerHour = if (totalScreenTimeMs > 0L) {
            effectiveUnlocks / (totalScreenTimeMs / 3_600_000f).coerceAtLeast(0.5f)
        } else {
            0f
        }
        val rawFocus = (65f + (avgSessionMinutes * 3.5f).coerceAtMost(25f) - (pickupsPerHour * 1.4f))
            .roundToInt()
            .coerceIn(18, 98)

        val totalWifi = maxOf(raw.totalWifiBytesFromBuckets, apps.sumOf { it.totalWifiBytes })
        val totalMobile = maxOf(raw.totalMobileBytesFromBuckets, apps.sumOf { it.totalMobileBytes })
        val totalAppStorage = apps.sumOf { it.totalStorageBytes }

        val insights = generateInsights(
            totalScreenTimeMs = totalScreenTimeMs,
            dailyAverageMs = dailyAverageMs,
            unlocks = effectiveUnlocks,
            launches = totalLaunches,
            avgSessionMs = avgSessionMs,
            longestAppName = longestApp?.appName ?: "—",
            longestSessionMs = longestApp?.longestSessionMs ?: 0L,
            peakHour = peakHour,
            peakHourMs = peakHourPoint?.screenTimeMs ?: 0L,
            focusScore = rawFocus,
            topCategory = categoryBreakdowns.firstOrNull(),
            topApp = apps.firstOrNull(),
            totalWifiBytes = totalWifi,
            totalMobileBytes = totalMobile,
            totalStorageBytes = totalAppStorage
        )

        return UsageReportBundle(
            startMillis = raw.startMillis,
            endMillis = raw.endMillis,
            rangePreset = raw.rangePreset,
            rangeLabel = raw.rangeLabel,
            totalScreenTimeMs = totalScreenTimeMs,
            totalVisibleTimeMs = totalVisibleTimeMs,
            totalForegroundServiceMs = totalFgServiceMs,
            dailyAverageScreenTimeMs = dailyAverageMs,
            unlockCount = effectiveUnlocks,
            screenOnCount = raw.deviceSnapshot.screenOnEventCount,
            totalLaunches = totalLaunches,
            avgSessionMs = avgSessionMs,
            longestSessionMs = longestApp?.longestSessionMs ?: 0L,
            longestSessionAppName = longestApp?.appName ?: "—",
            peakHour = peakHour,
            focusScore = rawFocus,
            totalWifiBytes = totalWifi,
            totalMobileBytes = totalMobile,
            totalAppStorageBytes = totalAppStorage,
            hourlyActivity = hourlyActivity,
            dailyUsage = dailyUsage,
            categoryBreakdowns = categoryBreakdowns,
            insights = insights,
            appUsages = apps,
            rawEvents = raw.rawEvents,
            deviceSnapshot = raw.deviceSnapshot
        )
    }

    private fun generateInsights(
        totalScreenTimeMs: Long,
        dailyAverageMs: Long,
        unlocks: Int,
        launches: Int,
        avgSessionMs: Long,
        longestAppName: String,
        longestSessionMs: Long,
        peakHour: Int,
        peakHourMs: Long,
        focusScore: Int,
        topCategory: CategoryBreakdown?,
        topApp: com.example.model.AppUsageDetail?,
        totalWifiBytes: Long,
        totalMobileBytes: Long,
        totalStorageBytes: Long
    ): List<BehavioralInsight> {
        val list = mutableListOf<BehavioralInsight>()

        list.add(
            BehavioralInsight(
                id = "peak_rhythm",
                title = "Peak Activity Window",
                headlineMetric = Formatters.formatHourRange(peakHour),
                description = if (peakHourMs > 0L) {
                    "Highest concentration of screen time (${Formatters.formatDuration(peakHourMs)}) occurred around ${Formatters.formatHour(peakHour)}."
                } else {
                    "Activity peaks around ${Formatters.formatHour(peakHour)} based on recorded system sessions."
                },
                tone = InsightTone.NEUTRAL
            )
        )

        val focusTone = when {
            focusScore >= 75 -> InsightTone.POSITIVE
            focusScore >= 50 -> InsightTone.NEUTRAL
            else -> InsightTone.ATTENTION
        }
        list.add(
            BehavioralInsight(
                id = "focus_fragmentation",
                title = "Focus & Session Rhythm",
                headlineMetric = "$focusScore / 100 Focus",
                description = "Average session lasted ${Formatters.formatDurationPrecise(avgSessionMs)} across $launches app launches and $unlocks unlocks.",
                tone = focusTone
            )
        )

        if (topApp != null && totalScreenTimeMs > 0L) {
            val pct = ((topApp.screenTimeMs.toFloat() / totalScreenTimeMs) * 100f).roundToInt()
            list.add(
                BehavioralInsight(
                    id = "top_driver",
                    title = "Primary Attention Driver",
                    headlineMetric = "${topApp.appName} ($pct%)",
                    description = "${topApp.appName} accounted for ${Formatters.formatDuration(topApp.screenTimeMs)} across ${topApp.launchCount} sessions.",
                    tone = if (pct >= 40) InsightTone.ATTENTION else InsightTone.NEUTRAL
                )
            )
        }

        if (longestSessionMs > 0L) {
            list.add(
                BehavioralInsight(
                    id = "deepest_dive",
                    title = "Longest Uninterrupted Session",
                    headlineMetric = Formatters.formatDurationPrecise(longestSessionMs),
                    description = "Recorded inside $longestAppName without switching apps or locking the screen.",
                    tone = InsightTone.NEUTRAL
                )
            )
        }

        if (topCategory != null) {
            list.add(
                BehavioralInsight(
                    id = "category_share",
                    title = "Dominant Category",
                    headlineMetric = "${topCategory.category.displayName} (${topCategory.sharePercent.roundToInt()}%)",
                    description = "${topCategory.appCount} apps in ${topCategory.category.displayName} totaled ${Formatters.formatDuration(topCategory.totalScreenTimeMs)}.",
                    tone = InsightTone.NEUTRAL
                )
            )
        }

        val totalNet = totalWifiBytes + totalMobileBytes
        if (totalNet > 0L || totalStorageBytes > 0L) {
            list.add(
                BehavioralInsight(
                    id = "footprint",
                    title = "Network & Storage Footprint",
                    headlineMetric = Formatters.formatBytes(totalNet),
                    description = "Wi-Fi: ${Formatters.formatBytes(totalWifiBytes)}, Mobile: ${Formatters.formatBytes(totalMobileBytes)}, App Storage: ${Formatters.formatBytes(totalStorageBytes)}.",
                    tone = InsightTone.POSITIVE
                )
            )
        } else {
            list.add(
                BehavioralInsight(
                    id = "daily_pace",
                    title = "Daily Screen Pace",
                    headlineMetric = Formatters.formatDuration(dailyAverageMs) + "/day",
                    description = "Calculated across your selected extraction window.",
                    tone = InsightTone.POSITIVE
                )
            )
        }

        return list
    }
}
