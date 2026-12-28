package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.DefaultTokensCatalog
import com.example.core.engine.FormulaEngine
import com.example.core.engine.PythonSyntaxChecker
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.build33KvReport
import com.example.core.engine.buildRegisterBlocks
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.formatRangeToken
import com.example.core.engine.formatRemarkTemplate
import com.example.core.engine.validateEvents
import com.example.core.model.BackupPayload
import com.example.core.model.EngineRulesConfig
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.RangeFormatRule
import com.example.core.model.RegisterSubColMode
import com.example.core.model.RegisterSubColRule
import com.example.core.model.Report33FieldMode
import com.example.core.model.Report33FieldRule
import com.example.core.model.SideCode
import com.example.core.model.TokenFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineRulesAndReasonTest {

    private val feeders = listOf(
        FeederRow(id = "f1", cbNo = "1", kv = "33", name = "CIL", hideIn33kV = "Y", isJackBus = "N")
    )

    @Test
    fun `events requiredWithColumns flags missing dependent columns`() {
        val baseRules = DefaultConfig.defaultColumnRules()
        val config = DefaultConfig.create().copy(
            columnRules = baseRules.copy(
                flag = baseRules.flag.copy(requiredWithColumns = listOf("reason", "side"))
            )
        )
        val rows = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0500", flag = "oc", tak = "0530", type = "TR", side = "", reason = "")
        )
        val result = validateEvents(rows, feeders, config)
        assertEquals(1, result.size)
        assertFalse("Row should fail validation when requiredWithColumns are blank", result[0].isValid)
        assertTrue(
            "Error message should mention missing dependent column: ${result[0].checkMessage}",
            result[0].checkMessage.contains("CHECK", ignoreCase = true) || result[0].checkMessage.contains("reason", ignoreCase = true)
        )
    }

    @Test
    fun `register default mapping puts flag in tripFlag and reason in bdReason and roReason`() {
        val config = DefaultConfig.create()
        val rows = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0500", flag = "oc", tak = "0510", type = "TR", side = "D", reason = "fault1"),
            EventRow(id = "e2", cbNo = "1", se = "0600", flag = "ef", tak = "0700", type = "BD", side = "D", reason = "jumper cut"),
            EventRow(id = "e3", cbNo = "1", se = "0800", flag = "", tak = "0900", type = "RO", side = "D", reason = "grid ro")
        )
        val wb = evaluateWorkbook("R", rows, feeders, config)
        assertEquals(1, wb.registerBlocks.size)
        val r0 = wb.registerBlocks[0].rows[0]
        assertEquals("oc", r0.trip?.flag)
        assertEquals("jumper cut", r0.bd?.reason)
        assertEquals("grid ro", r0.ro?.reason)
    }

    @Test
    fun `formula engine supports math logic and helper functions`() {
        assertNull(FormulaEngine.validate("CLAMP(dayMinutes - outageNoRo, 0, dayMinutes)"))
        val res = FormulaEngine.evaluate(
            "IF(outageNoRo > 60, HHMM(dayMinutes - outageNoRo), \"FULL\")",
            mapOf("dayMinutes" to "1440", "outageNoRo" to "120")
        )
        assertNull(res.error)
        assertEquals("22:00", res.text)
        assertNotNull(FormulaEngine.validate("((1 + 2"))
    }

    @Test
    fun `custom register and 33kv formula rules override output`() {
        val engineRules = EngineRulesConfig(
            rangeFormat = RangeFormatRule(template = "{se}-{tak}", showDuration = true, durationTemplate = " ({dur})"),
            registerSubColumnRules = mapOf(
                "usefulSupply" to RegisterSubColRule(
                    key = "usefulSupply",
                    mode = RegisterSubColMode.FORMULA,
                    formula = "dayMinutes - outageNoRo",
                    format = TokenFormat.HHMM
                )
            ),
            report33FieldRules = mapOf(
                "compensated" to Report33FieldRule(
                    key = "compensated",
                    mode = Report33FieldMode.STATIC,
                    staticValue = "OK-COMP"
                )
            )
        )
        val config = DefaultConfig.create().copy(engineRules = engineRules)
        val rows = listOf(
            EventRow(id = "e1", cbNo = "1", se = "1000", flag = "", tak = "1100", type = "RO", side = "D", reason = "ro test")
        )
        val wb = evaluateWorkbook("R", rows, feeders, config)
        assertEquals("2400", wb.registerBlocks[0].rows[0].usefulSupply)
        assertEquals("OK-COMP", wb.report33Rows[0].compensated)
    }

    @Test
    fun `range format rule and remarkReason placeholder work`() {
        val customEngine = EngineRulesConfig(
            rangeFormat = RangeFormatRule(template = "{se}→{tak}", showDuration = true, durationTemplate = " [{dur}]")
        )
        assertEquals("05:00→06:30 [0130]", formatRangeToken("05:00", "06:30", 300, 390, customEngine))

        val rendered = formatRemarkTemplate(
            template = "{range} b/d {remarkReason}",
            seHHMM = "0500",
            takHHMM = "0630",
            seMin = 300,
            takMin = 390,
            flag = "ef",
            side = SideCode.D,
            rawSide = "D",
            typeCode = "BD",
            cbNo = "1",
            feederName = "CIL",
            kv = "33",
            reason = "insulator burst",
            dropdowns = DefaultConfig.defaultDropdowns(),
            engineRules = customEngine
        )
        assertEquals("0500→0630 [0130] b/d insulator burst", rendered)
    }

    @Test
    fun `python syntax checker reports multiple errors and warnings`() {
        val badCode = """
            import os
            if x = 1
                d = {'a': 1, 'a': 2}
                msg = f"hello {}
            break
        """.trimIndent()
        val diags = PythonSyntaxChecker.check(badCode, selectedSources = listOf("register"), params = emptyList())
        assertTrue("Expected at least 3 diagnostics, got: $diags", diags.size >= 3)
        assertTrue("Expected import warning", diags.any { it.message.contains("import", ignoreCase = true) })
        assertTrue("Expected error severity diagnostic", diags.any { it.severity == PythonSyntaxChecker.Severity.ERROR })

        val cleanCode = """
            out = []
            for r in register:
                if r['tripFlag'] != '':
                    out.append(r['bdReason'])
            return ", ".join(out)
        """.trimIndent()
        val cleanDiags = PythonSyntaxChecker.check(cleanCode, selectedSources = listOf("register"))
        assertTrue(
            "Expected zero errors on valid code, got: $cleanDiags",
            cleanDiags.none { it.severity == PythonSyntaxChecker.Severity.ERROR }
        )

        val defaultSnippet = """
            out = []
            for r in register:
                if r["tripSe"] != "":
                    out.append(f"CB-{r['regCbNo']} {r['feederName']}: {r['tripSe']}-{r['tripTak']} ({r['tripDur']})")
            return "\n".join(out)
        """.trimIndent()
        val defaultDiags = PythonSyntaxChecker.check(defaultSnippet, selectedSources = listOf("register"))
        assertTrue(
            "Expected zero errors AND zero warnings on default f-string snippet, got: $defaultDiags",
            defaultDiags.isEmpty()
        )

        val advancedValid = """
            def fmt_row(row, tag="TR"):
                return f"{tag}: {row['regCbNo']} ({time_diff('0500', '0530')})"
            lookup = {f['fdCbNo']: f['kv'] for f in feeders if f['kv'] != ''}
            out = []
            for k, v in lookup.items():
                if re_match(r'\d+', k):
                    out.append(fmt_row({'regCbNo': k}, v))
            return "\n".join(out)
        """.trimIndent()
        val advDiags = PythonSyntaxChecker.check(advancedValid, selectedSources = listOf("register", "feeders"))
        assertTrue(
            "Expected zero errors AND zero warnings on advanced valid AST script, got: $advDiags",
            advDiags.isEmpty()
        )

        val astIssues = """
            d = {'a': 1, 'a': 2}
            x = unknown_var_xyz
            break
        """.trimIndent()
        val issueDiags = PythonSyntaxChecker.check(astIssues, selectedSources = listOf("register"))
        assertTrue("Expected duplicate dict key warning: $issueDiags", issueDiags.any { it.message.contains("duplicate key", ignoreCase = true) })
        assertTrue("Expected unknown_var_xyz warning: $issueDiags", issueDiags.any { it.message.contains("unknown_var_xyz") })
        assertTrue("Expected break outside loop error: $issueDiags", issueDiags.any { it.message.contains("break", ignoreCase = true) && it.severity == PythonSyntaxChecker.Severity.ERROR })
    }

    @Test
    fun `unique keys invariant holds for new reason and flag tokens`() {
        val reserved = TokenEngine.RESERVED_BUILT_IN_KEYS
        assertTrue("evreason" in reserved)
        assertTrue("tripflag" in reserved)
        assertTrue("bdreason" in reserved)
        assertTrue("roreason" in reserved)
        assertTrue("remarkreason" in reserved)
        assertFalse("bdflag" in reserved)

        val ctx = TokenEvalContext(
            date = "28/12/2026",
            mode = "R",
            feeders = feeders,
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            dropdowns = DefaultConfig.defaultDropdowns(),
            remarksTemplates = DefaultConfig.defaultRemarksTemplates()
        )
        val catalogKeys = DefaultTokensCatalog.buildCatalog(ctx).map { it.key.lowercase() }
        assertEquals("DefaultTokensCatalog keys must be unique", catalogKeys.size, catalogKeys.toSet().size)
    }

    @Test
    fun `backup codec round trips event reason requiredWithColumns and engineRules`() {
        val baseRules = DefaultConfig.defaultColumnRules()
        val config = DefaultConfig.create().copy(
            columnRules = baseRules.copy(
                flag = baseRules.flag.copy(requiredWithColumns = listOf("reason", "tak"))
            ),
            engineRules = EngineRulesConfig(
                dayMinutes = 1200,
                midnightRollover = true,
                rangeFormat = RangeFormatRule(template = "{se} - {tak}", showDuration = true, durationTemplate = " ({dur})"),
                registerSubColumnRules = mapOf(
                    "usefulSupply" to RegisterSubColRule(
                        key = "usefulSupply",
                        mode = RegisterSubColMode.FORMULA,
                        formula = "dayMinutes - outageNoRo",
                        format = TokenFormat.HHMM
                    )
                ),
                report33FieldRules = mapOf(
                    "actualSupply" to Report33FieldRule(
                        key = "actualSupply",
                        mode = Report33FieldMode.STATIC,
                        staticValue = "24.00"
                    )
                )
            )
        )
        val payload = BackupPayload(
            exportedAt = "2026-12-28T00:00:00Z",
            date = "28/12/2026",
            mode = "R",
            isDarkTheme = false,
            events = listOf(EventRow(id = "e1", cbNo = "1", se = "0500", flag = "oc", tak = "0530", type = "TR", side = "D", reason = "bird fault")),
            feeders = feeders,
            config = config,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, payload.exportedAt)
        val preview = BackupCodec.importBackup(json).getOrThrow()
        assertEquals("bird fault", preview.payload.events[0].reason)
        assertEquals(listOf("reason", "tak"), preview.payload.config.columnRules.flag.requiredWithColumns)
        assertEquals(1200, preview.payload.config.engineRules.dayMinutes)
        assertTrue(preview.payload.config.engineRules.midnightRollover)
        assertEquals("{se} - {tak}", preview.payload.config.engineRules.rangeFormat.template)
        assertTrue(preview.payload.config.engineRules.rangeFormat.showDuration)
        assertEquals("dayMinutes - outageNoRo", preview.payload.config.engineRules.registerSubColumnRules["usefulSupply"]?.formula)
        assertEquals("24.00", preview.payload.config.engineRules.report33FieldRules["actualSupply"]?.staticValue)
    }
}
