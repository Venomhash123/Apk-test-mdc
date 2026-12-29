package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.DefaultTokensCatalog
import com.example.core.engine.FormulaEngine
import com.example.core.engine.PythonSyntaxChecker
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.ui.components.insertStringAtSelection
import com.example.ui.components.insertTextAtCursor
import com.example.ui.components.syncTextFieldValue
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
    fun `register default mapping puts flag in tripFlag and Events Col F reason in bdReason sdReason roReason`() {
        val config = DefaultConfig.create()
        val rows = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0500", flag = "oc", tak = "0510", type = "TR", side = "D", reason = "fault1"),
            EventRow(id = "e2", cbNo = "1", se = "0600", flag = "ef", tak = "0700", type = "BD", side = "D", reason = "jumper cut"),
            EventRow(id = "e3", cbNo = "1", se = "0710", flag = "", tak = "0740", type = "SD", side = "T", reason = "line permit"),
            EventRow(id = "e4", cbNo = "1", se = "0800", flag = "", tak = "0900", type = "RO", side = "D", reason = "grid ro")
        )
        val wb = evaluateWorkbook("R", rows, feeders, config)
        assertEquals(1, wb.registerBlocks.size)
        val r0 = wb.registerBlocks[0].rows[0]
        assertEquals("oc", r0.trip?.flag)
        assertEquals("D", r0.bd?.reason)
        assertEquals("T", r0.sd?.reason)
        assertEquals("D", r0.ro?.reason)
    }

    @Test
    fun `register reason sub-columns can attach Events Remark with custom separator and round trip in backup`() {
        val engineRules = EngineRulesConfig(
            registerSubColumnRules = mapOf(
                "bdReason" to RegisterSubColRule(
                    key = "bdReason",
                    mode = RegisterSubColMode.DEFAULT,
                    attachRemark = true,
                    remarkSeparator = " - "
                ),
                "sdReason" to RegisterSubColRule(
                    key = "sdReason",
                    mode = RegisterSubColMode.EVENT_FIELD,
                    field = "side_and_reason",
                    remarkSeparator = " / "
                )
            )
        )
        val config = DefaultConfig.create().copy(engineRules = engineRules)
        val rows = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0600", flag = "ef", tak = "0700", type = "BD", side = "D", reason = "jumper cut"),
            EventRow(id = "e2", cbNo = "1", se = "0710", flag = "", tak = "0740", type = "SD", side = "T", reason = ""),
            EventRow(id = "e3", cbNo = "1", se = "0800", flag = "", tak = "0900", type = "RO", side = "D", reason = "grid ro")
        )
        val wb = evaluateWorkbook("R", rows, feeders, config)
        val r0 = wb.registerBlocks[0].rows[0]
        assertEquals("D - jumper cut", r0.bd?.reason)
        assertEquals("T", r0.sd?.reason)
        assertEquals("D", r0.ro?.reason)

        // Default rule descriptions should be non-blank and reflect active settings
        assertTrue(EngineRulesConfig.defaultRegisterSubColDescription("bdReason", engineRules, engineRules.registerSubColumnRules["bdReason"]).contains("Remark"))
        assertTrue(EngineRulesConfig.defaultRegisterSubColDescription("usefulSupply", engineRules).contains("1440m"))
        assertTrue(EngineRulesConfig.defaultReport33FieldDescription("actualSupply", engineRules).contains("1440m"))

        // Backup round-trip must preserve DEFAULT-mode rule when attachRemark = true
        val payload = BackupPayload(
            exportedAt = "2026-12-29T00:00:00Z",
            date = "29/12/2026",
            mode = "R",
            isDarkTheme = false,
            events = rows,
            feeders = feeders,
            config = config,
            history = emptyList(),
            askSaveHistory = true
        )
        val imported = BackupCodec.importBackup(BackupCodec.exportBackup(payload, payload.exportedAt)).getOrThrow()
        assertEquals(true, imported.payload.config.engineRules.registerSubColumnRules["bdReason"]?.attachRemark)
        assertEquals(" - ", imported.payload.config.engineRules.registerSubColumnRules["bdReason"]?.remarkSeparator)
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

    @Test
    fun `cursor-based token insertion inserts at cursor and replaces selection`() {
        val mid = insertTextAtCursor(TextFieldValue("Hello world", TextRange(6)), "{tok}")
        assertEquals("Hello {tok}world", mid.text)
        assertEquals(TextRange(11), mid.selection)

        val replaced = insertTextAtCursor(TextFieldValue("CB-{old}-OK", TextRange(3, 8)), "{cb}")
        assertEquals("CB-{cb}-OK", replaced.text)
        assertEquals(TextRange(7), replaced.selection)

        val (startTxt, startSel) = insertStringAtSelection("end", TextRange(0), "{pre} ")
        assertEquals("{pre} end", startTxt)
        assertEquals(TextRange(6), startSel)

        val kept = syncTextFieldValue(TextFieldValue("abc", TextRange(1)), "abc")
        assertEquals(TextRange(1), kept.selection)

        val reset = syncTextFieldValue(TextFieldValue("abc", TextRange(1)), "abcdef")
        assertEquals(TextRange(6), reset.selection)
    }

    @Test
    fun `events reason column defaults to Remark and side column migrates to कारण (Reason)`() {
        assertEquals("G · Remark", DefaultConfig.defaultColumnRules().reason.label)
        assertEquals("F · कारण (Reason)", DefaultConfig.defaultColumnRules().side.label)

        val baseRules = DefaultConfig.defaultColumnRules()
        val legacyPayload = BackupPayload(
            exportedAt = "2026-12-28T00:00:00Z",
            date = "28/12/2026",
            mode = "R",
            isDarkTheme = false,
            events = emptyList(),
            feeders = feeders,
            config = DefaultConfig.create().copy(
                columnRules = baseRules.copy(
                    reason = baseRules.reason.copy(label = "G · कारण (Reason)"),
                    side = baseRules.side.copy(label = "F · Side (D/T)")
                )
            ),
            history = emptyList(),
            askSaveHistory = true
        )
        val migratedJson = BackupCodec.exportBackup(legacyPayload, legacyPayload.exportedAt)
        val migrated = BackupCodec.importBackup(migratedJson).getOrThrow()
        assertEquals("G · Remark", migrated.payload.config.columnRules.reason.label)
        assertEquals("F · कारण (Reason)", migrated.payload.config.columnRules.side.label)

        val customPayload = legacyPayload.copy(
            config = legacyPayload.config.copy(
                columnRules = baseRules.copy(
                    reason = baseRules.reason.copy(label = "G · Extra Note"),
                    side = baseRules.side.copy(label = "F · My Custom Cause")
                )
            )
        )
        val customImported = BackupCodec.importBackup(
            BackupCodec.exportBackup(customPayload, customPayload.exportedAt)
        ).getOrThrow()
        assertEquals("G · Extra Note", customImported.payload.config.columnRules.reason.label)
        assertEquals("F · My Custom Cause", customImported.payload.config.columnRules.side.label)
    }

    @Test
    fun `requiredWhenValues filters cross-column dependencies and round trips in backup`() {
        val baseRules = DefaultConfig.defaultColumnRules()
        val config = DefaultConfig.create().copy(
            columnRules = baseRules.copy(
                type = baseRules.type.copy(
                    requiredWithColumns = listOf("reason"),
                    requiredWhenValues = listOf("BD", "trbd")
                )
            )
        )
        val rows = listOf(
            EventRow(id = "e1", cbNo = "1", se = "0500", flag = "oc", tak = "0530", type = "TR", side = "D", reason = ""),
            EventRow(id = "e2", cbNo = "1", se = "0600", flag = "ef", tak = "0630", type = "BD", side = "D", reason = ""),
            EventRow(id = "e3", cbNo = "1", se = "0700", flag = "ef", tak = "0730", type = "TRBD", side = "D", reason = ""),
            EventRow(id = "e4", cbNo = "1", se = "0800", flag = "ef", tak = "0830", type = "BD", side = "D", reason = "jumper cut")
        )
        val validated = validateEvents(rows, feeders, config)
        assertTrue("TR should pass when only BD/TRBD require Remark", validated[0].isValid)
        assertFalse("BD should fail when Remark is blank", validated[1].isValid)
        assertTrue(validated[1].checkMessage.contains("BD"))
        assertFalse("TRBD should fail case-insensitively when Remark is blank", validated[2].isValid)
        assertTrue("BD with Remark filled should pass", validated[3].isValid)

        val payload = BackupPayload(
            exportedAt = "2026-12-28T00:00:00Z",
            date = "28/12/2026",
            mode = "R",
            isDarkTheme = false,
            events = rows,
            feeders = feeders,
            config = config,
            history = emptyList(),
            askSaveHistory = true
        )
        val imported = BackupCodec.importBackup(
            BackupCodec.exportBackup(payload, payload.exportedAt)
        ).getOrThrow()
        assertEquals(listOf("BD", "trbd"), imported.payload.config.columnRules.type.requiredWhenValues)
    }
}
