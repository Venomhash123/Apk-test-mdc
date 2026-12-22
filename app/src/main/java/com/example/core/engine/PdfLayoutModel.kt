package com.example.core.engine

import com.example.core.config.DefaultConfig
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RegisterRow
import com.example.core.model.Report33HeaderConfig

/**
 * Pure Kotlin PDF layout helpers (zero Android imports) for Register and 33 kV Report PDFs (B12).
 */
object PdfLayoutModel {
    const val A4_LANDSCAPE_WIDTH_PT = 842
    const val A4_LANDSCAPE_HEIGHT_PT = 595
    const val MARGIN_H_PT = 24f
    const val MARGIN_TOP_PT = 24f
    const val MARGIN_BOTTOM_PT = 28f
    const val PRINTABLE_WIDTH_PT = A4_LANDSCAPE_WIDTH_PT - (MARGIN_H_PT * 2f) // 794f

    const val REPORT33_PDF_TITLE = "DETAILS OF 33 KV FEEDERS HAVING LESS THAN SCHEDULED SUPPLY"

    fun sanitizeDateForPdf(date: String): String =
        BackupCodec.sanitizeFilePart(date).ifBlank { "report" }

    fun registerPdfFileName(date: String): String =
        "Register_${sanitizeDateForPdf(date)}.pdf"

    fun report33PdfFileName(date: String): String =
        "33kV_Report_${sanitizeDateForPdf(date)}.pdf"

    fun formatPageFooter(pageNumber: Int, totalPages: Int): String =
        "Page $pageNumber of $totalPages"

    /**
     * Per B12: If there are no Register blocks, print every feeder with "-" in all outage
     * and total columns and useful supply "2400".
     */
    fun buildRegisterFallbackRows(feeders: List<FeederRow>): List<RegisterRow> {
        val sorted = feeders
            .filter { it.cbNo.isNotBlank() }
            .sortedWith { a, b -> compareCb(a.cbNo, b.cbNo) }
        return sorted.map { fd ->
            RegisterRow(
                cbDisplay = "CB-${fd.cbNo.trim()}",
                trip = com.example.core.model.RegisterTripCell("-", "-", "-"),
                bd = com.example.core.model.RegisterBdCell("-", "-", "-", "-"),
                sd = com.example.core.model.RegisterSdCell("-", "-", "-", "-"),
                ro = com.example.core.model.RegisterRoCell("-", "-", "-", "-"),
                totalWithRo = "-",
                totalWithoutRo = "-",
                usefulSupply = "2400"
            )
        }
    }

    /**
     * Returns non-empty blocks if available; otherwise a synthetic block containing
     * the B12 fallback rows for all configured feeders.
     */
    fun resolveRegisterPdfBlocks(
        blocks: List<RegisterBlock>,
        feeders: List<FeederRow>
    ): List<RegisterBlock> {
        if (blocks.isNotEmpty()) return blocks
        val fallbackRows = buildRegisterFallbackRows(feeders)
        if (fallbackRows.isEmpty()) return emptyList()
        return listOf(
            RegisterBlock(
                cbNo = "",
                feederName = "",
                heading = "All Feeders (No Events)",
                note = "",
                rows = fallbackRows
            )
        )
    }

    data class Report33ColumnSpec(
        val id: String,
        val label: String,
        val widthPt: Float
    )

    /**
     * Computes A4 landscape column widths for visible 33 kV headers.
     * Ensures total width equals [availableWidth] and Remarks is always the widest column.
     */
    fun computeReport33PdfColumns(
        headers: List<Report33HeaderConfig>,
        availableWidth: Float = PRINTABLE_WIDTH_PT,
        extraColumns: List<ExtraColumnConfig> = emptyList()
    ): List<Report33ColumnSpec> {
        val baseWeights = mapOf(
            "substation" to 82f,
            "feederDisplay" to 132f,
            "scheduledSupply" to 64f,
            "actualSupply" to 64f,
            "compensated" to 68f,
            "reason" to 108f,
            "remarks" to 276f
        )

        val visibleBuiltIn = headers.filter { it.visible && baseWeights.containsKey(it.id) }
            .ifEmpty { headers.filter { baseWeights.containsKey(it.id) } }
            .ifEmpty {
                listOf(
                    Report33HeaderConfig("substation", "Substation Name", true),
                    Report33HeaderConfig("feederDisplay", "Feeder Name", true),
                    Report33HeaderConfig("scheduledSupply", "Scheduled Supply", true),
                    Report33HeaderConfig("actualSupply", "Actual Supply", true),
                    Report33HeaderConfig("compensated", "Compensated", true),
                    Report33HeaderConfig("reason", "Reason", true),
                    Report33HeaderConfig("remarks", "Remarks", true)
                )
            }

        val combined = ArrayList<Pair<String, Pair<String, Float>>>()
        for (h in visibleBuiltIn) {
            combined.add(h.id to (h.label.ifBlank { h.id } to (baseWeights[h.id] ?: 80f)))
        }
        for (c in extraColumns) {
            if (!c.visible) continue
            combined.add("extra:${c.id}" to (c.label.ifBlank { c.id } to 68f))
        }

        val totalWeight = combined.sumOf { it.second.second.toDouble() }.toFloat()
        if (totalWeight <= 0f) return emptyList()

        return combined.mapIndexed { idx, (id, labelAndW) ->
            val rawW = labelAndW.second / totalWeight * availableWidth
            val finalW = if (idx == combined.lastIndex) {
                val prevSum = combined.dropLast(1).sumOf {
                    (it.second.second / totalWeight * availableWidth).toDouble()
                }.toFloat()
                availableWidth - prevSum
            } else {
                rawW
            }
            Report33ColumnSpec(
                id = id,
                label = labelAndW.first,
                widthPt = finalW
            )
        }
    }

