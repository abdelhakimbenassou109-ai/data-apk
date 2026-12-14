package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExportedPdfEntity
import com.example.data.local.UsageSnapshotEntity
import com.example.data.pdf.GeneratedPdfResult
import com.example.model.PdfSectionConfig
import com.example.ui.ClearTraceUiState
import com.example.ui.ExtractionState
import com.example.ui.components.EditorialCard
import com.example.ui.components.SectionEyebrow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters
import java.io.File

@Composable
fun ExportArchiveScreen(
    uiState: ClearTraceUiState,
    savedSnapshots: List<UsageSnapshotEntity>,
    exportedPdfs: List<ExportedPdfEntity>,
    onUpdatePdfConfig: ((PdfSectionConfig) -> PdfSectionConfig) -> Unit,
    onGeneratePdf: () -> Unit,
    onSavePdfToDevice: (GeneratedPdfResult) -> Unit,
    onSharePdf: (File) -> Unit,
    onLoadExistingPdf: (ExportedPdfEntity) -> Unit,
    onDeletePdf: (ExportedPdfEntity) -> Unit,
    onArchiveSnapshot: () -> Unit,
    onOpenSnapshot: (UsageSnapshotEntity) -> Unit,
    onDeleteSnapshot: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val hasReadyReport = uiState.extractionState is ExtractionState.Ready
    val cfg = uiState.pdfConfig

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            SectionEyebrow(text = "PDF INSIGHT STUDIO & ARCHIVE")
            Text(
                text = "Export & History",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. PDF Generator Studio Card
            item {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    SectionEyebrow(text = "FULL PDF DOSSIER BUILDER")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Compiles a multi-page vector PDF directly on-device with charts, behavioral insights, full app telemetry, network/storage metrics, and raw events.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    PdfToggleRow(
                        title = "Executive KPI Summary & Device Context",
                        checked = cfg.includeExecutiveSummary,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeExecutiveSummary = it) } }
                    )
                    PdfToggleRow(
                        title = "Behavioral Insights & Focus Score",
                        checked = cfg.includeBehavioralInsights,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeBehavioralInsights = it) } }
                    )
                    PdfToggleRow(
                        title = "24-Hour Rhythm, Trend & Category Charts",
                        checked = cfg.includeVisualCharts,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeVisualCharts = it) } }
                    )
                    PdfToggleRow(
                        title = "Complete Per-App Telemetry Table",
                        checked = cfg.includeFullAppTable,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeFullAppTable = it) } }
                    )
                    PdfToggleRow(
                        title = "Wi-Fi / Mobile & App Storage Columns",
                        checked = cfg.includeNetworkAndStorage,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeNetworkAndStorage = it) } }
                    )
                    PdfToggleRow(
                        title = "Timestamped Raw System Event Log",
                        checked = cfg.includeRawEventLog,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeRawEventLog = it) } }
                    )
                    PdfToggleRow(
                        title = "Include System Packages in PDF Table",
                        checked = cfg.includeSystemApps,
                        onCheckedChange = { onUpdatePdfConfig { c -> c.copy(includeSystemApps = it) } }
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = onGeneratePdf,
                        enabled = hasReadyReport && !uiState.isGeneratingPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("generate_pdf_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (uiState.isGeneratingPdf) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Compiling Multi-Page PDF…")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generate Full PDF Report", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            // 2. Active PDF Live Preview & Export Actions
            val activePdf = uiState.activePdfResult
            if (activePdf != null) {
                item {
                    EditorialCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                SectionEyebrow(text = "READY TO EXPORT")
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = activePdf.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activePdf.pageCount} pages · ${Formatters.formatBytes(activePdf.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (uiState.pdfPreviewBitmaps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(uiState.pdfPreviewBitmaps) { idx, bmp ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            shadowElevation = 2.dp,
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant
                                            )
                                        ) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "PDF preview page ${idx + 1}",
                                                contentScale = ContentScale.FillWidth,
                                                modifier = Modifier
                                                    .width(190.dp)
                                                    .height(268.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Page ${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (activePdf.pageCount > uiState.pdfPreviewBitmaps.size) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Previewing first ${uiState.pdfPreviewBitmaps.size} of ${activePdf.pageCount} pages. Save or Share to view the complete PDF.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onSavePdfToDevice(activePdf) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("save_pdf_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Save PDF")
                            }

                            OutlinedButton(
                                onClick = { onSharePdf(activePdf.file) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("share_pdf_button"),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share PDF")
                            }
                        }
                    }
                }
            }

            // 3. Snapshot Archiving Action
            item {
                EditorialCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            SectionEyebrow(text = "PRIVATE ON-DEVICE SNAPSHOTS")
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Android purges raw events after ~7 days. Archive snapshots locally so historical insights stay intact.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onArchiveSnapshot,
                        enabled = hasReadyReport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("archive_snapshot_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Archive Current Window Snapshot")
                    }
                }
            }

            // 4. Exported PDF History List
            if (exportedPdfs.isNotEmpty()) {
                item {
                    SectionEyebrow(text = "EXPORTED PDF REPORTS (${exportedPdfs.size})")
                }
                items(exportedPdfs, key = { "pdf_${it.id}" }) { pdf ->
                    EditorialCard(
                        onClick = { onLoadExistingPdf(pdf) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pdf.fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pdf.rangeLabel} · ${pdf.pageCount} pages · ${Formatters.formatBytes(pdf.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onSharePdf(File(pdf.internalFilePath)) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Share PDF",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeletePdf(pdf) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete PDF",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 5. Archived Snapshots List
            item {
                SectionEyebrow(text = "ARCHIVED USAGE SNAPSHOTS (${savedSnapshots.size})")
            }

            if (savedSnapshots.isEmpty()) {
                item {
                    EditorialCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "No archived snapshots yet. Tap Archive above to preserve today's telemetry locally.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(savedSnapshots, key = { "snap_${it.id}" }) { snap ->
                    EditorialCard(
                        onClick = { onOpenSnapshot(snap) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${snap.rangeLabel} · ${Formatters.formatDuration(snap.totalScreenTimeMs)}",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Top: ${snap.topAppName} · ${snap.unlockCount} unlocks · Focus ${snap.focusScore}/100",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Saved ${Formatters.formatDateTime(snap.createdAtMs)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteSnapshot(snap.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete snapshot",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    }
}
