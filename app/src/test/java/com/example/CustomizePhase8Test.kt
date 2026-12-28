package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.PdfLayoutModel
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReportForSource
import com.example.core.engine.matchesSkipRowCondition
import com.example.core.model.BackupPayload
import com.example.core.model.CustomRegOp
import com.example.core.model.CustomRegScope
import com.example.core.model.CustomRegisterColumnConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.RegisterHeaderConfig
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.RemarkCustomRule
import com.example.core.model.TableLayoutConfig
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomizePhase8Test {

    @Test
    fun customRegisterColumns_allOpsScopesAndFormats() {
        val base = DefaultConfig.create()
        val feeders = base.feeders
        val events = listOf(
            EventRow("e1", cbNo = "1", se = "0800", flag = "oc", tak = "0900", type = "TR", side = "D"),
            EventRow("e2", cbNo = "1", se = "0830", flag = "ef", tak = "1000", type = "BD", side = "T"),
            EventRow("e3", cbNo = "1", se = "1200", flag = "", tak = "1300", type = "RO", side = ""),
            EventRow("e4", cbNo = "1", se = "1400", flag = "86", tak = "1430", type = "TR", side = "D")
        )
        val cols = listOf(
            CustomRegisterColumnConfig(
                id = "c_static",
                header = "Note",
                scope = CustomRegScope.PER_FEEDER,
                operation = CustomRegOp.STATIC,
                staticText = "DIV-{zone}"
            ),
            CustomRegisterColumnConfig(
                id = "c_cnt_pf",
                header = "Cnt",
                scope = CustomRegScope.PER_FEEDER,
                types = listOf("TR", "BD"),
                operation = CustomRegOp.COUNT
            ),
            CustomRegisterColumnConfig(
                id = "c_cnt_empty",
                header = "None",
                scope = CustomRegScope.PER_FEEDER,
                types = emptyList(),
                operation = CustomRegOp.COUNT
            ),
            CustomRegisterColumnConfig(
                id = "c_flags",
                header = "Flags",
                scope = CustomRegScope.PER_FEEDER,
                types = listOf("ALL"),
                operation = CustomRegOp.FLAGS_REASONS
            ),
            CustomRegisterColumnConfig(
                id = "c_sum_pf",
                header = "OutPF",
                scope = CustomRegScope.PER_FEEDER,
                types = listOf("TR", "BD"),
                operation = CustomRegOp.SUM_DURATION,
                format = TokenFormat.MINUTES
            ),
            CustomRegisterColumnConfig(
                id = "c_sum_pr",
                header = "OutPR",
                scope = CustomRegScope.PER_ROW,
                types = listOf("TR", "BD"),
                operation = CustomRegOp.SUM_DURATION,
                format = TokenFormat.DOT
            ),
            CustomRegisterColumnConfig(
                id = "c_sub24",
                header = "Avail",
                scope = CustomRegScope.PER_FEEDER,
                types = listOf("TR", "BD"),
                operation = CustomRegOp.SUBTRACT_FROM_24H,
                format = TokenFormat.HHMM
            ),
            CustomRegisterColumnConfig(
                id = "c_sub_types",
                header = "NetBD",
                scope = CustomRegScope.PER_FEEDER,
                types = listOf("TR", "BD", "RO"),
                subtractTypes = listOf("RO"),
                operation = CustomRegOp.SUBTRACT_TYPES,
                format = TokenFormat.MINUTES
            )
        )
        val cfg = base.copy(
            customRegisterColumns = cols,
            customTokens = listOf(CustomTokenConfig(id = "t1", key = "zone", value = "North"))
        )
        val out = evaluateWorkbook("R", events, feeders, cfg)
        val block = out.registerBlocks.first { it.cbNo == "1" }
        assertTrue("Expected at least 2 rows for CB-1", block.rows.size >= 2)
        val r0 = block.rows[0]
        val r1 = block.rows[1]

        // STATIC token interpolation only on first row for per_feeder
        assertEquals("DIV-North", r0.customValues["c_static"])
        assertEquals("", r1.customValues["c_static"].orEmpty())

        // COUNT per_feeder (TR+BD = 3 events)
        assertEquals("3", r0.customValues["c_cnt_pf"])
        assertEquals("", r1.customValues["c_cnt_pf"].orEmpty())

        // Empty types matches nothing
        assertEquals("0", r0.customValues["c_cnt_empty"])

        // FLAGS_REASONS unique "flag side" joined ", "
        val flagsVal = r0.customValues["c_flags"].orEmpty()
        assertTrue(flagsVal.contains("oc D"))
        assertTrue(flagsVal.contains("ef T"))
        assertTrue(flagsVal.contains("86 D"))

        // SUM_DURATION: per_feeder merges 0800-0900 + 0830-1000 (120m) + 1400-1430 (30m) => 150m
        assertEquals("150m", r0.customValues["c_sum_pf"])
        // Per-row simple sum on row 0 (0800-0900=60 + 0830-1000=90 => 150m => 2.30)
        assertEquals("2.30", r0.customValues["c_sum_pr"])
        // Per-row simple sum on row 1 (1400-1430 = 30m => 0.30)
        assertEquals("0.30", r1.customValues["c_sum_pr"])

        // SUBTRACT_FROM_24H: 1440 - 150 = 1290 => 2130
        assertEquals("2130", r0.customValues["c_sub24"])

        // SUBTRACT_TYPES: merged(TR,BD,RO) = 120 + 60 + 30 = 210; RO = 60; 210 - 60 = 150m
        assertEquals("150m", r0.customValues["c_sub_types"])
    }

    @Test
    fun remarksCustomRules_firstMatchWinsAndPlaceholdersExpand() {
        val base = DefaultConfig.create()
        val events = listOf(
            EventRow("e1", cbNo = "1", se = "0800", flag = "oc", tak = "0930", type = "BD", side = "D")
        )
        val ruleDisabled = RemarkCustomRule(
            id = "r0",
            name = "Disabled",
            enabled = false,
            types = listOf("BD"),
            template = "SHOULD_NOT_WIN"
        )
        val ruleFirst = RemarkCustomRule(
            id = "r1",
            name = "Long BD",
            enabled = true,
            types = listOf("BD"),
            sides = listOf("D"),
            cbList = listOf("1"),
            minMinutes = 60,
            template = "{range} LONG {dept}"
        )
        val ruleSecond = RemarkCustomRule(
            id = "r2",
            name = "Any BD",
            enabled = true,
            types = listOf("BD"),
            template = "FALLBACK_RULE"
        )
        val cfg1 = base.copy(
            remarksTemplates = base.remarksTemplates.copy(
                customRules = listOf(ruleDisabled, ruleFirst, ruleSecond),
                customPlaceholders = listOf(RemarkCustomPlaceholder("dept", "MAINT"))
            )
        )
        val out1 = evaluateWorkbook("R", events, base.feeders, cfg1)
        val r1Remarks = out1.report33Rows.first { it.cbNo == "1" }.remarks
        assertEquals("0800 to 0930 LONG MAINT", r1Remarks)

        // Flip order -> ruleSecond wins
        val cfg2 = cfg1.copy(
            remarksTemplates = cfg1.remarksTemplates.copy(
                customRules = listOf(ruleSecond, ruleFirst)
            )
        )
        val out2 = evaluateWorkbook("R", events, base.feeders, cfg2)
        val r2Remarks = out2.report33Rows.first { it.cbNo == "1" }.remarks
        assertEquals("FALLBACK_RULE", r2Remarks)
    }

    @Test
    fun textReportMultiSourceAndSkipConditions() {
        val base = DefaultConfig.create()
        val events = listOf(
            EventRow("e1", cbNo = "1", se = "0800", flag = "oc", tak = "0900", type = "TR", side = "D"),
            EventRow("e2", cbNo = "2", se = "1000", flag = "ef", tak = "1200", type = "BD", side = "T")
        )
        val wb = evaluateWorkbook("R", events, base.feeders, base)
        val ctx = TokenEvalContext(
            date = "12/22/2026",
            mode = "R",
            feeders = base.feeders,
            validatedEvents = wb.validatedEvents,
            registerBlocks = wb.registerBlocks,
            report33Rows = wb.report33Rows
        )

        val evTpl = TextTemplateConfig(
            id = "t_ev",
            name = "Events Only",
            source = "events",
            headerTemplate = "EV {date}",
            itemTemplate = "CB-{evCbNo} {type} {dur}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "END",
            skipField = "type",
            skipOp = "eq",
            skipValue = "TR"
        )
        val evText = generateTextReportForSource(evTpl, "12/22/2026", ctx)
        assertFalse(evText.contains("CB-1 TR"))
        assertTrue(evText.contains("CB-2 BD 0200"))

        val regTpl = TextTemplateConfig(
            id = "t_reg",
            name = "Reg Summary",
            source = "register",
            headerTemplate = "REG",
            itemTemplate = "CB-{regCbNo}:{usefulSupply}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "",
            skipField = "usefulSupply",
            skipOp = "empty",
            skipValue = ""
        )
        val regText = generateTextReportForSource(regTpl, "12/22/2026", ctx)
        assertTrue(regText.contains("CB-1:2300"))
        assertTrue(regText.contains("CB-2:2200"))

        val fdTpl = TextTemplateConfig(
            id = "t_fd",
            name = "33kV Feeders",
            source = "feeders",
            headerTemplate = "FD",
            itemTemplate = "{fdCbNo}:{name}",
            skipCondition = "",
            itemSeparator = ",",
            footerTemplate = "",
            skipField = "kv",
            skipOp = "neq",
            skipValue = "33"
        )
        val fdText = generateTextReportForSource(fdTpl, "12/22/2026", ctx)
        assertFalse(fdText.contains("781:40 mva"))
        assertTrue(fdText.contains("1:Civil Line"))

        assertTrue(matchesSkipRowCondition(mapOf("actualSupply" to "24"), "actualSupply", "gt", "23"))
        assertTrue(matchesSkipRowCondition(mapOf("actualSupply" to "20"), "actualSupply", "lt", "22"))
        assertTrue(matchesSkipRowCondition(mapOf("remarks" to ""), "remarks", "empty", ""))
        assertTrue(matchesSkipRowCondition(mapOf("remarks" to "abc"), "remarks", "not_empty", ""))
    }

    @Test
    fun pdfRegisterColumns_hideRenameAndCustomSumToPrintableWidth() {
        val headers = listOf(
            RegisterHeaderConfig("cb", "Feeder", true),
            RegisterHeaderConfig("trip", "Tripping En", true),
            RegisterHeaderConfig("bd", "BD", false),
            RegisterHeaderConfig("sd", "SD", false),
            RegisterHeaderConfig("ro", "RO", true),
            RegisterHeaderConfig("totalWithRo", "TWR", true),
            RegisterHeaderConfig("totalWithoutRo", "TWOR", true),
            RegisterHeaderConfig("usefulSupply", "Avail", true)
        )
        val custom = listOf(
            CustomRegisterColumnConfig(id = "c1", header = "Extra", groupHeader = "Grp", visible = true),
            CustomRegisterColumnConfig(id = "c2", header = "Hidden", visible = false)
        )
        val specs = PdfLayoutModel.computeRegisterPdfColumns(headers, custom)
        assertEquals("Feeder", specs.first().label)
        assertTrue(specs.none { it.key.startsWith("bd") })
        assertTrue(specs.none { it.key.startsWith("sd") })
        assertTrue(specs.any { it.key == "custom:c1" && it.groupLabel == "Grp" })
        assertTrue(specs.none { it.key == "custom:c2" })
        val sumWidth = specs.sumOf { it.widthPt.toDouble() }.toFloat()
        assertEquals(PdfLayoutModel.PRINTABLE_WIDTH_PT, sumWidth, 0.05f)
    }

    @Test
    fun sampleDayEvents_produceValidRows() {
        val base = DefaultConfig.create()
        val sample = DefaultConfig.sampleDayEvents(base.eventsDefaultRows)
        val out = evaluateWorkbook("R", sample, base.feeders, base)
        assertTrue("Expected valid sample events", out.validCount >= 6)
        assertEquals(0, out.errorCount)
        assertTrue(out.registerBlocks.isNotEmpty())
        assertTrue(out.report33Rows.isNotEmpty())
    }

    @Test
    fun backupCodec_roundTripsAllPhase8Fields() {
        val base = DefaultConfig.create()
        val tpl2 = TextTemplateConfig(
            id = "tpl-2",
            name = "Short SMS",
            source = "events",
            headerTemplate = "H",
            itemTemplate = "{evCbNo}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "F",
            skipField = "type",
            skipOp = "eq",
            skipValue = "RO"
        )
        val cfg = base.copy(
            remarksTemplates = base.remarksTemplates.copy(
                customRules = listOf(
                    RemarkCustomRule("rr-1", "Test", true, listOf("BD"), listOf("ef"), listOf("D"), listOf("1"), 30, "{range} X")
                ),
                customPlaceholders = listOf(RemarkCustomPlaceholder("ph1", "VAL1"))
            ),
            registerHeaders = base.registerHeaders.map {
                if (it.id == "trip") it.copy(label = "MyTrip", visible = false) else it
            },
            customRegisterColumns = listOf(
                CustomRegisterColumnConfig(
                    id = "cc-1",
                    header = "MyCol",
                    groupHeader = "MyGrp",
                    scope = CustomRegScope.PER_ROW,
                    types = listOf("TR", "BD"),
                    subtractTypes = listOf("RO"),
                    operation = CustomRegOp.SUBTRACT_TYPES,
                    format = TokenFormat.DOT,
                    staticText = "hi",
                    visible = true
                )
            ),
            textTemplates = listOf(base.textTemplate, tpl2),
            activeTextTemplateId = "tpl-2",
            eventsLayout = TableLayoutConfig(mapOf("se" to 90), rowHeightDp = 42, fontSizeSp = 11f, wrapText = true),
            feedersLayout = TableLayoutConfig(mapOf("name" to 140), rowHeightDp = 38, fontSizeSp = 10f, wrapText = true)
        )
        val payload = BackupPayload(
            exportedAt = "2026-12-22T10:00:00Z",
            date = "12/22/2026",
            mode = "R",
            isDarkTheme = true,
            events = DefaultConfig.sampleDayEvents(12),
            feeders = base.feeders,
            config = cfg,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, "2026-12-22T10:00:00Z")
        val restored = BackupCodec.importBackup(json).getOrThrow().payload.config

        assertEquals(1, restored.remarksTemplates.customRules.size)
        assertEquals("Test", restored.remarksTemplates.customRules[0].name)
        assertEquals(30, restored.remarksTemplates.customRules[0].minMinutes)
        assertEquals("VAL1", restored.remarksTemplates.customPlaceholders[0].value)

        val tripHdr = restored.registerHeaders.first { it.id == "trip" }
        assertEquals("MyTrip", tripHdr.label)
        assertFalse(tripHdr.visible)

        assertEquals(1, restored.customRegisterColumns.size)
        val cc = restored.customRegisterColumns[0]
        assertEquals("MyCol", cc.header)
        assertEquals(CustomRegScope.PER_ROW, cc.scope)
        assertEquals(CustomRegOp.SUBTRACT_TYPES, cc.operation)
        assertEquals(TokenFormat.DOT, cc.format)

        assertEquals(2, restored.textTemplates.size)
        assertEquals("tpl-2", restored.activeTextTemplateId)
        assertEquals("eq", restored.textTemplates[1].skipOp)

        assertEquals(90, restored.eventsLayout.columnWidths["se"])
        assertEquals(42, restored.eventsLayout.rowHeightDp)
        assertTrue(restored.eventsLayout.wrapText)
        assertEquals(140, restored.feedersLayout.columnWidths["name"])
    }
}
