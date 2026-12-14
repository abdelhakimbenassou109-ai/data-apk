package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.AppUsageDetail
import com.example.model.PdfSectionConfig
import com.example.model.UsageReportBundle
import com.example.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class GeneratedPdfResult(
    val file: File,
    val fileName: String,
    val pageCount: Int,
    val fileSizeBytes: Long
)

class PdfReportGenerator(private val context: Context) {

    companion object {
        private const val PAGE_WIDTH = 595
        private const val PAGE_HEIGHT = 842
        private const val MARGIN = 36f
        private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2f)
        private const val FOOTER_Y = PAGE_HEIGHT - 22f
        private const val MAX_BODY_Y = PAGE_HEIGHT - 44f
        private const val MAX_LOG_EVENTS = 800
    }

    // Editorial colors
    private val colorPaperBg = Color.parseColor("#FAF7F1")
    private val colorCardBg = Color.parseColor("#FFFFFF")
    private val colorOatBg = Color.parseColor("#F1ECE2")
    private val colorInk = Color.parseColor("#1E2621")
    private val colorMuted = Color.parseColor("#56625A")
    private val colorSage = Color.parseColor("#436450")
    private val colorSageDeep = Color.parseColor("#37523F")
    private val colorSageSoft = Color.parseColor("#DCE6DF")
    private val colorTerracotta = Color.parseColor("#C46D53")
    private val colorTerracottaSoft = Color.parseColor("#F6E1DA")
    private val colorOchre = Color.parseColor("#9C722F")
    private val colorRule = Color.parseColor("#DCD5C7")

    suspend fun generateReportPdf(
        bundle: UsageReportBundle,
        config: PdfSectionConfig
    ): GeneratedPdfResult = withContext(Dispatchers.Default) {
        val reportsDir = File(context.filesDir, "reports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeRange = bundle.rangeLabel.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_')
        val fileName = "ClearTrace_${safeRange}_$stamp.pdf"
        val outFile = File(reportsDir, fileName)

        val displayFont = runCatching {
            ResourcesCompat.getFont(context, R.font.fraunces)
        }.getOrNull() ?: Typeface.SERIF
        val bodyFont = runCatching {
            ResourcesCompat.getFont(context, R.font.plus_jakarta_sans)
        }.getOrNull() ?: Typeface.SANS_SERIF
        val monoFont = runCatching {
            ResourcesCompat.getFont(context, R.font.jetbrains_mono)
        }.getOrNull() ?: Typeface.MONOSPACE

        val doc = PdfDocument()
        var pageNum = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas = Canvas()
        var cursorY = MARGIN

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun startNewPage(sectionTag: String) {
            currentPage?.let { doc.finishPage(it) }
            pageNum++
            val info = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            currentPage = doc.startPage(info)
            canvas = currentPage!!.canvas

            // Subtle warm top header strip
            fillPaint.color = colorPaperBg
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), fillPaint)

            // Running header on pages > 1
            if (pageNum > 1) {
                textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textPaint.textSize = 8.5f
                textPaint.color = colorSageDeep
                canvas.drawText("CLEARTRACE TELEMETRY DOSSIER  ·  $sectionTag", MARGIN, 24f, textPaint)

                textPaint.typeface = monoFont
                textPaint.color = colorMuted
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(bundle.rangeLabel, PAGE_WIDTH - MARGIN, 24f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                strokePaint.color = colorRule
                canvas.drawLine(MARGIN, 30f, PAGE_WIDTH - MARGIN, 30f, strokePaint)
                cursorY = 46f
            } else {
                cursorY = MARGIN
            }

            // Footer
            strokePaint.color = colorRule
            canvas.drawLine(MARGIN, FOOTER_Y - 12f, PAGE_WIDTH - MARGIN, FOOTER_Y - 12f, strokePaint)
            textPaint.typeface = bodyFont
            textPaint.textSize = 8f
            textPaint.color = colorMuted
            canvas.drawText(
                "Generated locally on-device · ${Formatters.formatDateTime(System.currentTimeMillis())}",
                MARGIN,
                FOOTER_Y,
                textPaint
            )
            textPaint.textAlign = Paint.Align.RIGHT
            textPaint.typeface = monoFont
            canvas.drawText("Page $pageNum", PAGE_WIDTH - MARGIN, FOOTER_Y, textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }

        fun ensureSpace(neededHeight: Float, sectionTag: String) {
            if (cursorY + neededHeight > MAX_BODY_Y) {
                startNewPage(sectionTag)
            }
        }

        fun drawSectionHeading(title: String, subtitle: String? = null) {
            textPaint.typeface = Typeface.create(displayFont, Typeface.BOLD)
            textPaint.textSize = 15f
            textPaint.color = colorSageDeep
            canvas.drawText(title, MARGIN, cursorY + 13f, textPaint)
            cursorY += 19f
            if (!subtitle.isNullOrBlank()) {
                textPaint.typeface = bodyFont
                textPaint.textSize = 9f
                textPaint.color = colorMuted
                canvas.drawText(subtitle, MARGIN, cursorY + 8f, textPaint)
                cursorY += 14f
            }
            strokePaint.color = colorSageSoft
            strokePaint.strokeWidth = 1.2f
            canvas.drawLine(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY, strokePaint)
            strokePaint.strokeWidth = 0.8f
            cursorY += 10f
        }

        fun drawWrappedText(
            text: String,
            x: Float,
            maxWidth: Float,
            font: Typeface,
            size: Float,
            color: Int,
            lineHeight: Float
        ): Float {
            textPaint.typeface = font
            textPaint.textSize = size
            textPaint.color = color
            var y = cursorY
            val words = text.split(" ")
            var line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (textPaint.measureText(candidate) <= maxWidth) {
                    line = StringBuilder(candidate)
                } else {
                    canvas.drawText(line.toString(), x, y + size, textPaint)
                    y += lineHeight
                    line = StringBuilder(word)
                }
            }
            if (line.isNotEmpty()) {
                canvas.drawText(line.toString(), x, y + size, textPaint)
                y += lineHeight
            }
            return y
        }

        // =========================================================================
        // PAGE 1: MASTHEAD, DEVICE CONTEXT, KPIs & BEHAVIORAL INSIGHTS
        // =========================================================================
        startNewPage("Executive Summary")

        // Masthead banner card
        val headerRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 86f)
        fillPaint.color = colorSageDeep
        canvas.drawRoundRect(headerRect, 12f, 12f, fillPaint)

        textPaint.typeface = bodyFont
        textPaint.textSize = 8.5f
        textPaint.color = colorSageSoft
        canvas.drawText("CLEARTRACE  ·  ON-DEVICE DIGITAL TELEMETRY REPORT", MARGIN + 16f, cursorY + 20f, textPaint)

        textPaint.typeface = Typeface.create(displayFont, Typeface.BOLD)
        textPaint.textSize = 22f
        textPaint.color = Color.WHITE
        canvas.drawText("Phone Usage & Insight Dossier", MARGIN + 16f, cursorY + 46f, textPaint)

        textPaint.typeface = monoFont
        textPaint.textSize = 8.5f
        textPaint.color = Color.parseColor("#E3ECE6")
        val dateWindowStr = "${Formatters.formatShortDate(bundle.startMillis)} – ${Formatters.formatShortDate(bundle.endMillis)}  |  ${bundle.deviceSnapshot.manufacturer} ${bundle.deviceSnapshot.deviceModel} (Android ${bundle.deviceSnapshot.androidVersion})"
        canvas.drawText(truncateText(dateWindowStr, textPaint, CONTENT_WIDTH - 32f), MARGIN + 16f, cursorY + 68f, textPaint)
        cursorY += 98f

        if (config.includeExecutiveSummary) {
            drawSectionHeading(
                "Executive Telemetry Summary",
                "Extracted across ${bundle.appUsages.size} active packages and ${bundle.rawEvents.size} raw system events"
            )

            // 2 rows x 4 columns KPI grid
            val kpis = listOf(
                Triple("TOTAL SCREEN TIME", Formatters.formatDuration(bundle.totalScreenTimeMs), "Daily avg ${Formatters.formatDuration(bundle.dailyAverageScreenTimeMs)}"),
                Triple("DEVICE UNLOCKS", "${bundle.unlockCount}", "${bundle.screenOnCount} screen-on cycles"),
                Triple("APP LAUNCHES", "${bundle.totalLaunches}", "Avg ${Formatters.formatDurationPrecise(bundle.avgSessionMs)}/session"),
                Triple("FOCUS SCORE", "${bundle.focusScore} / 100", "Peak ${Formatters.formatHour(bundle.peakHour)}"),
                Triple("VISIBLE / FG SVC", Formatters.formatDuration(bundle.totalVisibleTimeMs), "Bg service ${Formatters.formatDuration(bundle.totalForegroundServiceMs)}"),
                Triple("LONGEST SESSION", Formatters.formatDurationPrecise(bundle.longestSessionMs), bundle.longestSessionAppName),
                Triple("NETWORK TRAFFIC", Formatters.formatBytes(bundle.totalNetworkBytes), "Wi-Fi ${Formatters.formatBytes(bundle.totalWifiBytes)}"),
                Triple("APP STORAGE", Formatters.formatBytes(bundle.totalAppStorageBytes), "Battery ${bundle.deviceSnapshot.batteryPercent}%")
            )

            val cardGap = 8f
            val cardW = (CONTENT_WIDTH - cardGap * 3f) / 4f
            val cardH = 58f
            for (row in 0..1) {
                for (col in 0..3) {
                    val idx = row * 4 + col
                    val (label, value, sub) = kpis[idx]
                    val left = MARGIN + col * (cardW + cardGap)
                    val top = cursorY + row * (cardH + cardGap)
                    val rect = RectF(left, top, left + cardW, top + cardH)

                    fillPaint.color = colorCardBg
                    canvas.drawRoundRect(rect, 8f, 8f, fillPaint)
                    strokePaint.color = colorRule
                    canvas.drawRoundRect(rect, 8f, 8f, strokePaint)

                    textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                    textPaint.textSize = 7f
                    textPaint.color = colorMuted
                    canvas.drawText(label, left + 8f, top + 14f, textPaint)

                    textPaint.typeface = Typeface.create(monoFont, Typeface.BOLD)
                    textPaint.textSize = 12.5f
                    textPaint.color = if (idx == 3) colorSageDeep else colorInk
                    canvas.drawText(truncateText(value, textPaint, cardW - 14f), left + 8f, top + 33f, textPaint)

                    textPaint.typeface = bodyFont
                    textPaint.textSize = 7.5f
                    textPaint.color = colorMuted
                    canvas.drawText(truncateText(sub, textPaint, cardW - 14f), left + 8f, top + 48f, textPaint)
                }
            }
            cursorY += (cardH * 2f) + cardGap + 14f
        }

        if (config.includeBehavioralInsights && bundle.insights.isNotEmpty()) {
            ensureSpace(140f, "Behavioral Insights")
            drawSectionHeading(
                "Behavioral & Usage Insights",
                "Automated telemetry synthesis across session rhythm, attention drivers, and resource footprint"
            )

            for (insight in bundle.insights) {
                ensureSpace(52f, "Behavioral Insights")
                val boxTop = cursorY
                val boxRect = RectF(MARGIN, boxTop, PAGE_WIDTH - MARGIN, boxTop + 44f)
                fillPaint.color = colorCardBg
                canvas.drawRoundRect(boxRect, 8f, 8f, fillPaint)
                strokePaint.color = colorRule
                canvas.drawRoundRect(boxRect, 8f, 8f, strokePaint)

                // Accent left bar
                fillPaint.color = when (insight.tone) {
                    com.example.model.InsightTone.ATTENTION -> colorTerracotta
                    com.example.model.InsightTone.POSITIVE -> colorSage
                    com.example.model.InsightTone.NEUTRAL -> colorOchre
                }
                canvas.drawRoundRect(
                    RectF(MARGIN, boxTop, MARGIN + 4f, boxTop + 44f),
                    2f,
                    2f,
                    fillPaint
                )

                textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textPaint.textSize = 9.5f
                textPaint.color = colorInk
                canvas.drawText(insight.title, MARGIN + 12f, boxTop + 15f, textPaint)

                textPaint.typeface = Typeface.create(monoFont, Typeface.BOLD)
                textPaint.textSize = 9.5f
                textPaint.color = colorSageDeep
                textPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(insight.headlineMetric, PAGE_WIDTH - MARGIN - 10f, boxTop + 15f, textPaint)
                textPaint.textAlign = Paint.Align.LEFT

                textPaint.typeface = bodyFont
                textPaint.textSize = 8.5f
                textPaint.color = colorMuted
                canvas.drawText(
                    truncateText(insight.description, textPaint, CONTENT_WIDTH - 24f),
                    MARGIN + 12f,
                    boxTop + 32f,
                    textPaint
                )
                cursorY += 50f
            }
            cursorY += 6f
        }

        // Device Hardware & OS Context strip
        ensureSpace(74f, "Device Snapshot")
        val dev = bundle.deviceSnapshot
        val devRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 58f)
        fillPaint.color = colorOatBg
        canvas.drawRoundRect(devRect, 8f, 8f, fillPaint)
        textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
        textPaint.textSize = 8.5f
        textPaint.color = colorSageDeep
        canvas.drawText("DEVICE & TELEMETRY EXTRACTION CONTEXT", MARGIN + 12f, cursorY + 16f, textPaint)

        textPaint.typeface = monoFont
        textPaint.textSize = 8f
        textPaint.color = colorInk
        val line1 = "Hardware: ${dev.manufacturer} ${dev.deviceModel} | Android ${dev.androidVersion} (API ${dev.sdkInt}) | Battery: ${dev.batteryPercent}% ${if (dev.isCharging) "(Charging)" else ""} · ${dev.batteryTemperatureC}°C"
        val line2 = "Internal Storage: ${Formatters.formatBytes(dev.internalStorageAvailableBytes)} free / ${Formatters.formatBytes(dev.internalStorageTotalBytes)} total | NetStats: ${if (dev.hasNetworkStatsAccess) "Full" else "Limited"} | StorageStats: ${if (dev.hasStorageStatsAccess) "Full" else "Limited"}"
        canvas.drawText(truncateText(line1, textPaint, CONTENT_WIDTH - 24f), MARGIN + 12f, cursorY + 33f, textPaint)
        canvas.drawText(truncateText(line2, textPaint, CONTENT_WIDTH - 24f), MARGIN + 12f, cursorY + 47f, textPaint)
        cursorY += 68f

        // =========================================================================
        // PAGE 2: VISUAL CHARTS (24H RHYTHM, DAILY TREND, CATEGORY BREAKDOWN)
        // =========================================================================
        if (config.includeVisualCharts) {
            startNewPage("Visual Analytics & Distributions")
            drawSectionHeading(
                "24-Hour Activity Rhythm",
                "Hourly screen time concentration across the day (Peak hour highlighted in terracotta)"
            )

            val chartH = 128f
            val chartRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + chartH)
            fillPaint.color = colorCardBg
            canvas.drawRoundRect(chartRect, 10f, 10f, fillPaint)
            strokePaint.color = colorRule
            canvas.drawRoundRect(chartRect, 10f, 10f, strokePaint)

            val maxHourMs = bundle.hourlyActivity.maxOfOrNull { it.screenTimeMs }?.coerceAtLeast(1L) ?: 1L
            val plotLeft = MARGIN + 14f
            val plotRight = PAGE_WIDTH - MARGIN - 14f
            val plotBottom = cursorY + chartH - 24f
            val plotTop = cursorY + 18f
            val plotH = plotBottom - plotTop
            val barSlotW = (plotRight - plotLeft) / 24f
            val barW = barSlotW * 0.62f

            bundle.hourlyActivity.forEachIndexed { idx, pt ->
                val ratio = (pt.screenTimeMs.toFloat() / maxHourMs.toFloat()).coerceIn(0f, 1f)
                val barH = (ratio * plotH).coerceAtLeast(if (pt.screenTimeMs > 0L) 3f else 1f)
                val left = plotLeft + idx * barSlotW + (barSlotW - barW) / 2f
                val top = plotBottom - barH
                fillPaint.color = if (idx == bundle.peakHour && pt.screenTimeMs > 0L) {
                    colorTerracotta
                } else if (pt.screenTimeMs > 0L) {
                    colorSage
                } else {
                    colorRule
                }
                canvas.drawRoundRect(RectF(left, top, left + barW, plotBottom), 2.5f, 2.5f, fillPaint)

                if (idx % 3 == 0) {
                    textPaint.typeface = monoFont
                    textPaint.textSize = 7f
                    textPaint.color = colorMuted
                    textPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText(String.format(Locale.US, "%02d", idx), left + barW / 2f, plotBottom + 13f, textPaint)
                }
            }
            textPaint.textAlign = Paint.Align.LEFT
            cursorY += chartH + 16f

            // Multi-day trend chart if > 1 day
            if (bundle.dailyUsage.size > 1) {
                ensureSpace(155f, "Daily Usage Trend")
                drawSectionHeading(
                    "Daily Screen Time Trend",
                    "Day-by-day foreground usage across ${bundle.dailyUsage.size} days"
                )
                val daysToDraw = bundle.dailyUsage.takeLast(14)
                val dChartH = 118f
                val dRect = RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + dChartH)
                fillPaint.color = colorCardBg
                canvas.drawRoundRect(dRect, 10f, 10f, fillPaint)
                strokePaint.color = colorRule
                canvas.drawRoundRect(dRect, 10f, 10f, strokePaint)

                val maxDayMs = daysToDraw.maxOfOrNull { it.screenTimeMs }?.coerceAtLeast(1L) ?: 1L
                val dLeft = MARGIN + 14f
                val dRight = PAGE_WIDTH - MARGIN - 14f
                val dBottom = cursorY + dChartH - 24f
                val dTop = cursorY + 20f
                val dPlotH = dBottom - dTop
                val slotW = (dRight - dLeft) / daysToDraw.size.coerceAtLeast(1)
                val dBarW = (slotW * 0.56f).coerceAtMost(28f)

                daysToDraw.forEachIndexed { idx, day ->
                    val ratio = (day.screenTimeMs.toFloat() / maxDayMs.toFloat()).coerceIn(0f, 1f)
                    val bH = (ratio * dPlotH).coerceAtLeast(if (day.screenTimeMs > 0L) 3f else 1f)
                    val left = dLeft + idx * slotW + (slotW - dBarW) / 2f
                    fillPaint.color = colorSageDeep
                    canvas.drawRoundRect(RectF(left, dBottom - bH, left + dBarW, dBottom), 3f, 3f, fillPaint)

                    textPaint.typeface = monoFont
                    textPaint.textSize = 6.5f
                    textPaint.color = colorMuted
                    textPaint.textAlign = Paint.Align.CENTER
                    val shortLbl = if (daysToDraw.size > 8) day.label.takeLast(2).trim() else day.label
                    canvas.drawText(shortLbl, left + dBarW / 2f, dBottom + 13f, textPaint)
                }
                textPaint.textAlign = Paint.Align.LEFT
                cursorY += dChartH + 16f
            }

            // Category Breakdown
            if (bundle.categoryBreakdowns.isNotEmpty()) {
                ensureSpace(140f, "Category Breakdown")
                drawSectionHeading(
                    "Category Distribution",
                    "Share of total foreground time and network bytes by app category"
                )
                for (cat in bundle.categoryBreakdowns.take(10)) {
                    ensureSpace(24f, "Category Distribution")
                    textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                    textPaint.textSize = 9f
                    textPaint.color = colorInk
                    canvas.drawText(cat.category.displayName, MARGIN, cursorY + 10f, textPaint)

                    textPaint.typeface = monoFont
                    textPaint.textSize = 8.5f
                    textPaint.color = colorMuted
                    textPaint.textAlign = Paint.Align.RIGHT
                    val catRight = "${Formatters.formatDuration(cat.totalScreenTimeMs)} (${cat.sharePercent.roundToInt()}%) · ${cat.appCount} apps · ${Formatters.formatBytes(cat.totalNetworkBytes)}"
                    canvas.drawText(catRight, PAGE_WIDTH - MARGIN, cursorY + 10f, textPaint)
                    textPaint.textAlign = Paint.Align.LEFT

                    val barTop = cursorY + 14f
                    fillPaint.color = colorOatBg
                    canvas.drawRoundRect(RectF(MARGIN, barTop, PAGE_WIDTH - MARGIN, barTop + 6f), 3f, 3f, fillPaint)
                    val fillW = CONTENT_WIDTH * (cat.sharePercent / 100f).coerceIn(0.01f, 1f)
                    fillPaint.color = if (cat == bundle.categoryBreakdowns.first()) colorTerracotta else colorSage
                    canvas.drawRoundRect(RectF(MARGIN, barTop, MARGIN + fillW, barTop + 6f), 3f, 3f, fillPaint)
                    cursorY += 25f
                }
            }
        }

        // =========================================================================
        // PAGE 3+: COMPLETE PER-APP TELEMETRY TABLE
        // =========================================================================
        val appsForPdf = if (config.includeSystemApps) {
            bundle.appUsages
        } else {
            bundle.appUsages.filterNot { it.isSystemApp }
        }

        if (config.includeFullAppTable && appsForPdf.isNotEmpty()) {
            startNewPage("Complete Application Telemetry")
            drawSectionHeading(
                "Full Application Telemetry (${appsForPdf.size} Apps)",
                "Screen time, visible & service duration, launch counts, standby bucket, network bytes, and storage footprint"
            )

            fun drawAppTableHeader() {
                fillPaint.color = colorSageDeep
                canvas.drawRoundRect(RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 20f), 4f, 4f, fillPaint)
                textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textPaint.textSize = 7.5f
                textPaint.color = Color.WHITE
                val y = cursorY + 13f
                canvas.drawText("#", MARGIN + 5f, y, textPaint)
                canvas.drawText("APPLICATION / PACKAGE", MARGIN + 22f, y, textPaint)
                canvas.drawText("SCREEN", MARGIN + 185f, y, textPaint)
                canvas.drawText("VIS / SVC", MARGIN + 240f, y, textPaint)
                canvas.drawText("LAUNCH", MARGIN + 302f, y, textPaint)
                if (config.includeNetworkAndStorage) {
                    canvas.drawText("WIFI / CELL", MARGIN + 345f, y, textPaint)
                    canvas.drawText("STORAGE", MARGIN + 432f, y, textPaint)
                } else {
                    canvas.drawText("BUCKET", MARGIN + 350f, y, textPaint)
                    canvas.drawText("AVG SESS", MARGIN + 432f, y, textPaint)
                }
                cursorY += 24f
            }

            drawAppTableHeader()

            appsForPdf.forEachIndexed { index, app ->
                if (cursorY + 26f > MAX_BODY_Y) {
                    startNewPage("Complete Application Telemetry (cont.)")
                    drawAppTableHeader()
                }
                drawAppTableRow(
                    index = index + 1,
                    app = app,
                    topY = cursorY,
                    canvas = canvas,
                    fillPaint = fillPaint,
                    strokePaint = strokePaint,
                    textPaint = textPaint,
                    bodyFont = bodyFont,
                    monoFont = monoFont,
                    includeNetworkAndStorage = config.includeNetworkAndStorage
                )
                cursorY += 25f
            }
        }

        // =========================================================================
        // FINAL PAGES: RAW TIMESTAMPED EVENT STREAM
        // =========================================================================
        if (config.includeRawEventLog && bundle.rawEvents.isNotEmpty()) {
            startNewPage("Raw System Event Log")
            val eventsToPrint = bundle.rawEvents.take(MAX_LOG_EVENTS)
            drawSectionHeading(
                "Timestamped System Event Log",
                "Showing ${eventsToPrint.size} most recent events out of ${bundle.rawEvents.size} total extracted UsageEvents"
            )

            // Event type count summary pills
            val typeCounts = bundle.rawEvents.groupingBy { it.eventType }.eachCount()
                .entries.sortedByDescending { it.value }.take(6)
            var pillX = MARGIN
            for ((evType, count) in typeCounts) {
                val pillText = "${evType.label}: $count"
                textPaint.typeface = monoFont
                textPaint.textSize = 7.5f
                val w = textPaint.measureText(pillText) + 14f
                if (pillX + w > PAGE_WIDTH - MARGIN) break
                fillPaint.color = colorOatBg
                canvas.drawRoundRect(RectF(pillX, cursorY, pillX + w, cursorY + 18f), 5f, 5f, fillPaint)
                textPaint.color = colorInk
                canvas.drawText(pillText, pillX + 7f, cursorY + 12f, textPaint)
                pillX += w + 6f
            }
            cursorY += 26f

            fun drawEventHeader() {
                fillPaint.color = colorSageDeep
                canvas.drawRoundRect(RectF(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 18f), 4f, 4f, fillPaint)
                textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textPaint.textSize = 7.5f
                textPaint.color = Color.WHITE
                val y = cursorY + 12f
                canvas.drawText("TIMESTAMP", MARGIN + 6f, y, textPaint)
                canvas.drawText("EVENT TYPE", MARGIN + 106f, y, textPaint)
                canvas.drawText("APPLICATION", MARGIN + 225f, y, textPaint)
                canvas.drawText("CLASS / PACKAGE", MARGIN + 360f, y, textPaint)
                cursorY += 21f
            }

            drawEventHeader()

            eventsToPrint.forEachIndexed { idx, ev ->
                if (cursorY + 15f > MAX_BODY_Y) {
                    startNewPage("Raw System Event Log (cont.)")
                    drawEventHeader()
                }
                if (idx % 2 == 0) {
                    fillPaint.color = colorCardBg
                    canvas.drawRect(MARGIN, cursorY, PAGE_WIDTH - MARGIN, cursorY + 14f, fillPaint)
                }
                textPaint.typeface = monoFont
                textPaint.textSize = 7f
                textPaint.color = colorMuted
                canvas.drawText(Formatters.formatDateTime(ev.timestampMs), MARGIN + 6f, cursorY + 10f, textPaint)

                textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
                textPaint.color = when (ev.eventType) {
                    com.example.model.UsageEventType.UNLOCKED -> colorTerracotta
                    com.example.model.UsageEventType.APP_RESUMED -> colorSageDeep
                    else -> colorInk
                }
                canvas.drawText(truncateText(ev.eventType.label, textPaint, 114f), MARGIN + 106f, cursorY + 10f, textPaint)

                textPaint.typeface = bodyFont
                textPaint.color = colorInk
                canvas.drawText(truncateText(ev.appName, textPaint, 128f), MARGIN + 225f, cursorY + 10f, textPaint)

                textPaint.typeface = monoFont
                textPaint.color = colorMuted
                val detail = ev.className.substringAfterLast('.').ifBlank { ev.packageName }
                canvas.drawText(truncateText(detail, textPaint, 155f), MARGIN + 360f, cursorY + 10f, textPaint)

                cursorY += 14.5f
            }
        }

        currentPage?.let { doc.finishPage(it) }

        FileOutputStream(outFile).use { fos ->
            doc.writeTo(fos)
        }
        doc.close()

        GeneratedPdfResult(
            file = outFile,
            fileName = fileName,
            pageCount = pageNum,
            fileSizeBytes = outFile.length()
        )
    }

    private fun drawAppTableRow(
        index: Int,
        app: AppUsageDetail,
        topY: Float,
        canvas: Canvas,
        fillPaint: Paint,
        strokePaint: Paint,
        textPaint: Paint,
        bodyFont: Typeface,
        monoFont: Typeface,
        includeNetworkAndStorage: Boolean
    ) {
        if (index % 2 == 1) {
            fillPaint.color = colorCardBg
            canvas.drawRect(MARGIN, topY, PAGE_WIDTH - MARGIN, topY + 24f, fillPaint)
        }
        strokePaint.color = colorRule
        canvas.drawLine(MARGIN, topY + 24f, PAGE_WIDTH - MARGIN, topY + 24f, strokePaint)

        textPaint.typeface = monoFont
        textPaint.textSize = 7.5f
        textPaint.color = colorMuted
        canvas.drawText("$index", MARGIN + 5f, topY + 11f, textPaint)

        textPaint.typeface = Typeface.create(bodyFont, Typeface.BOLD)
        textPaint.textSize = 8.2f
        textPaint.color = colorInk
        canvas.drawText(truncateText(app.appName, textPaint, 155f), MARGIN + 22f, topY + 10f, textPaint)

        textPaint.typeface = monoFont
        textPaint.textSize = 6.5f
        textPaint.color = colorMuted
        canvas.drawText(
            truncateText("${app.packageName} · ${app.category.displayName}", textPaint, 155f),
            MARGIN + 22f,
            topY + 20f,
            textPaint
        )

        textPaint.typeface = Typeface.create(monoFont, Typeface.BOLD)
        textPaint.textSize = 8f
        textPaint.color = colorSageDeep
        canvas.drawText(Formatters.formatDuration(app.screenTimeMs), MARGIN + 185f, topY + 14f, textPaint)

        textPaint.typeface = monoFont
        textPaint.textSize = 7f
        textPaint.color = colorMuted
        canvas.drawText(Formatters.formatDuration(app.visibleTimeMs), MARGIN + 240f, topY + 10f, textPaint)
        canvas.drawText("Svc ${Formatters.formatDuration(app.foregroundServiceMs)}", MARGIN + 240f, topY + 20f, textPaint)

        textPaint.textSize = 8f
        textPaint.color = colorInk
        canvas.drawText("${app.launchCount}x", MARGIN + 302f, topY + 10f, textPaint)
        textPaint.textSize = 6.5f
        textPaint.color = colorMuted
        canvas.drawText(Formatters.formatDuration(app.avgSessionMs), MARGIN + 302f, topY + 20f, textPaint)

        if (includeNetworkAndStorage) {
            canvas.drawText("W: ${Formatters.formatBytes(app.totalWifiBytes)}", MARGIN + 345f, topY + 10f, textPaint)
            canvas.drawText("M: ${Formatters.formatBytes(app.totalMobileBytes)}", MARGIN + 345f, topY + 20f, textPaint)

            canvas.drawText(Formatters.formatBytes(app.totalStorageBytes), MARGIN + 432f, topY + 10f, textPaint)
            canvas.drawText(app.standbyBucket.displayName, MARGIN + 432f, topY + 20f, textPaint)
        } else {
            canvas.drawText(app.standbyBucket.displayName, MARGIN + 350f, topY + 14f, textPaint)
            canvas.drawText(Formatters.formatDurationPrecise(app.avgSessionMs), MARGIN + 432f, topY + 14f, textPaint)
        }
    }

    suspend fun renderPdfPreviewPages(file: File, maxPages: Int = 8): List<Bitmap> =
        withContext(Dispatchers.IO) {
            if (!file.exists()) return@withContext emptyList()
            val bitmaps = mutableListOf<Bitmap>()
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = minOf(renderer.pageCount, maxPages)
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val width = 760
                                val height = (width * page.height.toFloat() / page.width.toFloat()).roundToInt()
                                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bitmaps.add(bmp)
                            }
                        }
                    }
                }
            }
            bitmaps
        }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end.coerceAtLeast(1)) + "…"
    }
}
