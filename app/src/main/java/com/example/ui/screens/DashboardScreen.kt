package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppUsageDetail
import com.example.model.BehavioralInsight
import com.example.model.InsightTone
import com.example.model.TimeRangePreset
import com.example.model.UsageReportBundle
import com.example.ui.ClearTraceUiState
import com.example.ui.ExtractionState
import com.example.ui.components.AppPackageIcon
import com.example.ui.components.CategoryDistributionRing
import com.example.ui.components.DailyTrendBarChart
import com.example.ui.components.EditorialCard
import com.example.ui.components.HourlyRhythmBarChart
import com.example.ui.components.SectionEyebrow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters

@Composable
fun DashboardScreen(
    uiState: ClearTraceUiState,
    dailyGoalMinutes: Int,
    onSelectPreset: (TimeRangePreset) -> Unit,
    onSelectCustomRange: (Long, Long) -> Unit,
    onRefresh: () -> Unit,
    onAppClick: (AppUsageDetail) -> Unit,
    onViewAllApps: () -> Unit,
    onQuickExportPdf: () -> Unit,
    onArchiveSnapshot: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustomPicker by remember { mutableStateOf(false) }

    if (showCustomPicker) {
        CustomDateRangeDialog(
            initialStartMs = uiState.customStartMs,
            initialEndMs = uiState.customEndMs,
            onConfirm = { s, e ->
                showCustomPicker = false
                onSelectCustomRange(s, e)
            },
            onDismiss = { showCustomPicker = false }
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Editorial Masthead Header + Range Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    SectionEyebrow(text = "SCREEN TIME & TELEMETRY")
                    Text(
                        text = "ClearTrace",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_telemetry_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh telemetry",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeRangePreset.entries.forEach { preset ->
                    val selected = uiState.selectedPreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (preset == TimeRangePreset.CUSTOM) {
                                showCustomPicker = true
                            } else {
                                onSelectPreset(preset)
                            }
                        },
                        label = {
                            Text(
                                text = if (preset == TimeRangePreset.CUSTOM && selected) {
                                    "${Formatters.formatShortDate(uiState.customStartMs)} – ${Formatters.formatShortDate(uiState.customEndMs)}"
                                } else {
                                    preset.label
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        leadingIcon = if (preset == TimeRangePreset.CUSTOM) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("range_chip_${preset.name.lowercase()}")
                    )
                }
            }
        }

        when (val state = uiState.extractionState) {
            is ExtractionState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Extracting usage events, network & storage telemetry…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is ExtractionState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EditorialCard {
                        Text(
                            text = "Telemetry Extraction Error",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = onRefresh) {
                            Text("Retry Extraction")
                        }
                    }
                }
            }

            is ExtractionState.Ready -> {
                DashboardReadyContent(
                    bundle = state.report,
                    dailyGoalMinutes = dailyGoalMinutes,
                    onAppClick = onAppClick,
                    onViewAllApps = onViewAllApps,
                    onQuickExportPdf = onQuickExportPdf,
                    onArchiveSnapshot = onArchiveSnapshot
                )
            }

            ExtractionState.PermissionRequired -> Unit
        }
    }
}

