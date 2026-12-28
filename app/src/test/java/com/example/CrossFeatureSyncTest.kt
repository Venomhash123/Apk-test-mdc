package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.CustomTabEngine
import com.example.core.engine.HealthInspector
import com.example.core.engine.ReferenceSyncEngine
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReport
import com.example.core.engine.matchesSkipRowCondition
import com.example.core.engine.renderTextSectionBlock
import com.example.core.model.BackupPayload
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TextTemplateSection
import com.example.core.model.TokenCombine
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossFeatureSyncTest {

    @Test
    fun allRowFiltersWorkCorrectly() {
        val row = mapOf(
            "cbNo" to "72",
            "name" to "40 MVA T/F I",
            "usefulSupply" to "2230",
            "actualSupply" to "NIL",
            "emptyField" to ""
        )
        assertTrue(matchesSkipRowCondition(row, "cbNo", "eq", "72"))
        assertTrue(matchesSkipRowCondition(row, "cbNo", "neq", "74"))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "gt", "2000"))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "gte", "2230"))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "lt", "2300"))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "lte", "2230"))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "between", "2200..2300"))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "not_between", "1000..1800"))
        assertTrue(matchesSkipRowCondition(row, "name", "contains", "MVA"))
        assertTrue(matchesSkipRowCondition(row, "name", "not_contains", "TOWN"))
        assertTrue(matchesSkipRowCondition(row, "name", "starts_with", "40"))
        assertTrue(matchesSkipRowCondition(row, "name", "ends_with", "I"))
        assertTrue(matchesSkipRowCondition(row, "cbNo", "in_list", "72, 74"))
        assertTrue(matchesSkipRowCondition(row, "cbNo", "not_in_list", "1, 2, 3"))
        assertTrue(matchesSkipRowCondition(row, "name", "regex", "^40\\s+MVA"))
        assertTrue(matchesSkipRowCondition(row, "emptyField", "empty", ""))
        assertTrue(matchesSkipRowCondition(row, "name", "not_empty", ""))
        assertTrue(matchesSkipRowCondition(row, "actualSupply", "is_zero", ""))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "not_zero", ""))
        assertTrue(matchesSkipRowCondition(row, "usefulSupply", "is_number", ""))
        assertTrue(matchesSkipRowCondition(row, "actualSupply", "not_number", ""))
        assertFalse(matchesSkipRowCondition(row, "usefulSupply", "regex", "[invalid("))
    }

    @Test
    fun tokenLineTemplateAndCbFilterAndExtraSectionsAndPerKvRemarksWork() {
        val feeders = listOf(
            FeederRow("f1", "1", "33", "Civil Line", "", ""),
            FeederRow("f2", "2", "33", "Ladies Park", "", ""),
            FeederRow("f3", "72", "132", "PTPJV", "", "")
        )
        val events = listOf(
            EventRow("e1", "1", "0105", "", "0110", "TR", "", ""),
            EventRow("e2", "72", "1230", "", "1300", "TR", "", "")
        )
        val defaults = DefaultConfig.create()
        val baseCfg = defaults.copy(
            feeders = feeders,
            remarksTemplates = defaults.remarksTemplates.copy(
                kv132LineTemplate = "CB NO {cb} {feeder} - {remark}",
                kv33LineTemplate = "CB-{cb} {feeder}: {remark}"
            )
        )
        val wb = evaluateWorkbook("R", events, feeders, baseCfg)
        val ctx = TokenEvalContext(
            date = "26/12/2026",
            mode = "R",
            feeders = feeders,
            validatedEvents = wb.validatedEvents,
            registerBlocks = wb.registerBlocks,
            report33Rows = wb.report33Rows,
            historyCount = 0,
            remarksTemplates = baseCfg.remarksTemplates,
            dropdowns = baseCfg.dropdowns
        )

        // 1. Per-kV Universal Remarks format
        assertEquals("CB NO 72 PTPJV - 1230 to 1300 trip", ctx.universalSummaryTokens["kv132Remarks"])
        assertEquals("CB-1 Civil Line: 0105 to 0110 trip", ctx.universalSummaryTokens["kv33Remarks"])

        // 2. Token Sabhi -> lineTemplate + selectedCbFilter
        val tok = CustomTokenConfig(
            id = "t1",
            key = "picked_sup",
            spec = TokenSpec(
                source = TokenSources.REGISTER,
                column = "usefulSupply",
                scope = TokenScope.ALL,
                combine = TokenCombine.PER_LINE,
                lineTemplate = "CB-{cbNo} {name} {value}",
                selectedCbFilter = listOf("1", "72")
            )
        )
        val res = TokenEngine.evaluateToken(tok, ctx, listOf(tok))
        assertTrue(res.resolvedValue.contains("CB-1 Civil Line"))
        assertTrue(res.resolvedValue.contains("CB-72 PTPJV"))
        assertFalse(res.resolvedValue.contains("Ladies Park"))

        // 3. Multi-section Text Template with include filter
        val tpl = TextTemplateConfig(
            id = "m1",
            name = "Multi",
            source = "feeders",
            headerTemplate = "*Date: {date}*",
            itemTemplate = "",
            skipCondition = "",
            itemSeparator = "\\n",
            footerTemplate = "",
            extraSections = listOf(
                TextTemplateSection(
                    id = "s1",
                    title = "*132kV*",
                    source = "feeders",
                    itemTemplate = "CB-{fdCbNo} {name}",
                    filterField = "kv",
                    filterOp = "eq",
                    filterValue = "132"
                )
            )
        )
        val report = generateTextReport(tpl, "26/12/2026", wb.report33Rows, listOf(tok), ctx)
        assertTrue(report.contains("*Date: 26/12/2026*"))
        assertTrue(report.contains("*132kV*\nCB-72 PTPJV"))
        assertFalse(report.contains("Ladies Park"))

        // 4. Custom Tab export with {date} fallback from context
        val tab = CustomTabConfig(
            id = "shift",
            name = "Shift",
            columns = listOf(ExtraColumnConfig("op", "Operator", kind = ExtraColKind.TEXT)),
            exportHeader = "*Shift {date}*",
            exportItemTemplate = "{rowIndex}. {operator}"
        )
        val tabCtx = ctx.copy(
            customTabs = listOf(tab),
            customTabData = mapOf("shift" to listOf(CustomTabRow("r1", mapOf("op" to "Ramesh"))))
        )
        val tabText = renderTextSectionBlock(
            TextTemplateSection("exp", tab.exportHeader, CustomTabEngine.sourceKey("shift"), tab.exportItemTemplate),
            date = "",
            context = tabCtx
        )
        assertEquals("*Shift 26/12/2026*\n1. Ramesh", tabText)
    }

    @Test
    fun referenceSyncAndBackupCodecCoverAllNewFields() {
        val defaults = DefaultConfig.create()
        val cfg = defaults.copy(
            remarksTemplates = defaults.remarksTemplates.copy(
                kv132LineTemplate = "{old_tok} - {remark}",
                kv33LineTemplate = "33:{remark}"
            ),
            textTemplates = listOf(
                TextTemplateConfig(
                    id = "tpl1", name = "T", source = "report33",
                    headerTemplate = "", itemTemplate = "", skipCondition = "",
                    itemSeparator = "\\n", footerTemplate = "",
                    extraSections = listOf(
                        TextTemplateSection("sec1", "{old_tok}", "feeders", "CB-{fdCbNo} {old_tok}", filterField = "kv", filterOp = "eq", filterValue = "33")
                    )
                )
            ),
            registerLayout = DefaultConfig.defaultRegisterLayout().copy(
                pdfSummaryTitle = "Sum {old_tok}",
                pdfSummarySource = "events",
                pdfSummaryTemplate = "• {old_tok}",
                pdfSummaryFilterField = "type",
                pdfSummaryFilterOp = "in_list",
                pdfSummaryFilterValue = "TR,BD"
            ),
            customTabs = listOf(
                CustomTabConfig(
                    id = "t1", name = "MyTab",
                    exportHeader = "{old_tok}",
                    exportItemTemplate = "Item {old_tok}",
                    exportSeparator = " | "
                )
            ),
            customTokens = listOf(
                CustomTokenConfig(
                    id = "k1", key = "line_tok",
                    spec = TokenSpec(
                        source = TokenSources.FEEDERS,
                        column = "name",
                        scope = TokenScope.ALL,
                        lineTemplate = "{cbNo}:{old_tok}",
                        selectedCbFilter = listOf("1", "72")
                    )
                )
            )
        )

        val (synced, _) = ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "old_tok", "new_tok")
        assertEquals("{new_tok} - {remark}", synced.remarksTemplates.kv132LineTemplate)
        assertEquals("{new_tok}", synced.textTemplates.first().extraSections.first().title)
        assertEquals("CB-{fdCbNo} {new_tok}", synced.textTemplates.first().extraSections.first().itemTemplate)
        assertEquals("Sum {new_tok}", synced.registerLayout.pdfSummaryTitle)
        assertEquals("• {new_tok}", synced.registerLayout.pdfSummaryTemplate)
        assertEquals("{new_tok}", synced.customTabs.first().exportHeader)
        assertEquals("Item {new_tok}", synced.customTabs.first().exportItemTemplate)
        assertEquals("{cbNo}:{new_tok}", synced.customTokens.first().spec?.lineTemplate)

        // Ensure BackupCodec round-trip preserves all new fields
        val payload = BackupPayload(
            exportedAt = "2026-12-26T00:00:00Z",
            date = "26/12/2026",
            mode = "day",
            isDarkTheme = true,
            events = emptyList(),
            feeders = synced.feeders,
            config = synced,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, "2026-12-26T00:00:00Z")
        val preview = BackupCodec.importBackup(json).getOrThrow()
        val loaded = preview.payload.config
        assertEquals("{new_tok} - {remark}", loaded.remarksTemplates.kv132LineTemplate)
        assertEquals("33:{remark}", loaded.remarksTemplates.kv33LineTemplate)
        assertEquals("in_list", loaded.registerLayout.pdfSummaryFilterOp)
        assertEquals("TR,BD", loaded.registerLayout.pdfSummaryFilterValue)
        assertEquals(" | ", loaded.customTabs.first().exportSeparator)
        assertEquals(listOf("1", "72"), loaded.customTokens.first().spec?.selectedCbFilter)

        // HealthInspector must NOT report {remark} as an error inside per-kV line formats
        val ctx = TokenEvalContext(
            date = "26/12/2026",
            mode = "R",
            feeders = loaded.feeders,
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            historyCount = 0,
            remarksTemplates = loaded.remarksTemplates,
            dropdowns = loaded.dropdowns
        )
        val health = HealthInspector.inspectAll(loaded, emptyList(), ctx)
        assertFalse(health.any { it.title.contains("132 kV Line Format") && it.title.contains("remark") })
    }
}
