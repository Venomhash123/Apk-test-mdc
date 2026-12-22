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
import com.example.core.model.FeederRow
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterRow
import com.example.core.model.Report33HeaderConfig
import com.example.core.model.Report33Row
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
        titleOverride: String = ""
    ) {
        val resolvedBlocks = PdfLayoutModel.resolveRegisterPdfBlocks(blocks, feeders)
        val colW = PdfLayoutModel.registerExactWidthsPt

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
            items.add(RegDrawItem.BlockHeader(block.heading, bg, fg))
            if (block.note.isNotBlank()) {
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
            val h = measureRegItemHeight(item, colW)
            // Peek ahead for header + note + first row cohesion
            var keepGroupH = h
            if (item is RegDrawItem.BlockHeader) {
                var peek = i + 1
                if (peek < items.size && items[peek] is RegDrawItem.BlockNote) {
                    keepGroupH += measureRegItemHeight(items[peek], colW)
                    peek++
                }
                if (peek < items.size && items[peek] is RegDrawItem.DataRow) {
                    keepGroupH += measureRegItemHeight(items[peek], colW)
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

                // Repeating two-level Hindi header
                val headerY = marginTop + titleBlockH
                drawRegisterHeader(canvas, headerY, groupHeaderH, subHeaderH, colW)

                // Rows
                var y = headerY + headerTotalH
                for (item in pageItems) {
                    val h = measureRegItemHeight(item, colW)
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
                            val values = regRowValues(item.row)
                            var x = marginH
                            values.forEachIndexed { cIdx, v ->
                                val cw = colW[cIdx]
                                strokeRect(canvas, x, y, cw, h)
                                val paint = when (cIdx) {
                                    0, 16, 17, 18 -> TextPaint(textBold).apply { textSize = 7.0f }
                                    else -> TextPaint(textRegular).apply { textSize = 6.9f }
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
        titleOverride: String = ""
    ) {
        val cols = PdfLayoutModel.computeReport33PdfColumns(headers, tableW)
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
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    fun writeRegisterPdfToCache(
        context: Context,
        date: String,
        blocks: List<RegisterBlock>,
        feeders: List<FeederRow>,
        titleOverride: String = ""
    ): File {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(dir, PdfLayoutModel.registerPdfFileName(date))
        FileOutputStream(file).use { out ->
            writeRegisterPdf(date, blocks, feeders, out, titleOverride = titleOverride)
        }
        return file
    }

    fun writeReport33PdfToCache(
        context: Context,
        date: String,
        rows: List<Report33Row>,
        headers: List<Report33HeaderConfig>,
        titleOverride: String = ""
    ): File {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val file = File(dir, PdfLayoutModel.report33PdfFileName(date))
        FileOutputStream(file).use { out ->
            writeReport33Pdf(date, rows, headers, out, titleOverride = titleOverride)
        }
        return file
    }

    private fun drawRegisterHeader(
        canvas: Canvas,
        y: Float,
        groupH: Float,
        subH: Float,
        colW: FloatArray
    ) {
        val headerBg = Color.rgb(226, 232, 240)
        val subBg = Color.rgb(241, 245, 249)
        val hTotal = groupH + subH
        val hPaint = TextPaint(textBold).apply { textSize = 7.0f }
        val sPaint = TextPaint(textBold).apply { textSize = 6.6f }

        var x = marginH
        // CB spans 2 levels
        fillRect(canvas, x, y, colW[0], hTotal, headerBg)
        strokeRect(canvas, x, y, colW[0], hTotal)
        drawTextBox(canvas, "CB", x, y, colW[0], hTotal, hPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
        x += colW[0]

        // Group: Trip (1..3)
        val tripW = colW[1] + colW[2] + colW[3]
        fillRect(canvas, x, y, tripW, groupH, headerBg)
        strokeRect(canvas, x, y, tripW, groupH)
        drawTextBox(canvas, "ट्रिपिंग", x, y, tripW, groupH, hPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
        drawSubHeaders(canvas, x, y + groupH, subH, colW.sliceArray(1..3), arrayOf("से", "तक", "अवधि"), subBg, sPaint)
        x += tripW

        // Group: BD (4..7)
        val bdW = colW[4] + colW[5] + colW[6] + colW[7]
        fillRect(canvas, x, y, bdW, groupH, headerBg)
        strokeRect(canvas, x, y, bdW, groupH)
        drawTextBox(canvas, "ब्रेक डाउन", x, y, bdW, groupH, hPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
        drawSubHeaders(canvas, x, y + groupH, subH, colW.sliceArray(4..7), arrayOf("से", "तक", "अवधि", "फ्लैग"), subBg, sPaint)
        x += bdW

        // Group: SD (8..11)
        val sdW = colW[8] + colW[9] + colW[10] + colW[11]
        fillRect(canvas, x, y, sdW, groupH, headerBg)
        strokeRect(canvas, x, y, sdW, groupH)
        drawTextBox(canvas, "शट डाउन", x, y, sdW, groupH, hPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
        drawSubHeaders(canvas, x, y + groupH, subH, colW.sliceArray(8..11), arrayOf("से", "तक", "अवधि", "कारण"), subBg, sPaint)
        x += sdW

        // Group: RO/OP/FR (12..15)
        val roW = colW[12] + colW[13] + colW[14] + colW[15]
        fillRect(canvas, x, y, roW, groupH, headerBg)
        strokeRect(canvas, x, y, roW, groupH)
        drawTextBox(canvas, "रोस्टिंग / CB open / Free", x, y, roW, groupH, hPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
        drawSubHeaders(canvas, x, y + groupH, subH, colW.sliceArray(12..15), arrayOf("से", "तक", "अवधि", "प्रकार"), subBg, sPaint)
        x += roW

        // Totals & Useful Supply span 2 levels
        val trailingLabels = arrayOf("कुल व्यवधान\nRO सहित", "कुल व्यवधान\nRO छोड़कर", "उपयोगी\nआपूर्ति")
        trailingLabels.forEachIndexed { idx, lbl ->
            val cw = colW[16 + idx]
            fillRect(canvas, x, y, cw, hTotal, headerBg)
            strokeRect(canvas, x, y, cw, hTotal)
            drawTextBox(canvas, lbl, x, y, cw, hTotal, sPaint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
            x += cw
        }
    }

    private fun drawSubHeaders(
        canvas: Canvas,
        startX: Float,
        y: Float,
        h: Float,
        widths: FloatArray,
        labels: Array<String>,
        bg: Int,
        paint: TextPaint
    ) {
        var x = startX
        labels.forEachIndexed { idx, lbl ->
            val cw = widths[idx]
            fillRect(canvas, x, y, cw, h, bg)
            strokeRect(canvas, x, y, cw, h)
            drawTextBox(canvas, lbl, x, y, cw, h, paint, Layout.Alignment.ALIGN_CENTER, 1f, 1f)
            x += cw
        }
    }

    private fun regRowValues(r: RegisterRow): List<String> = listOf(
        r.cbDisplay,
        r.trip?.se.orEmpty(),
        r.trip?.tak.orEmpty(),
        r.trip?.dur.orEmpty(),
        r.bd?.se.orEmpty(),
        r.bd?.tak.orEmpty(),
        r.bd?.dur.orEmpty(),
        r.bd?.flag.orEmpty(),
        r.sd?.se.orEmpty(),
        r.sd?.tak.orEmpty(),
        r.sd?.dur.orEmpty(),
        r.sd?.reason.orEmpty(),
        r.ro?.se.orEmpty(),
        r.ro?.tak.orEmpty(),
        r.ro?.dur.orEmpty(),
        r.ro?.type.orEmpty(),
        r.totalWithRo,
        r.totalWithoutRo,
        r.usefulSupply
    )

    private fun measureRegItemHeight(item: RegDrawItem, colW: FloatArray): Float = when (item) {
        is RegDrawItem.BlockHeader -> {
            val l = buildLayout(item.heading, TextPaint(textBold).apply { textSize = 7.8f }, (tableW - 10f).toInt(), Layout.Alignment.ALIGN_NORMAL)
            maxOf(17f, l.height + 6f)
        }
        is RegDrawItem.BlockNote -> {
            val l = buildLayout("NOTE: ${item.note}", TextPaint(textRegular).apply { textSize = 7.0f }, (tableW - 10f).toInt(), Layout.Alignment.ALIGN_NORMAL)
            maxOf(15f, l.height + 6f)
        }
        is RegDrawItem.DataRow -> {
            val values = regRowValues(item.row)
            var maxH = 18f
            values.forEachIndexed { cIdx, v ->
                if (v.isNotEmpty()) {
                    val innerW = (colW[cIdx] - 4f).toInt().coerceAtLeast(8)
                    val l = buildLayout(v, TextPaint(textRegular).apply { textSize = 6.9f }, innerW, Layout.Alignment.ALIGN_CENTER)
                    maxH = maxOf(maxH, l.height + 6f)
                }
            }
            maxH
        }
    }

    private fun report33CellValue(row: Report33Row, colId: String): String = when (colId) {
        "substation" -> row.substation
        "feederDisplay" -> row.feederDisplay
        "scheduledSupply" -> row.scheduledSupply
        "actualSupply" -> row.actualSupply
        "compensated" -> row.compensated
        "reason" -> row.reason
        "remarks" -> row.remarks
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
