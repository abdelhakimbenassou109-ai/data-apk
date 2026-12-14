package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ThemeModePreference
import com.example.ui.AppTab
import com.example.ui.ExtractionState
import com.example.ui.MainViewModel
import com.example.ui.TelemetrySubTab
import com.example.ui.screens.AppDetailBottomSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExportArchiveScreen
import com.example.ui.screens.PermissionGateScreen
import com.example.ui.screens.SnapshotDetailDialog
import com.example.ui.screens.TelemetryScreen
import com.example.ui.theme.ClearTraceTheme
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
            val darkTheme = when (userSettings.themeMode) {
                ThemeModePreference.SYSTEM -> isSystemInDarkTheme()
                ThemeModePreference.LIGHT -> false
                ThemeModePreference.DARK -> true
            }

            ClearTraceTheme(darkTheme = darkTheme) {
                ClearTraceRootApp(viewModel = viewModel)
            }
        }
    }
}

private data class NavDestinationItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun ClearTraceRootApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val savedSnapshots by viewModel.savedSnapshots.collectAsStateWithLifecycle()
    val exportedPdfs by viewModel.exportedPdfs.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Re-check usage access permission automatically when user returns from System Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshTelemetry()
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.copyActivePdfToUri(uri)
        }
    }

    // Handle system back button cleanly for secondary tabs and bottom sheets
    BackHandler(enabled = uiState.selectedApp != null || uiState.currentTab != AppTab.DASHBOARD) {
        when {
            uiState.selectedApp != null -> viewModel.openAppDetail(null)
            uiState.currentTab != AppTab.DASHBOARD -> viewModel.selectTab(AppTab.DASHBOARD)
        }
    }

    val destinations = remember {
        listOf(
            NavDestinationItem(
                tab = AppTab.DASHBOARD,
                labelRes = R.string.nav_dashboard,
                selectedIcon = Icons.Rounded.Analytics,
                unselectedIcon = Icons.Outlined.Analytics
            ),
            NavDestinationItem(
                tab = AppTab.TELEMETRY,
                labelRes = R.string.nav_telemetry,
                selectedIcon = Icons.Rounded.Explore,
                unselectedIcon = Icons.Outlined.Explore
            ),
            NavDestinationItem(
                tab = AppTab.EXPORT,
                labelRes = R.string.nav_export,
                selectedIcon = Icons.Rounded.PictureAsPdf,
                unselectedIcon = Icons.Outlined.PictureAsPdf
            )
        )
    }

    val isPermissionRequired = uiState.extractionState is ExtractionState.PermissionRequired

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !isPermissionRequired

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isPermissionRequired && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = uiState.currentTab == dest.tab
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_tab_${dest.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = uiState.currentTab == dest.tab
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("rail_tab_${dest.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (isPermissionRequired) {
                        PermissionGateScreen(
                            onGrantAccessClick = { openUsageAccessSettings(context) },
                            onRecheckClick = { viewModel.refreshTelemetry() }
                        )
                    } else {
                        when (uiState.currentTab) {
                            AppTab.DASHBOARD -> DashboardScreen(
                                uiState = uiState,
                                dailyGoalMinutes = userSettings.dailyGoalMinutes,
                                onSelectPreset = viewModel::selectPreset,
                                onSelectCustomRange = viewModel::setCustomRange,
                                onRefresh = viewModel::refreshTelemetry,
                                onAppClick = viewModel::openAppDetail,
                                onViewAllApps = {
                                    viewModel.setTelemetrySubTab(TelemetrySubTab.APPS)
                                    viewModel.selectTab(AppTab.TELEMETRY)
                                },
                                onQuickExportPdf = {
                                    viewModel.selectTab(AppTab.EXPORT)
                                    viewModel.generateFullPdfReport()
                                },
                                onArchiveSnapshot = viewModel::archiveCurrentSnapshot
                            )

                            AppTab.TELEMETRY -> TelemetryScreen(
                                uiState = uiState,
                                userSettings = userSettings,
                                onSelectSubTab = viewModel::setTelemetrySubTab,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectSortField = viewModel::setSortField,
                                onSelectCategoryFilter = viewModel::setCategoryFilter,
                                onSelectEventFilter = viewModel::setEventFilter,
                                onAppClick = viewModel::openAppDetail,
                                onSetIncludeSystemApps = viewModel::setIncludeSystemApps,
                                onSetDailyGoalMinutes = viewModel::setDailyGoalMinutes,
                                onSetThemeMode = viewModel::setThemeMode
                            )

                            AppTab.EXPORT -> ExportArchiveScreen(
                                uiState = uiState,
                                savedSnapshots = savedSnapshots,
                                exportedPdfs = exportedPdfs,
                                onUpdatePdfConfig = viewModel::updatePdfConfig,
                                onGeneratePdf = viewModel::generateFullPdfReport,
                                onSavePdfToDevice = { result ->
                                    savePdfLauncher.launch(result.fileName)
                                },
                                onSharePdf = { file ->
                                    sharePdfFile(context, file)
                                },
                                onLoadExistingPdf = viewModel::loadExistingPdfForPreview,
                                onDeletePdf = viewModel::deleteExportedPdf,
                                onArchiveSnapshot = viewModel::archiveCurrentSnapshot,
                                onOpenSnapshot = viewModel::openSnapshotDetail,
                                onDeleteSnapshot = viewModel::deleteSnapshot
                            )
                        }
                    }
                }
            }
        }
    }

    // App Deep-Dive Bottom Sheet
    val selectedApp = uiState.selectedApp
    val readyReport = (uiState.extractionState as? ExtractionState.Ready)?.report
    if (selectedApp != null && readyReport != null) {
        val appEvents = remember(selectedApp.packageName, readyReport.rawEvents) {
            readyReport.rawEvents.filter { it.packageName == selectedApp.packageName }
        }
        AppDetailBottomSheet(
            app = selectedApp,
            appEvents = appEvents,
            onDismiss = { viewModel.openAppDetail(null) }
        )
    }

    // Archived Snapshot Detail Dialog
    val snapPair = uiState.selectedSnapshotSummary
    if (snapPair != null) {
        SnapshotDetailDialog(
            entity = snapPair.first,
            summary = snapPair.second,
            onDismiss = { viewModel.openSnapshotDetail(null) }
        )
    }
}

private fun openUsageAccessSettings(context: Context) {
    val specificIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launchedSpecific = runCatching {
        context.startActivity(specificIntent)
        true
    }.getOrDefault(false)

    if (!launchedSpecific) {
        val fallbackIntent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallbackIntent) }
    }
}

private fun sharePdfFile(context: Context, file: File) {
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "ClearTrace Phone Usage & Insights Report")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share Usage Report PDF"))
}
