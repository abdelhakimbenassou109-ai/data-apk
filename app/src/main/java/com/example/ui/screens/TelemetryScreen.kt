package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.UserSettings
import com.example.model.AppCategory
import com.example.model.AppUsageDetail
import com.example.model.ThemeModePreference
import com.example.model.UsageEventRecord
import com.example.model.UsageEventType
import com.example.model.UsageReportBundle
import com.example.ui.AppSortField
import com.example.ui.ClearTraceUiState
import com.example.ui.EventFilterType
import com.example.ui.ExtractionState
import com.example.ui.TelemetrySubTab
import com.example.ui.components.AppPackageIcon
import com.example.ui.components.EditorialCard
import com.example.ui.components.SectionEyebrow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters

@Composable
fun TelemetryScreen(
    uiState: ClearTraceUiState,
    userSettings: UserSettings,
    onSelectSubTab: (TelemetrySubTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectSortField: (AppSortField) -> Unit,
    onSelectCategoryFilter: (AppCategory?) -> Unit,
    onSelectEventFilter: (EventFilterType) -> Unit,
    onAppClick: (AppUsageDetail) -> Unit,
    onSetIncludeSystemApps: (Boolean) -> Unit,
    onSetDailyGoalMinutes: (Int) -> Unit,
    onSetThemeMode: (ThemeModePreference) -> Unit,
    modifier: Modifier = Modifier
) {
    val bundle = (uiState.extractionState as? ExtractionState.Ready)?.report

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            SectionEyebrow(text = "RAW SYSTEM EXTRACTOR")
            Text(
                text = "Telemetry Explorer",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(12.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TelemetrySubTab.entries.forEachIndexed { idx, sub ->
                    SegmentedButton(
                        selected = uiState.telemetrySubTab == sub,
                        onClick = { onSelectSubTab(sub) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = TelemetrySubTab.entries.size
                        ),
                        modifier = Modifier.testTag("telemetry_subtab_${sub.name.lowercase()}")
                    ) {
                        Text(sub.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (bundle == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Extract telemetry from the Dashboard to inspect details.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            when (uiState.telemetrySubTab) {
                TelemetrySubTab.APPS -> AppsTelemetryPane(
                    bundle = bundle,
                    searchQuery = uiState.searchQuery,
                    sortField = uiState.sortField,
                    selectedCategory = uiState.selectedCategoryFilter,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectSortField = onSelectSortField,
                    onSelectCategoryFilter = onSelectCategoryFilter,
                    onAppClick = onAppClick
                )

                TelemetrySubTab.EVENTS -> RawEventsPane(
                    events = bundle.rawEvents,
                    searchQuery = uiState.searchQuery,
                    eventFilter = uiState.eventFilter,
                    onSearchQueryChange = onSearchQueryChange,
                    onSelectEventFilter = onSelectEventFilter
                )

                TelemetrySubTab.DEVICE -> DeviceAndSettingsPane(
                    bundle = bundle,
                    userSettings = userSettings,
                    onSetIncludeSystemApps = onSetIncludeSystemApps,
                    onSetDailyGoalMinutes = onSetDailyGoalMinutes,
                    onSetThemeMode = onSetThemeMode
                )
            }
        }
    }
}

@Composable
private fun AppsTelemetryPane(
    bundle: UsageReportBundle,
    searchQuery: String,
    sortField: AppSortField,
    selectedCategory: AppCategory?,
    onSearchQueryChange: (String) -> Unit,
    onSelectSortField: (AppSortField) -> Unit,
    onSelectCategoryFilter: (AppCategory?) -> Unit,
    onAppClick: (AppUsageDetail) -> Unit
) {
    val filteredApps = remember(bundle.appUsages, searchQuery, sortField, selectedCategory) {
        bundle.appUsages
            .filter { app ->
                val matchesQuery = searchQuery.isBlank() ||
                    app.appName.contains(searchQuery, ignoreCase = true) ||
                    app.packageName.contains(searchQuery, ignoreCase = true)
                val matchesCategory = selectedCategory == null || app.category == selectedCategory
                matchesQuery && matchesCategory
            }
            .let { list ->
                when (sortField) {
                    AppSortField.SCREEN_TIME -> list.sortedByDescending { it.screenTimeMs }
                    AppSortField.LAUNCHES -> list.sortedByDescending { it.launchCount }
                    AppSortField.NETWORK -> list.sortedByDescending { it.totalNetworkBytes }
                    AppSortField.STORAGE -> list.sortedByDescending { it.totalStorageBytes }
                }
            }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search apps or package names") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("telemetry_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppSortField.entries.forEach { field ->
                    FilterChip(
                        selected = sortField == field,
                        onClick = { onSelectSortField(field) },
                        label = { Text(field.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onSelectCategoryFilter(null) },
                    label = { Text("All Categories (${bundle.appUsages.size})") }
                )
                bundle.categoryBreakdowns.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.category,
                        onClick = {
                            onSelectCategoryFilter(
                                if (selectedCategory == cat.category) null else cat.category
                            )
                        },
                        label = { Text("${cat.category.displayName} (${cat.appCount})") }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filteredApps, key = { it.packageName }) { app ->
                EditorialCard(
                    onClick = { onAppClick(app) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telemetry_app_card_${app.packageName}")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppPackageIcon(packageName = app.packageName, appName = app.appName, size = 44.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = Formatters.formatDuration(app.screenTimeMs),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MicroTelemetryPill("Launches", "${app.launchCount}x")
                        MicroTelemetryPill("Network", Formatters.formatBytes(app.totalNetworkBytes))
                        MicroTelemetryPill("Storage", Formatters.formatBytes(app.totalStorageBytes))
                        MicroTelemetryPill("Bucket", app.standbyBucket.displayName)
                    }
                }
            }
        }
    }
}

@Composable
private fun MicroTelemetryPill(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun RawEventsPane(
    events: List<UsageEventRecord>,
    searchQuery: String,
    eventFilter: EventFilterType,
    onSearchQueryChange: (String) -> Unit,
    onSelectEventFilter: (EventFilterType) -> Unit
) {
    val filteredEvents = remember(events, searchQuery, eventFilter) {
        events.filter { ev ->
            val matchesQuery = searchQuery.isBlank() ||
                ev.appName.contains(searchQuery, ignoreCase = true) ||
                ev.packageName.contains(searchQuery, ignoreCase = true) ||
                ev.eventType.label.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (eventFilter) {
                EventFilterType.ALL -> true
                EventFilterType.APP_SESSIONS -> ev.eventType.isSessionBoundary
                EventFilterType.UNLOCKS_SCREEN -> ev.eventType == UsageEventType.UNLOCKED ||
                    ev.eventType == UsageEventType.KEYGUARD_SHOWN ||
                    ev.eventType == UsageEventType.SCREEN_ON ||
                    ev.eventType == UsageEventType.SCREEN_OFF

                EventFilterType.SERVICES -> ev.eventType == UsageEventType.FOREGROUND_SERVICE_START ||
                    ev.eventType == UsageEventType.FOREGROUND_SERVICE_STOP ||
                    ev.eventType == UsageEventType.STANDBY_BUCKET_CHANGE ||
                    ev.eventType == UsageEventType.DEVICE_STARTUP ||
                    ev.eventType == UsageEventType.DEVICE_SHUTDOWN
            }
            matchesQuery && matchesFilter
        }.take(600)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Filter events by app or type") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EventFilterType.entries.forEach { filter ->
                    FilterChip(
                        selected = eventFilter == filter,
                        onClick = { onSelectEventFilter(filter) },
                        label = { Text(filter.label) }
                    )
                }
            }

            Text(
                text = "Showing ${filteredEvents.size} events (${events.size} total extracted)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredEvents) { ev ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ev.eventType.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = when (ev.eventType) {
                                    UsageEventType.UNLOCKED -> MaterialTheme.colorScheme.tertiary
                                    UsageEventType.APP_RESUMED -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = "${ev.appName} (${ev.packageName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (ev.className.isNotBlank()) {
                                Text(
                                    text = ev.className.substringAfterLast('.'),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = Formatters.formatDateTime(ev.timestampMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceAndSettingsPane(
    bundle: UsageReportBundle,
    userSettings: UserSettings,
    onSetIncludeSystemApps: (Boolean) -> Unit,
    onSetDailyGoalMinutes: (Int) -> Unit,
    onSetThemeMode: (ThemeModePreference) -> Unit
) {
    val dev = bundle.deviceSnapshot
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                SectionEyebrow(text = "DEVICE HARDWARE & OS SNAPSHOT")
                Spacer(modifier = Modifier.height(10.dp))
                DeviceMetricRow("Device", "${dev.manufacturer} ${dev.deviceModel}")
                DeviceMetricRow("OS Version", "Android ${dev.androidVersion} (API ${dev.sdkInt})")
                DeviceMetricRow("Battery", "${dev.batteryPercent}% ${if (dev.isCharging) "(Charging)" else ""} · ${dev.batteryTemperatureC}°C")
                DeviceMetricRow("Power Saver", if (dev.isPowerSaveMode) "Active" else "Off")
                DeviceMetricRow(
                    "Internal Storage",
                    "${Formatters.formatBytes(dev.internalStorageAvailableBytes)} free / ${Formatters.formatBytes(dev.internalStorageTotalBytes)}"
                )
                DeviceMetricRow("NetworkStats API", if (dev.hasNetworkStatsAccess) "Accessible" else "Restricted by OS")
                DeviceMetricRow("StorageStats API", if (dev.hasStorageStatsAccess) "Accessible" else "Restricted by OS")
                DeviceMetricRow("Foreground Services", "${dev.foregroundServiceEventCount} start events")
                DeviceMetricRow("Extracted At", Formatters.formatDateTime(dev.extractedAtMs))
            }
        }

        item {
            EditorialCard(modifier = Modifier.fillMaxWidth()) {
                SectionEyebrow(text = "EXTRACTION & DISPLAY PREFERENCES")
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Include System Packages",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Extract launcher, SystemUI, and core Android services alongside user apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = userSettings.includeSystemApps,
                        onCheckedChange = onSetIncludeSystemApps,
                        modifier = Modifier.testTag("toggle_system_apps_switch")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Daily Screen Time Goal: ${Formatters.formatDuration(userSettings.dailyGoalMinutes * 60_000L)}",
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = userSettings.dailyGoalMinutes.toFloat(),
                    onValueChange = { onSetDailyGoalMinutes((it / 15f).toInt() * 15) },
                    valueRange = 60f..600f
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Appearance Theme",
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeModePreference.entries.forEach { mode ->
                        FilterChip(
                            selected = userSettings.themeMode == mode,
                            onClick = { onSetThemeMode(mode) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceMetricRow(label: String, value: String) {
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
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
