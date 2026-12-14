package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ArchiveRepository
import com.example.data.local.ClearTraceDatabase
import com.example.data.local.ExportedPdfEntity
import com.example.data.local.UsageSnapshotEntity
import com.example.data.local.UserPreferencesRepository
import com.example.data.local.UserSettings
import com.example.data.pdf.GeneratedPdfResult
import com.example.data.pdf.PdfReportGenerator
import com.example.data.telemetry.AnalyticsAggregator
import com.example.data.telemetry.UsageTelemetryReader
import com.example.model.AppCategory
import com.example.model.AppUsageDetail
import com.example.model.ArchivedSnapshotSummary
import com.example.model.PdfSectionConfig
import com.example.model.ThemeModePreference
import com.example.model.TimeRangePreset
import com.example.model.UsageReportBundle
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

enum class AppTab {
    DASHBOARD,
    TELEMETRY,
    EXPORT
}

enum class TelemetrySubTab(val label: String) {
    APPS("All Apps"),
    EVENTS("Event Log"),
    DEVICE("Device")
}

enum class AppSortField(val label: String) {
    SCREEN_TIME("Screen Time"),
    LAUNCHES("Launches"),
    NETWORK("Network Data"),
    STORAGE("Storage")
}

enum class EventFilterType(val label: String) {
    ALL("All Events"),
    APP_SESSIONS("App Sessions"),
    UNLOCKS_SCREEN("Unlocks & Screen"),
    SERVICES("Services & System")
}

sealed interface ExtractionState {
    data object PermissionRequired : ExtractionState
    data object Loading : ExtractionState
    data class Ready(val report: UsageReportBundle) : ExtractionState
    data class Error(val message: String) : ExtractionState
}

