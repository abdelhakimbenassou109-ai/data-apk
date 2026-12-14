package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UsageSnapshotEntity
import com.example.model.AppUsageDetail
import com.example.model.ArchivedSnapshotSummary
import com.example.model.UsageEventRecord
import com.example.ui.components.AppPackageIcon
import com.example.ui.components.EditorialCard
import com.example.ui.components.SectionEyebrow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailBottomSheet(
    app: AppUsageDetail,
    appEvents: List<UsageEventRecord>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppPackageIcon(packageName = app.packageName, appName = app.appName, size = 52.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TagPill(app.category.displayName)
                        TagPill("Bucket: ${app.standbyBucket.displayName}")
                        if (app.isSystemApp) TagPill("System")
                    }
                }
            }

            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                SectionEyebrow(text = "USAGE & SESSION METRICS")
                Spacer(modifier = Modifier.height(10.dp))
                MetricDetailRow("Foreground Screen Time", Formatters.formatDurationPrecise(app.screenTimeMs))
                MetricDetailRow("Total Visible Time", Formatters.formatDurationPrecise(app.visibleTimeMs))
                MetricDetailRow("Foreground Service Time", Formatters.formatDurationPrecise(app.foregroundServiceMs))
                MetricDetailRow("App Launches", "${app.launchCount} sessions")
                MetricDetailRow("Average Session", Formatters.formatDurationPrecise(app.avgSessionMs))
                MetricDetailRow("Longest Session", Formatters.formatDurationPrecise(app.longestSessionMs))
                MetricDetailRow("Last Used", Formatters.formatDateTime(app.lastUsedMs))
            }

            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                SectionEyebrow(text = "NETWORK & STORAGE FOOTPRINT")
                Spacer(modifier = Modifier.height(10.dp))
                MetricDetailRow("Wi-Fi Download / Upload", "${Formatters.formatBytes(app.wifiRxBytes)} / ${Formatters.formatBytes(app.wifiTxBytes)}")
                MetricDetailRow("Mobile Download / Upload", "${Formatters.formatBytes(app.mobileRxBytes)} / ${Formatters.formatBytes(app.mobileTxBytes)}")
                MetricDetailRow("Total Network Data", Formatters.formatBytes(app.totalNetworkBytes))
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                MetricDetailRow("App Binary Size", Formatters.formatBytes(app.appSizeBytes))
                MetricDetailRow("User Data Size", Formatters.formatBytes(app.dataSizeBytes))
                MetricDetailRow("Cache Size", Formatters.formatBytes(app.cacheSizeBytes))
                MetricDetailRow("Version / Target SDK", "${app.versionName} · API ${app.targetSdk}")
            }

            if (appEvents.isNotEmpty()) {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    SectionEyebrow(text = "RECENT RAW EVENTS (${appEvents.size})")
                    Spacer(modifier = Modifier.height(10.dp))
                    appEvents.take(15).forEachIndexed { idx, ev ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ev.eventType.label,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = Formatters.formatDateTime(ev.timestampMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < minOf(14, appEvents.lastIndex)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TagPill(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomDateRangeDialog(
    initialStartMs: Long,
    initialEndMs: Long,
    onConfirm: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartMs,
        initialSelectedEndDateMillis = initialEndMs
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis ?: initialStartMs
                    val endRaw = state.selectedEndDateMillis ?: start
                    // Include full end day up to 23:59:59
                    val end = (endRaw + 86_399_999L).coerceAtMost(System.currentTimeMillis())
                    onConfirm(start, end)
                },
                modifier = Modifier.testTag("confirm_date_range_button")
            ) {
                Text("Apply Range")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.height(440.dp),
            title = {
                Text(
                    text = "Select Extraction Window",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                )
            }
        )
    }
}

@Composable
fun SnapshotDetailDialog(
    entity: UsageSnapshotEntity,
    summary: ArchivedSnapshotSummary?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Archived Snapshot · ${entity.rangeLabel}",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Captured ${Formatters.formatDateTime(entity.createdAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        MetricDetailRow("Screen Time", Formatters.formatDuration(entity.totalScreenTimeMs))
                        MetricDetailRow("Unlocks", "${entity.unlockCount}")
                        MetricDetailRow("Launches", "${entity.totalLaunches}")
                        MetricDetailRow("Focus Score", "${entity.focusScore} / 100")
                        MetricDetailRow("Network Total", Formatters.formatBytes(entity.totalWifiBytes + entity.totalMobileBytes))
                        MetricDetailRow("Events Captured", "${entity.eventCount}")
                    }
                }
                if (summary != null && summary.topApps.isNotEmpty()) {
                    SectionEyebrow(text = "TOP APPS IN SNAPSHOT")
                    summary.topApps.take(6).forEach { app ->
                        MetricDetailRow(app.appName, "${Formatters.formatDuration(app.screenTimeMs)} (${app.launches}x)")
                    }
                }
                if (summary != null && summary.insights.isNotEmpty()) {
                    SectionEyebrow(text = "PRESERVED INSIGHTS")
                    summary.insights.forEach { insight ->
                        Column {
                            Text(
                                text = "${insight.title}: ${insight.metric}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = insight.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
