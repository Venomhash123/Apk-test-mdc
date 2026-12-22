package com.example.core.engine

import com.example.core.model.FeederRow
import com.example.core.model.RegisterBlock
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
        availableWidth: Float = PRINTABLE_WIDTH_PT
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

        val visible = headers.filter { it.visible && baseWeights.containsKey(it.id) }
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

        val totalWeight = visible.sumOf { (baseWeights[it.id] ?: 80f).toDouble() }.toFloat()
        if (totalWeight <= 0f) return emptyList()

        return visible.mapIndexed { idx, h ->
            val rawW = (baseWeights[h.id] ?: 80f) / totalWeight * availableWidth
            val finalW = if (idx == visible.lastIndex) {
                val prevSum = visible.dropLast(1).sumOf {
                    ((baseWeights[it.id] ?: 80f) / totalWeight * availableWidth).toDouble()
                }.toFloat()
                availableWidth - prevSum
            } else {
                rawW
            }
            Report33ColumnSpec(
                id = h.id,
                label = h.label.ifBlank { h.id },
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
}
