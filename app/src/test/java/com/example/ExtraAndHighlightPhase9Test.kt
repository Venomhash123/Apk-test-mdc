package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.ExtraAndHighlightEngine
import com.example.core.engine.HistoryEngine
import com.example.core.engine.PdfLayoutModel
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.evaluateWorkbook
import com.example.core.model.BackupPayload
import com.example.core.model.CalcOp
import com.example.core.model.CalcOperandMode
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColCalcSpec
import com.example.core.model.ExtraColKind
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ExtraAndHighlightPhase9Test {

    @Test
    fun calculatedColumns_allOpsAndOperandModes() {
        val tok = CustomTokenConfig(id = "t1", key = "factor", value = "3")
        val ctx = TokenEvalContext(
            date = "12/22/2026",
            mode = "R",
            feeders = DefaultConfig.defaultFeeders(),
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList()
        )
        val cols = listOf(
            ExtraColumnConfig("n1", "A", ExtraColKind.NUMBER),
            ExtraColumnConfig("n2", "B", ExtraColKind.NUMBER),
            ExtraColumnConfig("c_add", "Sum", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("n1", CalcOp.ADD, CalcOperandMode.COLUMN, colB = "n2")),
            ExtraColumnConfig("c_sub", "Diff", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("c_add", CalcOp.SUB, CalcOperandMode.FIXED, fixedB = "4")),
            ExtraColumnConfig("c_mul", "Scaled", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("n1", CalcOp.MUL, CalcOperandMode.TOKEN, tokenKeyB = "factor")),
            ExtraColumnConfig("c_div", "Div", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("c_add", CalcOp.DIV, CalcOperandMode.FIXED, fixedB = "3")),
            ExtraColumnConfig("c_div0", "Div0", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("n1", CalcOp.DIV, CalcOperandMode.FIXED, fixedB = "0")),
            ExtraColumnConfig("c_td", "Dur", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("se", CalcOp.TIME_DIFF, CalcOperandMode.COLUMN, colB = "tak")),
            ExtraColumnConfig("c_join", "Tag", ExtraColKind.CALCULATED, calc = ExtraColCalcSpec("cbNo", CalcOp.JOIN, CalcOperandMode.FIXED, fixedB = "Alert", separator = " - "))
        )
        val base = mapOf("cbNo" to "1", "se" to "0915", "tak" to "1045")
        val raw = mapOf("n1" to "10", "n2" to "5")
        val (_, extraOut) = ExtraAndHighlightEngine.evaluateExtraColumns(
            baseFields = base,
            extraCols = cols,
            rawCustomValues = raw,
            customTokens = listOf(tok),
            tokenContext = ctx
        )
        assertEquals("15", extraOut["c_add"])
        assertEquals("11", extraOut["c_sub"])
        assertEquals("30", extraOut["c_mul"])
        assertEquals("5", extraOut["c_div"])
        assertEquals("", extraOut["c_div0"])
        assertEquals("0130", extraOut["c_td"])
        assertEquals("1 - Alert", extraOut["c_join"])
    }

    @Test
    fun highlightRules_allOpsJoinAndMultipleMessages() {
        val rules = listOf(
            HighlightRuleConfig(
                id = "r1",
                name = "Long trip",
                enabled = true,
                join = HighlightJoin.AND,
                conditions = listOf(
                    HighlightCondition("type", HighlightOp.EQ, "TR"),
                    HighlightCondition("dur", HighlightOp.GT, "0100"),
                    HighlightCondition("note", HighlightOp.EMPTY, "")
                ),
                message = "Long tripping",
                color = HighlightColor.AMBER
            ),
            HighlightRuleConfig(
                id = "r2",
                name = "Any match OR",
                enabled = true,
                join = HighlightJoin.OR,
                conditions = listOf(
                    HighlightCondition("flag", HighlightOp.CONTAINS, "oc"),
                    HighlightCondition("cbNo", HighlightOp.NEQ, "1")
                ),
                message = "Check relay",
                color = HighlightColor.BLUE
            ),
            HighlightRuleConfig(
                id = "r3",
                name = "Low count",
                enabled = true,
                join = HighlightJoin.AND,
                conditions = listOf(
                    HighlightCondition("count", HighlightOp.LT, "5"),
                    HighlightCondition("flag", HighlightOp.NOT_EMPTY, "")
                ),
                message = "Small count",
                color = HighlightColor.GREEN
            )
        )
        val fields = mapOf(
            "cbNo" to "1",
            "type" to "TR",
            "dur" to "0130",
            "flag" to "OC relay",
            "count" to "2",
            "note" to ""
        )
        val res = ExtraAndHighlightEngine.evaluateHighlightRules(rules, fields, allowCountAsError = false)
        assertNotNull(res)
        assertEquals(HighlightColor.AMBER, res!!.color)
        assertEquals("Long tripping · Check relay · Small count", res.message)
        assertFalse(res.countAsError)

        val nonMatch = ExtraAndHighlightEngine.evaluateHighlightRules(
            listOf(rules.first()),
            fields + ("note" to "filled"),
            allowCountAsError = false
        )
        assertNull(nonMatch)
    }

    @Test
    fun eventsHighlightRule_countAsError_runsAfterValidationAndExcludesFromReports() {
        val defaults = DefaultConfig.create()
        val extraCols = listOf(
            ExtraColumnConfig("permit", "Permit", ExtraColKind.DROPDOWN, options = listOf("Yes", "No")),
            ExtraColumnConfig("verified", "Verified", ExtraColKind.CHECKBOX)
        )
        val rules = listOf(
            HighlightRuleConfig(
                id = "err_sd_permit",
                name = "SD without permit",
                enabled = true,
                join = HighlightJoin.AND,
                conditions = listOf(
                    HighlightCondition("type", HighlightOp.EQ, "SD"),
                    HighlightCondition("permit", HighlightOp.NEQ, "Yes")
                ),
                message = "Permit zaroori",
                color = HighlightColor.RED,
                countAsError = true
            ),
            HighlightRuleConfig(
                id = "info_verified",
                name = "Verified green",
                enabled = true,
                join = HighlightJoin.AND,
                conditions = listOf(
                    HighlightCondition("verified", HighlightOp.EQ, "Y")
                ),
                message = "Verified OK",
                color = HighlightColor.GREEN,
                countAsError = false
            )
        )
        val cfg = defaults.copy(eventsExtraColumns = extraCols, eventsHighlightRules = rules)
        val events = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0800", flag = "pm", tak = "0900", type = "SD", side = "D", customValues = mapOf("permit" to "No")),
            EventRow(id = "e2", cbNo = "2", se = "1000", flag = "oc", tak = "1100", type = "TR", side = "D", customValues = mapOf("verified" to "Y")),
            // Built-in error row (tak < se) that also matches countAsError rule -> messages join with " · "
            EventRow(id = "e3", cbNo = "3", se = "1200", flag = "pm", tak = "1100", type = "SD", side = "D", customValues = mapOf("permit" to "No"))
        )
        val out = evaluateWorkbook("R", events, defaults.feeders, cfg)
        val v1 = out.validatedEvents.first { it.id == "e1" }
        val v2 = out.validatedEvents.first { it.id == "e2" }
        val v3 = out.validatedEvents.first { it.id == "e3" }

        assertFalse(v1.isValid)
        assertTrue(v1.checkMessage.contains("Permit zaroori"))
        assertTrue(v2.isValid)
        assertEquals(HighlightColor.GREEN, out.eventHighlights["e2"]?.color)
        assertFalse(v3.isValid)
        assertTrue(v3.checkMessage.contains(" · "))
        assertTrue(v3.checkMessage.contains("Permit zaroori"))

        assertEquals(1, out.validCount)
        assertEquals(2, out.errorCount)
        // CB-1 excluded from Register & 33 kV Report; CB-2 included
        assertTrue(out.registerBlocks.none { it.cbNo == "1" })
        assertTrue(out.registerBlocks.any { it.cbNo == "2" })
        assertEquals("24", out.report33Rows.first { it.cbNo == "1" }.actualSupply)
        assertEquals("23.00", out.report33Rows.first { it.cbNo == "2" }.actualSupply)
    }

    @Test
    fun report33PdfColumns_includeVisibleExtraColumnsAndFitWidth() {
        val headers = DefaultConfig.defaultReport33Headers()
        val extras = listOf(
            ExtraColumnConfig("crew", "Crew", ExtraColKind.TEXT, visible = true),
            ExtraColumnConfig("hidden", "Hidden", ExtraColKind.TEXT, visible = false)
        )
        val cols = PdfLayoutModel.computeReport33PdfColumns(headers, extraColumns = extras)
        assertTrue(cols.any { it.id == "extra:crew" && it.label == "Crew" })
        assertFalse(cols.any { it.id == "extra:hidden" })
        val sum = cols.sumOf { it.widthPt.toDouble() }.toFloat()
        assertTrue(abs(sum - PdfLayoutModel.PRINTABLE_WIDTH_PT) < 0.05f)
    }

    @Test
    fun backupAndHistory_roundTripExtraColumnsRulesAndValues() {
        val defaults = DefaultConfig.create()
        val xCol = ExtraColumnConfig(
            id = "x_status",
            label = "Status",
            kind = ExtraColKind.DROPDOWN,
            options = listOf("Open", "Closed"),
            visible = true
        )
        val xCalc = ExtraColumnConfig(
            id = "x_calc",
            label = "Joined",
            kind = ExtraColKind.CALCULATED,
            calc = ExtraColCalcSpec("cbNo", CalcOp.JOIN, CalcOperandMode.FIXED, fixedB = "OK", separator = ":")
        )
        val rule = HighlightRuleConfig(
            id = "hr_1",
            name = "Closed green",
            enabled = true,
            join = HighlightJoin.OR,
            conditions = listOf(HighlightCondition("x_status", HighlightOp.EQ, "Closed")),
            message = "Done",
            color = HighlightColor.GREEN,
            countAsError = false
        )
        val cfg = defaults.copy(
            eventsExtraColumns = listOf(xCol, xCalc),
            feedersExtraColumns = listOf(xCol),
            report33ExtraColumns = listOf(xCol),
            eventsHighlightRules = listOf(rule.copy(countAsError = true)),
            feedersHighlightRules = listOf(rule),
            report33HighlightRules = listOf(rule)
        )
        val ev = EventRow(id = "e1", cbNo = "1", se = "0900", tak = "1000", type = "TR", side = "D", customValues = mapOf("x_status" to "Closed"))
        val fd = defaults.feeders.first().copy(customValues = mapOf("x_status" to "Open"))
        val feeders = listOf(fd) + defaults.feeders.drop(1)
        val r33Cells = mapOf("1" to mapOf("x_status" to "Closed"))
        val hist = HistoryEngine.saveForDate(
            existing = emptyList(),
            date = "12/22/2026",
            mode = "R",
            events = listOf(ev),
            feeders = feeders,
            config = cfg,
            savedAtIso = "2026-12-22T10:00:00.000Z",
            newId = "h1",
            report33CustomCells = r33Cells
        )

        val payload = BackupPayload(
            exportedAt = "2026-12-22T10:01:00.000Z",
            date = "12/22/2026",
            mode = "R",
            isDarkTheme = true,
            events = listOf(ev),
            feeders = feeders,
            config = cfg,
            history = hist,
            askSaveHistory = true,
            report33CustomCells = r33Cells
        )
        val json = BackupCodec.exportBackup(payload, payload.exportedAt)
        val decoded = BackupCodec.importBackup(json).getOrThrow().payload

        assertEquals(listOf(xCol, xCalc), decoded.config.eventsExtraColumns)
        assertEquals(listOf(xCol), decoded.config.feedersExtraColumns)
        assertEquals(listOf(xCol), decoded.config.report33ExtraColumns)
        assertEquals(listOf(rule.copy(countAsError = true)), decoded.config.eventsHighlightRules)
        assertEquals(listOf(rule), decoded.config.feedersHighlightRules)
        assertEquals(listOf(rule), decoded.config.report33HighlightRules)
        assertEquals("Closed", decoded.events.first { it.id == "e1" }.customValues["x_status"])
        assertEquals("Open", decoded.feeders.first().customValues["x_status"])
        assertEquals("Closed", decoded.report33CustomCells["1"]?.get("x_status"))
        assertEquals("Closed", decoded.history.first().report33CustomCells["1"]?.get("x_status"))
        assertEquals("Closed", decoded.history.first().events.first().customValues["x_status"])
    }
}
