package com.example.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.core.engine.PdfLayoutModel
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RegisterRow
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.Report33Row
import com.example.core.model.TableLayoutConfig
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.ceil

/**
 * Generates A4 landscape PDFs for Register and 33 kV Report (B12) using Android PdfDocument
 * and system fonts via StaticLayout so Hindi/Devanagari headers and wrapped cells render crisply.
 */
object PdfReportGenerator {

    private val pageW = PdfLayoutModel.A4_LANDSCAPE_WIDTH_PT
    private val pageH = PdfLayoutModel.A4_LANDSCAPE_HEIGHT_PT
    private val marginH = PdfLayoutModel.MARGIN_H_PT
    private val marginTop = PdfLayoutModel.MARGIN_TOP_PT
    private val marginBottom = PdfLayoutModel.MARGIN_BOTTOM_PT
    private val tableW = PdfLayoutModel.PRINTABLE_WIDTH_PT

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(100, 116, 139)
        style = Paint.Style.STROKE
        strokeWidth = 0.6f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textRegular = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(15, 23, 42)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textSize = 7.4f
    }
    private val textBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(15, 23, 42)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textSize = 7.6f
    }
    private val textMuted = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(71, 85, 105)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        textSize = 6.8f
    }

    private sealed class RegDrawItem {
        data class BlockHeader(val heading: String, val bgColor: Int, val fgColor: Int) : RegDrawItem()
        data class BlockNote(val note: String) : RegDrawItem()
        data class DataRow(val row: RegisterRow, val isAlt: Boolean) : RegDrawItem()
    }

    fun writeRegisterPdf(
        date: String,
        blocks: List<RegisterBlock>,
        feeders: List<FeederRow>,
        output: OutputStream,
        titleOverride: String = "",
        registerHeaders: List<RegisterHeaderConfig> = emptyList(),
        customRegisterColumns: List<CustomRegisterColumnConfig> = emptyList(),
        layout: TableLayoutConfig? = null,
        summaryText: String = ""
    ) {
        val resolvedBlocks = PdfLayoutModel.resolveRegisterPdfBlocks(blocks, feeders)
        val cols = PdfLayoutModel.computeRegisterPdfColumns(registerHeaders, customRegisterColumns, tableW, layout)
        val showHeading = layout?.showBlockHeading ?: true
        val showNotes = layout?.showNotes ?: true

        val blockPalette = listOf(
            Color.rgb(219, 234, 254) to Color.rgb(30, 58, 138),
            Color.rgb(209, 250, 229) to Color.rgb(6, 95, 70),
            Color.rgb(254, 243, 199) to Color.rgb(146, 64, 14),
            Color.rgb(255, 228, 230) to Color.rgb(159, 18, 57),
            Color.rgb(237, 233, 254) to Color.rgb(91, 33, 182),
            Color.rgb(207, 250, 254) to Color.rgb(21, 94, 117)
        )

        val items = mutableListOf<RegDrawItem>()
        resolvedBlocks.forEachIndexed { idx, block ->
            val (bg, fg) = blockPalette[idx % blockPalette.size]
            if (showHeading) {
                items.add(RegDrawItem.BlockHeader(block.heading, bg, fg))
            }
            if (showNotes && block.note.isNotBlank()) {
                items.add(RegDrawItem.BlockNote(block.note))
            }
            block.rows.forEachIndexed { rIdx, r ->
                items.add(RegDrawItem.DataRow(r, isAlt = rIdx % 2 == 1))
            }
        }

        val titleBlockH = 26f
        val groupHeaderH = 19f
        val subHeaderH = 24f
        val headerTotalH = groupHeaderH + subHeaderH
        val maxContentY = pageH - marginBottom - 14f
        val firstRowStartY = marginTop + titleBlockH + headerTotalH
        val usableBodyH = maxContentY - firstRowStartY

        // Paginate while avoiding orphaned block headings/notes at bottom of a page
        val pages = mutableListOf<List<RegDrawItem>>()
        var currentPage = mutableListOf<RegDrawItem>()
        var yUsed = 0f

        var i = 0
        while (i < items.size) {
            val item = items[i]
            val h = measureRegItemHeight(item, cols)
            // Peek ahead for header + note + first row cohesion
            var keepGroupH = h
            if (item is RegDrawItem.BlockHeader) {
                var peek = i + 1
                if (peek < items.size && items[peek] is RegDrawItem.BlockNote) {
                    keepGroupH += measureRegItemHeight(items[peek], cols)
                    peek++
                }
                if (peek < items.size && items[peek] is RegDrawItem.DataRow) {
                    keepGroupH += measureRegItemHeight(items[peek], cols)
                }
            }

            if (currentPage.isNotEmpty() && (yUsed + keepGroupH > usableBodyH)) {
                pages.add(currentPage)
                currentPage = mutableListOf()
                yUsed = 0f
            }
            currentPage.add(item)
            yUsed += h
            i++
        }
        if (currentPage.isNotEmpty() || pages.isEmpty()) {
            pages.add(currentPage)
        }

        val doc = PdfDocument()
        try {
            val totalPages = pages.size
            pages.forEachIndexed { pIdx, pageItems ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                // Title bar
                drawTextBox(
                    canvas = canvas,
                    text = titleOverride.ifBlank { "132/33 kV Substation Register" },
                    x = marginH,
                    y = marginTop,
                    w = tableW * 0.7f,
                    h = 20f,
                    paint = TextPaint(textBold).apply { textSize = 11.5f },
                    align = Layout.Alignment.ALIGN_NORMAL,
                    padH = 0f,
                    padV = 0f
                )
                drawTextBox(
                    canvas = canvas,
                    text = "Dated: $date",
                    x = marginH + tableW * 0.7f,
                    y = marginTop,
                    w = tableW * 0.3f,
                    h = 20f,
                    paint = TextPaint(textBold).apply { textSize = 9.5f },
                    align = Layout.Alignment.ALIGN_OPPOSITE,
                    padH = 0f,
                    padV = 0f
                )

                // Repeating two-level header
                val headerY = marginTop + titleBlockH
                drawRegisterHeader(canvas, headerY, groupHeaderH, subHeaderH, cols)

                // Rows
                var y = headerY + headerTotalH
                for (item in pageItems) {
                    val h = measureRegItemHeight(item, cols)
                    when (item) {
                        is RegDrawItem.BlockHeader -> {
                            fillRect(canvas, marginH, y, tableW, h, item.bgColor)
                            strokeRect(canvas, marginH, y, tableW, h)
                            drawTextBox(
                                canvas, item.heading, marginH, y, tableW, h,
                                TextPaint(textBold).apply { color = item.fgColor; textSize = 7.8f },
                                Layout.Alignment.ALIGN_NORMAL, padH = 5f, padV = 2f
                            )
                        }
                        is RegDrawItem.BlockNote -> {
                            fillRect(canvas, marginH, y, tableW, h, Color.rgb(255, 251, 235))
                            strokeRect(canvas, marginH, y, tableW, h)
                            drawTextBox(
                                canvas, "NOTE: ${item.note}", marginH, y, tableW, h,
                                TextPaint(textRegular).apply { color = Color.rgb(146, 64, 14); textSize = 7.0f },
                                Layout.Alignment.ALIGN_NORMAL, padH = 5f, padV = 2f
                            )
                        }
                        is RegDrawItem.DataRow -> {
                            val bg = if (item.isAlt) Color.rgb(248, 250, 252) else Color.WHITE
                            fillRect(canvas, marginH, y, tableW, h, bg)
                            var x = marginH
                            for (col in cols) {
                                val cw = col.widthPt
                                val v = regRowValue(item.row, col.key)
                                strokeRect(canvas, x, y, cw, h)
                                val paint = if (col.isBold) {
                                    TextPaint(textBold).apply { textSize = 7.0f }
                                } else {
                                    TextPaint(textRegular).apply { textSize = 6.9f }
                                }
                                drawTextBox(
                                    canvas, v, x, y, cw, h, paint,
                                    Layout.Alignment.ALIGN_CENTER, padH = 2f, padV = 2f
                                )
                                x += cw
                            }
                        }
                    }
                    y += h
                }

                // Footer: Page x of y bottom right
                drawPageFooter(canvas, pIdx + 1, totalPages)
                doc.finishPage(page)
            }
            appendSummaryPageIfNeeded(doc, summaryText, startPageNumber = totalPages + 1)
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    fun writeReport33Pdf(
        date: String,
        rows: List<Report33Row>,
        headers: List<Report33HeaderConfig>,
        output: OutputStream,
        titleOverride: String = "",
        extraColumns: List<com.example.core.model.ExtraColumnConfig> = emptyList(),
        layout: TableLayoutConfig? = null,
        summaryText: String = ""
    ) {
        val cols = PdfLayoutModel.computeReport33PdfColumns(headers, tableW, extraColumns, layout)
        val titleBlockH = 38f
        val headerH = 28f
        val maxContentY = pageH - marginBottom - 14f
        val usableBodyH = maxContentY - (marginTop + titleBlockH + headerH)

        // Pre-measure all rows and paginate
        val rowHeights = rows.map { measureReport33RowHeight(it, cols) }
        val pages = mutableListOf<List<Int>>()
        var cur = mutableListOf<Int>()
        var yUsed = 0f
        rows.indices.forEach { idx ->
            val rh = rowHeights[idx]
            if (cur.isNotEmpty() && yUsed + rh > usableBodyH) {
                pages.add(cur)
                cur = mutableListOf()
                yUsed = 0f
            }
            cur.add(idx)
            yUsed += rh
        }
        if (cur.isNotEmpty() || pages.isEmpty()) {
            pages.add(cur)
        }

        val doc = PdfDocument()
        try {
            val totalPages = pages.size
            pages.forEachIndexed { pIdx, rowIndices ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pIdx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                // Title (per B12)
                drawTextBox(
                    canvas = canvas,
                    text = titleOverride.ifBlank { PdfLayoutModel.REPORT33_PDF_TITLE },
                    x = marginH,
                    y = marginTop,
                    w = tableW,
                    h = 20f,
                    paint = TextPaint(textBold).apply { textSize = 11.2f },
                    align = Layout.Alignment.ALIGN_CENTER,
                    padH = 0f,
                    padV = 0f
                )
                drawTextBox(
                    canvas = canvas,
                    text = "Dated: $date",
                    x = marginH,
                    y = marginTop + 18f,
                    w = tableW,
                    h = 16f,
                    paint = TextPaint(textBold).apply { textSize = 9.0f },
                    align = Layout.Alignment.ALIGN_OPPOSITE,
                    padH = 0f,
                    padV = 0f
                )

                // Repeating Header
                val headerY = marginTop + titleBlockH
                var hx = marginH
                for (col in cols) {
                    fillRect(canvas, hx, headerY, col.widthPt, headerH, Color.rgb(226, 232, 240))
                    strokeRect(canvas, hx, headerY, col.widthPt, headerH)
                    drawTextBox(
                        canvas, col.label, hx, headerY, col.widthPt, headerH,
                        TextPaint(textBold).apply { textSize = 7.8f },
                        Layout.Alignment.ALIGN_CENTER, padH = 3f, padV = 2f
                    )
                    hx += col.widthPt
                }

                // Rows
                var y = headerY + headerH
                rowIndices.forEachIndexed { posInPage, rowIdx ->
                    val row = rows[rowIdx]
                    val rh = rowHeights[rowIdx]
                    val bg = if (posInPage % 2 == 1) Color.rgb(248, 250, 252) else Color.WHITE
                    fillRect(canvas, marginH, y, tableW, rh, bg)
                    var cx = marginH
                    for (col in cols) {
                        strokeRect(canvas, cx, y, col.widthPt, rh)
                        val value = report33CellValue(row, col.id)
                        val align = when (col.id) {
                            "feederDisplay", "reason", "remarks" -> Layout.Alignment.ALIGN_NORMAL
                            else -> Layout.Alignment.ALIGN_CENTER
                        }
                        val paint = when (col.id) {
                            "actualSupply", "feederDisplay" -> TextPaint(textBold).apply { textSize = 7.8f }
                            else -> TextPaint(textRegular).apply { textSize = 7.7f }
                        }
                        drawTextBox(
                            canvas, value, cx, y, col.widthPt, rh,
                            paint, align, padH = 4f, padV = 3f
                        )
                        cx += col.widthPt
                    }
                    y += rh
                }

                if (rows.isEmpty()) {
                    strokeRect(canvas, marginH, headerY + headerH, tableW, 28f)
                    drawTextBox(
                        canvas, "No 33 kV feeders to display", marginH, headerY + headerH, tableW, 28f,
                        TextPaint(textMuted).apply { textSize = 8.5f },
                        Layout.Alignment.ALIGN_CENTER, padH = 4f, padV = 4f
                    )
                }

                drawPageFooter(canvas, pIdx + 1, totalPages)
                doc.finishPage(page)
            }
            appendSummaryPageIfNeeded(doc, summaryText, startPageNumber = totalPages + 1)
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    private fun appendSummaryPageIfNeeded(
        doc: PdfDocument,
        summaryText: String,
        startPageNumber: Int
    ) {
        val clean = summaryText.trim()
        if (clean.isEmpty()) return
        val paint = TextPaint(textRegular).apply { textSize = 8.8f }
        val lines = clean.split('\n')
        val maxContentY = pageH - marginBottom - 16f
        val lineH = 12.2f
        val startY = marginTop + 26f
        val linesPerPage = ((maxContentY - startY) / lineH).toInt().coerceAtLeast(10)
        val chunks = lines.chunked(linesPerPage)
        chunks.forEachIndexed { idx, chunk ->
            val pageNo = startPageNumber + idx
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create()
            val page = doc.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            drawTextBox(
                canvas = canvas,
                text = if (idx == 0) "SUMMARY NOTES" else "SUMMARY NOTES (cont.)",
                x = marginH,
                y = marginTop,
                w = tableW,
                h = 18f,
                paint = TextPaint(textBold).apply { textSize = 10.2f },
                align = Layout.Alignment.ALIGN_NORMAL,
                padH = 0f,
                padV = 0f
            )
            val boxH = (chunk.size * lineH + 14f).coerceAtMost(maxContentY - startY)
            fillRect(canvas, marginH, startY - 4f, tableW, boxH, Color.rgb(248, 250, 252))
            strokeRect(canvas, marginH, startY - 4f, tableW, boxH)
            drawTextBox(
                canvas = canvas,
                text = chunk.joinToString("\n"),
                x = marginH,
                y = startY,
                w = tableW,
                h = boxH,
                paint = paint,
                align = Layout.Alignment.ALIGN_NORMAL,
                padH = 8f,
                padV = 4f
            )
            drawPageFooter(canvas, pageNo, startPageNumber + chunks.size - 1)
            doc.finishPage(page)
        }
    }

    fun writeRegisterPdfToCache(
        context: Context,
        date: String,
        blocks: List<RegisterBlock>,
        feeders: List<FeederRow>,
        titleOverride: String = "",
        registerHeaders: List<RegisterHeaderConfig> = emptyList(),
        customRegisterColumns: List<CustomRegisterColumnConfig> = emptyList(),
        layout: TableLayoutConfig? = null,
        summaryText: String = ""
    ): File {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(dir, PdfLayoutModel.registerPdfFileName(date))
        FileOutputStream(file).use { out ->
            writeRegisterPdf(
                date = date,
                blocks = blocks,
                feeders = feeders,
                output = out,
                titleOverride = titleOverride,
                registerHeaders = registerHeaders,
                customRegisterColumns = customRegisterColumns,
                layout = layout,
                summaryText = summaryText
            )
        }
        return file
    }

    fun writeReport33PdfToCache(
        context: Context,
        date: String,
        rows: List<Report33Row>,
        headers: List<Report33HeaderConfig>,
        titleOverride: String = "",
        extraColumns: List<com.example.core.model.ExtraColumnConfig> = emptyList(),
        layout: TableLayoutConfig? = null,
        summaryText: String = ""
    ): File {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(dir, PdfLayoutModel.report33PdfFileName(date))
        FileOutputStream(file).use { out ->
            writeReport33Pdf(date, rows, headers, out, titleOverride = titleOverride, extraColumns = extraColumns, layout = layout, summaryText = summaryText)
        }
        return file
    }

    private fun drawRegisterHeader(
        canvas: Canvas,
        y: Float,
        groupH: Float,
        subH: Float,
        cols: List<PdfLayoutModel.RegisterPdfColumnSpec>
    ) {
        val headerBg = Color.rgb(226, 232, 240)
        val subBg = Color.rgb(241, 245, 249)
        val hTotal = groupH + subH
        val hPaint = TextPaint(textBold).apply { textSize = 7.0f }
        val sPaint = TextPaint(textBold).apply { textSize = 6.5f }

        var x = marginH
        var idx = 0
        while (idx < cols.size) {
            val col = cols[idx]
            if (col.groupKey.isEmpty()) {
                fillRect(canvas, x, y, col.widthPt, hTotal, headerBg)
                strokeRect(canvas, x, y, col.widthPt, hTotal)
                drawTextBox(canvas, col.label, x, y, col.widthPt, hTotal, sPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
                x += col.widthPt
                idx++
            } else {
                var end = idx + 1
                var grpW = col.widthPt
                while (end < cols.size && cols[end].groupKey == col.groupKey) {
                    grpW += cols[end].widthPt
                    end++
                }
                fillRect(canvas, x, y, grpW, groupH, headerBg)
                strokeRect(canvas, x, y, grpW, groupH)
                drawTextBox(canvas, col.groupLabel, x, y, grpW, groupH, hPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
                var sx = x
                for (k in idx until end) {
                    val sc = cols[k]
                    fillRect(canvas, sx, y + groupH, sc.widthPt, subH, subBg)
                    strokeRect(canvas, sx, y + groupH, sc.widthPt, subH)
                    drawTextBox(canvas, sc.label, sx, y + groupH, sc.widthPt, subH, sPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
                    sx += sc.widthPt
                }
                x += grpW
                idx = end
            }
        }
    }

    private fun regRowValue(r: RegisterRow, key: String): String = when {
        key == "cb" -> r.cbDisplay
        key == "tripSe" -> r.trip?.se.orEmpty()
        key == "tripTak" -> r.trip?.tak.orEmpty()
        key == "tripDur" -> r.trip?.dur.orEmpty()
        key == "tripFlag" -> r.trip?.flag.orEmpty()
        key == "bdSe" -> r.bd?.se.orEmpty()
        key == "bdTak" -> r.bd?.tak.orEmpty()
        key == "bdDur" -> r.bd?.dur.orEmpty()
        key == "bdReason" -> r.bd?.reason.orEmpty()
        key == "sdSe" -> r.sd?.se.orEmpty()
        key == "sdTak" -> r.sd?.tak.orEmpty()
        key == "sdDur" -> r.sd?.dur.orEmpty()
        key == "sdReason" -> r.sd?.reason.orEmpty()
        key == "roSe" -> r.ro?.se.orEmpty()
        key == "roTak" -> r.ro?.tak.orEmpty()
        key == "roDur" -> r.ro?.dur.orEmpty()
        key == "roType" -> r.ro?.type.orEmpty()
        key == "roReason" -> r.ro?.reason.orEmpty()
        key == "totalWithRo" -> r.totalWithRo
        key == "totalWithoutRo" -> r.totalWithoutRo
        key == "usefulSupply" -> r.usefulSupply
        key.startsWith("custom:") -> r.customValues[key.removePrefix("custom:")].orEmpty()
        else -> ""
    }

    private fun measureRegItemHeight(
        item: RegDrawItem,
        cols: List<PdfLayoutModel.RegisterPdfColumnSpec>
    ): Float = when (item) {
        is RegDrawItem.BlockHeader -> {
            val l = buildLayout(item.heading, TextPaint(textBold).apply { textSize = 7.8f }, (tableW - 10f).toInt(), Layout.Alignment.ALIGN_NORMAL)
            maxOf(17f, l.height + 6f)
        }
        is RegDrawItem.BlockNote -> {
            val l = buildLayout("NOTE: ${item.note}", TextPaint(textRegular).apply { textSize = 7.0f }, (tableW - 10f).toInt(), Layout.Alignment.ALIGN_NORMAL)
            maxOf(15f, l.height + 6f)
        }
        is RegDrawItem.DataRow -> {
            var maxH = 18f
            for (col in cols) {
                val v = regRowValue(item.row, col.key)
                if (v.isNotEmpty()) {
                    val innerW = (col.widthPt - 4f).toInt().coerceAtLeast(8)
                    val l = buildLayout(v, TextPaint(textRegular).apply { textSize = 6.9f }, innerW, Layout.Alignment.ALIGN_CENTER)
                    maxH = maxOf(maxH, l.height + 6f)
                }
            }
            maxH
        }
    }

    private fun report33CellValue(row: Report33Row, colId: String): String = when {
        colId == "substation" -> row.substation
        colId == "feederDisplay" -> row.feederDisplay
        colId == "scheduledSupply" -> row.scheduledSupply
        colId == "actualSupply" -> row.actualSupply
        colId == "compensated" -> row.compensated
        colId == "reason" -> row.reason
        colId == "remarks" -> row.remarks
        colId.startsWith("extra:") -> row.customValues[colId.removePrefix("extra:")].orEmpty()
        else -> ""
    }

    private fun measureReport33RowHeight(
        row: Report33Row,
        cols: List<PdfLayoutModel.Report33ColumnSpec>
    ): Float {
        var maxH = 22f
        val paint = TextPaint(textRegular).apply { textSize = 7.7f }
        for (col in cols) {
            val value = report33CellValue(row, col.id)
            if (value.isNotEmpty()) {
                val innerW = (col.widthPt - 8f).toInt().coerceAtLeast(12)
                val l = buildLayout(value, paint, innerW, Layout.Alignment.ALIGN_NORMAL)
                maxH = maxOf(maxH, l.height + 8f)
            }
        }
        return maxH
    }

    private fun drawPageFooter(canvas: Canvas, pageNumber: Int, totalPages: Int) {
        val footer = PdfLayoutModel.formatPageFooter(pageNumber, totalPages)
        drawTextBox(
            canvas = canvas,
            text = footer,
            x = marginH,
            y = pageH - marginBottom + 2f,
            w = tableW,
            h = 14f,
            paint = textMuted,
            align = Layout.Alignment.ALIGN_OPPOSITE,
            padH = 0f,
            padV = 0f
        )
    }

    private fun fillRect(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        fillPaint.color = color
        canvas.drawRect(x, y, x + w, y + h, fillPaint)
    }

    private fun strokeRect(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
        canvas.drawRect(x, y, x + w, y + h, borderPaint)
    }

    private fun drawTextBox(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        paint: TextPaint,
        align: Layout.Alignment,
        padH: Float,
        padV: Float
    ) {
        if (text.isEmpty()) return
        val innerW = ceil((w - padH * 2f).toDouble()).toInt().coerceAtLeast(4)
        val layout = buildLayout(text, paint, innerW, align)
        val drawY = y + padV + ((h - padV * 2f - layout.height) / 2f).coerceAtLeast(0f)
        canvas.save()
        canvas.clipRect(x, y, x + w, y + h)
        canvas.translate(x + padH, drawY)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        widthPx: Int,
        align: Layout.Alignment
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(4))
        .setAlignment(align)
        .setIncludePad(false)
        .setLineSpacing(0f, 1.1f)
        .build()
}