    val registerExactWidthsPt: FloatArray = floatArrayOf(
        50f, // CB
        34f, 34f, 34f, // Trip (102)
        34f, 34f, 34f, 76f, // BD (178)
        34f, 34f, 34f, 74f, // SD (176)
        34f, 34f, 34f, 40f, // RO (142)
        49f, 49f, 48f // Totals & Useful (146) -> 50+102+178+176+142+146 = 794f
    )

    data class RegisterPdfColumnSpec(
        val key: String,
        val groupKey: String,
        val groupLabel: String,
        val label: String,
        val widthPt: Float,
        val isBold: Boolean = false
    )

    fun computeRegisterPdfColumns(
        registerHeaders: List<RegisterHeaderConfig> = emptyList(),
        customColumns: List<CustomRegisterColumnConfig> = emptyList(),
        availableWidth: Float = PRINTABLE_WIDTH_PT
    ): List<RegisterPdfColumnSpec> {
        val defaults = DefaultConfig.defaultRegisterHeaders()
        val byId = registerHeaders.associateBy { it.id }
        fun hdr(id: String): RegisterHeaderConfig = byId[id] ?: defaults.first { it.id == id }

        val raw = ArrayList<RegisterPdfColumnSpec>()
        val cbH = hdr("cb")
        if (cbH.visible) {
            raw.add(RegisterPdfColumnSpec("cb", "", "", cbH.label.ifBlank { "CB" }, 50f, isBold = true))
        }
        val tripH = hdr("trip")
        if (tripH.visible) {
            val g = tripH.label.ifBlank { "ट्रिपिंग" }
            raw.add(RegisterPdfColumnSpec("tripSe", "trip", g, "से", 34f))
            raw.add(RegisterPdfColumnSpec("tripTak", "trip", g, "तक", 34f))
            raw.add(RegisterPdfColumnSpec("tripDur", "trip", g, "अवधि", 34f))
        }
        val bdH = hdr("bd")
        if (bdH.visible) {
            val g = bdH.label.ifBlank { "ब्रेक डाउन" }
            raw.add(RegisterPdfColumnSpec("bdSe", "bd", g, "से", 34f))
            raw.add(RegisterPdfColumnSpec("bdTak", "bd", g, "तक", 34f))
            raw.add(RegisterPdfColumnSpec("bdDur", "bd", g, "अवधि", 34f))
            raw.add(RegisterPdfColumnSpec("bdFlag", "bd", g, "फ्लैग", 76f))
        }
        val sdH = hdr("sd")
        if (sdH.visible) {
            val g = sdH.label.ifBlank { "शट डाउन" }
            raw.add(RegisterPdfColumnSpec("sdSe", "sd", g, "से", 34f))
            raw.add(RegisterPdfColumnSpec("sdTak", "sd", g, "तक", 34f))
            raw.add(RegisterPdfColumnSpec("sdDur", "sd", g, "अवधि", 34f))
            raw.add(RegisterPdfColumnSpec("sdReason", "sd", g, "कारण", 74f))
        }
        val roH = hdr("ro")
        if (roH.visible) {
            val g = roH.label.ifBlank { "रोस्टिंग / CB open / Free" }
            raw.add(RegisterPdfColumnSpec("roSe", "ro", g, "से", 34f))
            raw.add(RegisterPdfColumnSpec("roTak", "ro", g, "तक", 34f))
            raw.add(RegisterPdfColumnSpec("roDur", "ro", g, "अवधि", 34f))
            raw.add(RegisterPdfColumnSpec("roType", "ro", g, "प्रकार", 40f))
        }
        val twrH = hdr("totalWithRo")
        if (twrH.visible) {
            raw.add(RegisterPdfColumnSpec("totalWithRo", "", "", twrH.label.ifBlank { "कुल व्यवधान\nRO सहित" }, 49f, isBold = true))
        }
        val tworH = hdr("totalWithoutRo")
        if (tworH.visible) {
            raw.add(RegisterPdfColumnSpec("totalWithoutRo", "", "", tworH.label.ifBlank { "कुल व्यवधान\nRO छोड़कर" }, 49f, isBold = true))
        }
        val useH = hdr("usefulSupply")
        if (useH.visible) {
            raw.add(RegisterPdfColumnSpec("usefulSupply", "", "", useH.label.ifBlank { "उपयोगी\nआपूर्ति" }, 48f, isBold = true))
        }
        for (c in customColumns) {
            if (!c.visible) continue
            val gk = if (c.groupHeader.isNotBlank()) "custom_grp_${c.groupHeader.trim().lowercase()}" else ""
            raw.add(RegisterPdfColumnSpec("custom:${c.id}", gk, c.groupHeader.trim(), c.header.ifBlank { "Custom" }, 48f))
        }
        if (raw.isEmpty()) {
            return computeRegisterPdfColumns(defaults, emptyList(), availableWidth)
        }
        val sumW = raw.sumOf { it.widthPt.toDouble() }.toFloat()
        if (sumW <= 0f) return raw
        return raw.mapIndexed { idx, spec ->
            val scaled = if (idx == raw.lastIndex) {
                val prev = raw.dropLast(1).sumOf { (it.widthPt / sumW * availableWidth).toDouble() }.toFloat()
                availableWidth - prev
            } else {
                spec.widthPt / sumW * availableWidth
            }
            spec.copy(widthPt = scaled)
        }
    }
}
