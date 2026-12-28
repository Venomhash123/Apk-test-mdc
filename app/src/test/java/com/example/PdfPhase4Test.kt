package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.PdfLayoutModel
import com.example.core.model.BackupPayload
import com.example.core.model.DropdownOptionItem
import com.example.core.model.RegisterBlock
import com.example.core.model.RegisterRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfPhase4Test {

    @Test
    fun pdfFileNamesSanitizeInvalidCharacters() {
        assertEquals("Register_12-22-2026.pdf", PdfLayoutModel.registerPdfFileName("12/22/2026"))
        assertEquals("33kV_Report_12-22-2026.pdf", PdfLayoutModel.report33PdfFileName("12/22/2026"))
        assertEquals("Register_a-b-c-d-e-f-g-h-i.pdf", PdfLayoutModel.registerPdfFileName("a\\b/c:d*e?f\"g<h>i"))
        assertEquals("33kV_Report_backup.pdf", PdfLayoutModel.report33PdfFileName("   "))
        assertEquals("Page 2 of 5", PdfLayoutModel.formatPageFooter(2, 5))
    }

    @Test
    fun registerPdfFallbackPrintsEveryFeederSortedWithDashesAnd2400() {
        val feeders = DefaultConfig.defaultFeeders()
        val resolved = PdfLayoutModel.resolveRegisterPdfBlocks(emptyList(), feeders)
        assertEquals(1, resolved.size)
        val rows = resolved[0].rows
        assertEquals(feeders.size, rows.size)

        // Sorted numerically by CB (1, 2, ..., 10, 72, 74, 781, 782, 783)
        assertEquals("CB-1", rows.first().cbDisplay)
        assertEquals("CB-783", rows.last().cbDisplay)

        // Every row has "-" in outage/total columns and "2400" in usefulSupply (per B12)
        for (r in rows) {
            assertEquals("-", r.trip?.se)
            assertEquals("-", r.trip?.tak)
            assertEquals("-", r.trip?.dur)
            assertEquals("-", r.bd?.se)
            assertEquals("-", r.bd?.reason)
            assertEquals("-", r.sd?.reason)
            assertEquals("-", r.ro?.type)
            assertEquals("-", r.totalWithRo)
            assertEquals("-", r.totalWithoutRo)
            assertEquals("2400", r.usefulSupply)
        }
    }

    @Test
    fun registerPdfPreservesNonEmptyBlocksAndWidthsSumToPrintableWidth() {
        val existing = listOf(
            RegisterBlock(
                cbNo = "1",
                feederName = "Civil Line",
                heading = "► CB-1 Civil Line",
                note = "",
                rows = listOf(RegisterRow(cbDisplay = "CB-1", totalWithRo = "0100", totalWithoutRo = "0100", usefulSupply = "2300"))
            )
        )
        val resolved = PdfLayoutModel.resolveRegisterPdfBlocks(existing, DefaultConfig.defaultFeeders())
        assertEquals(existing, resolved)

        val sum = PdfLayoutModel.registerExactWidthsPt.sum()
        assertEquals(PdfLayoutModel.PRINTABLE_WIDTH_PT, sum, 0.01f)
    }

    @Test
    fun report33PdfColumnsRespectVisibilityAndMakeRemarksWidest() {
        val defaults = DefaultConfig.create().report33Headers
        val cols = PdfLayoutModel.computeReport33PdfColumns(defaults)
        assertEquals(7, cols.size)
        val total = cols.sumOf { it.widthPt.toDouble() }.toFloat()
        assertEquals(PdfLayoutModel.PRINTABLE_WIDTH_PT, total, 0.1f)

        val remarks = cols.first { it.id == "remarks" }
        assertTrue(cols.filter { it.id != "remarks" }.all { remarks.widthPt > it.widthPt })

        // Hide compensated & substation columns
        val modified = defaults.map {
            when (it.id) {
                "compensated", "substation" -> it.copy(visible = false)
                "remarks" -> it.copy(label = "Custom Remarks")
                else -> it
            }
        }
        val filtered = PdfLayoutModel.computeReport33PdfColumns(modified)
        assertEquals(5, filtered.size)
        assertFalse(filtered.any { it.id == "compensated" || it.id == "substation" })
        assertEquals("Custom Remarks", filtered.first { it.id == "remarks" }.label)
        assertEquals(PdfLayoutModel.PRINTABLE_WIDTH_PT, filtered.sumOf { it.widthPt.toDouble() }.toFloat(), 0.1f)
    }

    @Test
    fun editedCustomizationConfigRoundTripsThroughBackupCodec() {
        val defaults = DefaultConfig.create()
        val editedConfig = defaults.copy(
            dropdowns = defaults.dropdowns.copy(
                flag = defaults.dropdowns.flag + DropdownOptionItem("diff", "Differential")
            ),
            columnRules = defaults.columnRules.copy(
                cbNo = defaults.columnRules.cbNo.copy(label = "CB#", customErrorMsg = "Custom CB error")
            ),
            remarksTemplates = defaults.remarksTemplates.copy(
                tr = "{range} tripped ({flag})"
            ),
            textTemplate = defaults.textTemplate.copy(
                name = "Morning WhatsApp",
                headerTemplate = "*Shift Report {date}*"
            ),
            report33Headers = defaults.report33Headers.map {
                if (it.id == "reason") it.copy(label = "Fault Side", visible = false) else it
            }
        )

        val exported = BackupCodec.exportBackup(
            payload = BackupPayload(
                exportedAt = "",
                date = "12/22/2026",
                mode = "R",
                isDarkTheme = true,
                events = emptyList(),
                feeders = editedConfig.feeders,
                config = editedConfig,
                history = emptyList(),
                askSaveHistory = true
            ),
            exportedAtIso = "2026-12-22T06:00:00Z"
        )

        val restored = BackupCodec.importBackup(exported).getOrThrow().payload.config
        assertTrue(restored.dropdowns.flag.any { it.code == "diff" && it.fullForm == "Differential" })
        assertEquals("CB#", restored.columnRules.cbNo.label)
        assertEquals("Custom CB error", restored.columnRules.cbNo.customErrorMsg)
        assertEquals("{range} tripped ({flag})", restored.remarksTemplates.tr)
        assertEquals("Morning WhatsApp", restored.textTemplate.name)
        assertEquals("*Shift Report {date}*", restored.textTemplate.headerTemplate)
        val reasonHdr = restored.report33Headers.first { it.id == "reason" }
        assertEquals("Fault Side", reasonHdr.label)
        assertFalse(reasonHdr.visible)
    }
}