@Composable
private fun DashboardReadyContent(
    bundle: UsageReportBundle,
    dailyGoalMinutes: Int,
    onAppClick: (AppUsageDetail) -> Unit,
    onViewAllApps: () -> Unit,
    onQuickExportPdf: () -> Unit,
    onArchiveSnapshot: () -> Unit
) {
    val goalMs = dailyGoalMinutes * 60_000L
    val goalProgress = if (goalMs > 0L) {
        (bundle.dailyAverageScreenTimeMs.toFloat() / goalMs.toFloat()).coerceIn(0f, 1.4f)
    } else {
        0f
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Screen Time Summary Card
        item {
            EditorialCard(
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionEyebrow(text = "${bundle.rangeLabel} · TOTAL SCREEN TIME")
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Focus ${bundle.focusScore}/100",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = Formatters.formatDuration(bundle.totalScreenTimeMs),
                    style = MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Daily pace ${Formatters.formatDuration(bundle.dailyAverageScreenTimeMs)} · ${bundle.appUsages.size} active apps · ${bundle.rawEvents.size} events",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Daily goal (${Formatters.formatDuration(goalMs)})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${(goalProgress * 100).toInt()}% of goal",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (goalProgress > 1f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { goalProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (goalProgress > 1f) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    strokeCap = StrokeCap.Round
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onQuickExportPdf,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dashboard_export_pdf_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Full PDF Report", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onArchiveSnapshot,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dashboard_archive_snapshot_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Archive", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 2x2 KPI Telemetry Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiMiniCard(
                        icon = Icons.Rounded.LockOpen,
                        label = "Device Unlocks",
                        value = "${bundle.unlockCount}",
                        sub = "${bundle.screenOnCount} screen-on cycles",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniCard(
                        icon = Icons.Rounded.RocketLaunch,
                        label = "App Launches",
                        value = "${bundle.totalLaunches}",
                        sub = "Avg ${Formatters.formatDurationPrecise(bundle.avgSessionMs)}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KpiMiniCard(
                        icon = Icons.Rounded.DataUsage,
                        label = "Network Data",
                        value = Formatters.formatBytes(bundle.totalNetworkBytes),
                        sub = "Wi-Fi ${Formatters.formatBytes(bundle.totalWifiBytes)}",
                        modifier = Modifier.weight(1f)
                    )
                    KpiMiniCard(
                        icon = Icons.Rounded.Storage,
                        label = "App Storage",
                        value = Formatters.formatBytes(bundle.totalAppStorageBytes),
                        sub = "Code + Data + Cache",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 24-Hour Circadian Rhythm Card
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionEyebrow(text = "24-HOUR ACTIVITY RHYTHM")
                    Text(
                        text = "Peak: ${Formatters.formatHourRange(bundle.peakHour)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                HourlyRhythmBarChart(
                    hourlyPoints = bundle.hourlyActivity,
                    peakHour = bundle.peakHour
                )
            }
        }

        // Multi-day Trend Card (if range spans > 1 day)
        if (bundle.dailyUsage.size > 1) {
            item {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionEyebrow(text = "DAILY SCREEN TIME TREND")
                        Text(
                            text = "${bundle.dailyUsage.size} days",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    DailyTrendBarChart(dailyPoints = bundle.dailyUsage)
                }
            }
        }

        // Category Distribution Card
        if (bundle.categoryBreakdowns.isNotEmpty()) {
            item {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    SectionEyebrow(text = "CATEGORY DISTRIBUTION")
                    Spacer(modifier = Modifier.height(14.dp))
                    CategoryDistributionRing(
                        categories = bundle.categoryBreakdowns,
                        totalScreenTimeMs = bundle.totalScreenTimeMs
                    )
                }
            }
        }

        // Behavioral Insights
        if (bundle.insights.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionEyebrow(
                        text = "EXTRACTED BEHAVIORAL INSIGHTS",
                        modifier = Modifier.padding(horizontal = 2.dp)
                    )
                    bundle.insights.forEach { insight ->
                        InsightCardRow(insight = insight)
                    }
                }
            }
        }

        // Top Apps Card
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionEyebrow(text = "TOP APPLICATIONS")
                    TextButton(
                        onClick = onViewAllApps,
                        modifier = Modifier.testTag("view_all_apps_button")
                    ) {
                        Text("See all (${bundle.appUsages.size})")
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (bundle.appUsages.isEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No foreground app activity recorded in this window yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val topApps = bundle.appUsages.take(6)
                    val maxAppTime = topApps.first().screenTimeMs.coerceAtLeast(1L)
                    topApps.forEachIndexed { idx, app ->
                        TopAppRow(
                            app = app,
                            maxTimeMs = maxAppTime,
                            onClick = { onAppClick(app) }
                        )
                        if (idx < topApps.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiMiniCard(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    EditorialCard(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = sub,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InsightCardRow(insight: BehavioralInsight) {
    val accentColor = when (insight.tone) {
        InsightTone.ATTENTION -> MaterialTheme.colorScheme.tertiary
        InsightTone.POSITIVE -> MaterialTheme.colorScheme.primary
        InsightTone.NEUTRAL -> MaterialTheme.colorScheme.secondary
    }
    EditorialCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = insight.headlineMetric,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = insight.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TopAppRow(
    app: AppUsageDetail,
    maxTimeMs: Long,
    onClick: () -> Unit
) {
    val ratio = (app.screenTimeMs.toFloat() / maxTimeMs.toFloat()).coerceIn(0.02f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 4.dp)
            .testTag("top_app_row_${app.packageName}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Surface(
            onClick = onClick,
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppPackageIcon(packageName = app.packageName, appName = app.appName, size = 40.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = app.appName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = Formatters.formatDuration(app.screenTimeMs),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { ratio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        strokeCap = StrokeCap.Round
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${app.launchCount} launches · ${app.category.displayName} · ${Formatters.formatBytes(app.totalNetworkBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