data class ClearTraceUiState(
    val currentTab: AppTab = AppTab.DASHBOARD,
    val selectedPreset: TimeRangePreset = TimeRangePreset.TODAY,
    val customStartMs: Long = UsageTelemetryReader.computeWindowForPreset(TimeRangePreset.LAST_7_DAYS).first,
    val customEndMs: Long = System.currentTimeMillis(),
    val extractionState: ExtractionState = ExtractionState.Loading,
    val telemetrySubTab: TelemetrySubTab = TelemetrySubTab.APPS,
    val searchQuery: String = "",
    val selectedCategoryFilter: AppCategory? = null,
    val sortField: AppSortField = AppSortField.SCREEN_TIME,
    val eventFilter: EventFilterType = EventFilterType.ALL,
    val selectedApp: AppUsageDetail? = null,
    val pdfConfig: PdfSectionConfig = PdfSectionConfig(),
    val isGeneratingPdf: Boolean = false,
    val activePdfResult: GeneratedPdfResult? = null,
    val pdfPreviewBitmaps: List<Bitmap> = emptyList(),
    val selectedSnapshotSummary: Pair<UsageSnapshotEntity, ArchivedSnapshotSummary?>? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val telemetryReader = UsageTelemetryReader(application)
    private val aggregator = AnalyticsAggregator()
    private val pdfGenerator = PdfReportGenerator(application)
    private val prefsRepo = UserPreferencesRepository(application)
    private val archiveRepo = ArchiveRepository(ClearTraceDatabase.getInstance(application).archiveDao())

    private val _uiState = MutableStateFlow(ClearTraceUiState())
    val uiState: StateFlow<ClearTraceUiState> = _uiState.asStateFlow()

    val userSettings: StateFlow<UserSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val savedSnapshots: StateFlow<List<UsageSnapshotEntity>> = archiveRepo.allSnapshots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val exportedPdfs: StateFlow<List<ExportedPdfEntity>> = archiveRepo.allExportedPdfs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _snackbarMessages = MutableSharedFlow<String>()
    val snackbarMessages = _snackbarMessages.asSharedFlow()

    init {
        refreshTelemetry()
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun selectPreset(preset: TimeRangePreset) {
        _uiState.update { it.copy(selectedPreset = preset) }
        refreshTelemetry()
    }

    fun setCustomRange(startMs: Long, endMs: Long) {
        val safeStart = minOf(startMs, endMs)
        val safeEnd = maxOf(startMs, endMs)
        _uiState.update {
            it.copy(
                selectedPreset = TimeRangePreset.CUSTOM,
                customStartMs = safeStart,
                customEndMs = safeEnd
            )
        }
        refreshTelemetry()
    }

    fun refreshTelemetry() {
        viewModelScope.launch {
            if (!telemetryReader.hasUsageStatsPermission()) {
                _uiState.update { it.copy(extractionState = ExtractionState.PermissionRequired) }
                return@launch
            }
            _uiState.update { it.copy(extractionState = ExtractionState.Loading) }
            runCatching {
                val state = _uiState.value
                val (startMs, endMs) = if (state.selectedPreset == TimeRangePreset.CUSTOM) {
                    state.customStartMs to state.customEndMs
                } else {
                    UsageTelemetryReader.computeWindowForPreset(state.selectedPreset)
                }
                val label = if (state.selectedPreset == TimeRangePreset.CUSTOM) {
                    "${Formatters.formatShortDate(startMs)} – ${Formatters.formatShortDate(endMs)}"
                } else {
                    state.selectedPreset.label
                }
                val raw = telemetryReader.extractTelemetry(
                    startMillis = startMs,
                    endMillis = endMs,
                    rangePreset = state.selectedPreset,
                    rangeLabel = label,
                    includeSystemApps = userSettings.value.includeSystemApps
                )
                aggregator.buildReportBundle(raw)
            }.onSuccess { bundle ->
                _uiState.update { it.copy(extractionState = ExtractionState.Ready(bundle)) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        extractionState = ExtractionState.Error(
                            err.localizedMessage ?: "Failed to read device usage telemetry."
                        )
                    )
                }
            }
        }
    }

    fun setTelemetrySubTab(subTab: TelemetrySubTab) {
        _uiState.update { it.copy(telemetrySubTab = subTab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setCategoryFilter(category: AppCategory?) {
        _uiState.update { it.copy(selectedCategoryFilter = category) }
    }

    fun setSortField(field: AppSortField) {
        _uiState.update { it.copy(sortField = field) }
    }

    fun setEventFilter(filter: EventFilterType) {
        _uiState.update { it.copy(eventFilter = filter) }
    }

    fun openAppDetail(app: AppUsageDetail?) {
        _uiState.update { it.copy(selectedApp = app) }
    }

    fun updatePdfConfig(transform: (PdfSectionConfig) -> PdfSectionConfig) {
        _uiState.update { it.copy(pdfConfig = transform(it.pdfConfig)) }
    }

    fun generateFullPdfReport() {
        val ready = _uiState.value.extractionState as? ExtractionState.Ready ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingPdf = true) }
            runCatching {
                val result = pdfGenerator.generateReportPdf(ready.report, _uiState.value.pdfConfig)
                val previews = pdfGenerator.renderPdfPreviewPages(result.file, maxPages = 10)
                archiveRepo.saveExportedPdfRecord(
                    fileName = result.fileName,
                    rangeLabel = ready.report.rangeLabel,
                    pageCount = result.pageCount,
                    fileSizeBytes = result.fileSizeBytes,
                    internalFilePath = result.file.absolutePath,
                    bundle = ready.report
                )
                result to previews
            }.onSuccess { (result, previews) ->
                _uiState.update {
                    it.copy(
                        isGeneratingPdf = false,
                        activePdfResult = result,
                        pdfPreviewBitmaps = previews
                    )
                }
                _snackbarMessages.emit("Generated ${result.pageCount}-page PDF (${Formatters.formatBytes(result.fileSizeBytes)})")
            }.onFailure { err ->
                _uiState.update { it.copy(isGeneratingPdf = false) }
                _snackbarMessages.emit("PDF generation failed: ${err.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun loadExistingPdfForPreview(entity: ExportedPdfEntity) {
        viewModelScope.launch {
            val file = File(entity.internalFilePath)
            if (!file.exists()) {
                _snackbarMessages.emit("PDF file is no longer cached on disk.")
                return@launch
            }
            val previews = pdfGenerator.renderPdfPreviewPages(file, maxPages = 10)
            _uiState.update {
                it.copy(
                    activePdfResult = GeneratedPdfResult(
                        file = file,
                        fileName = entity.fileName,
                        pageCount = entity.pageCount,
                        fileSizeBytes = entity.fileSizeBytes
                    ),
                    pdfPreviewBitmaps = previews
                )
            }
        }
    }

    fun copyActivePdfToUri(destinationUri: Uri) {
        val activeFile = _uiState.value.activePdfResult?.file ?: return
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(destinationUri)?.use { out ->
                        FileInputStream(activeFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                _snackbarMessages.emit("PDF saved to your device.")
            }.onFailure { err ->
                _snackbarMessages.emit("Save failed: ${err.localizedMessage ?: "Error"}")
            }
        }
    }

    fun archiveCurrentSnapshot() {
        val ready = _uiState.value.extractionState as? ExtractionState.Ready ?: return
        viewModelScope.launch {
            runCatching {
                archiveRepo.saveSnapshot(ready.report)
            }.onSuccess {
                _snackbarMessages.emit("Snapshot archived privately on-device.")
            }.onFailure { err ->
                _snackbarMessages.emit("Archive failed: ${err.localizedMessage ?: "Error"}")
            }
        }
    }

    fun openSnapshotDetail(entity: UsageSnapshotEntity?) {
        if (entity == null) {
            _uiState.update { it.copy(selectedSnapshotSummary = null) }
        } else {
            val summary = archiveRepo.parseSnapshotSummary(entity.summaryJson)
            _uiState.update { it.copy(selectedSnapshotSummary = entity to summary) }
        }
    }

    fun deleteSnapshot(id: Long) {
        viewModelScope.launch {
            archiveRepo.deleteSnapshot(id)
            _snackbarMessages.emit("Snapshot removed.")
        }
    }

    fun deleteExportedPdf(entity: ExportedPdfEntity) {
        viewModelScope.launch {
            if (_uiState.value.activePdfResult?.file?.absolutePath == entity.internalFilePath) {
                _uiState.update { it.copy(activePdfResult = null, pdfPreviewBitmaps = emptyList()) }
            }
            archiveRepo.deleteExportedPdf(entity)
            _snackbarMessages.emit("PDF record deleted.")
        }
    }

    fun setDailyGoalMinutes(minutes: Int) {
        viewModelScope.launch { prefsRepo.setDailyGoalMinutes(minutes) }
    }

    fun setIncludeSystemApps(include: Boolean) {
        viewModelScope.launch {
            prefsRepo.setIncludeSystemApps(include)
            refreshTelemetry()
        }
    }

    fun setThemeMode(mode: ThemeModePreference) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }
}
