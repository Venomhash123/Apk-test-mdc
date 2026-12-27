package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.HealthInspector
import com.example.core.engine.PythonMiniScriptEngine
import com.example.core.engine.ReferenceSyncEngine
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReport
import com.example.core.model.BackupPayload
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.ScriptTokenSpec
import com.example.core.model.TextTemplateConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PythonMiniScriptTest {

    private fun sampleContext(): TokenEvalContext {
        val feeders = listOf(
            FeederRow("f1", "1", "33", "Civil Line", "", ""),
            FeederRow("f2", "72", "132", "PTPJV", "", "")
        )
        val events = listOf(
            EventRow("e1", "1", "0105", "", "0110", "TR", "", ""),
            EventRow("e2", "72", "1230", "", "1300", "TR", "", "")
        )
        val cfg = DefaultConfig.create().copy(feeders = feeders)
        val wb = evaluateWorkbook("R", events, feeders, cfg)
        return TokenEvalContext(
            date = "26/12/2026",
            mode = "R",
            feeders = feeders,
            validatedEvents = wb.validatedEvents,
            registerBlocks = wb.registerBlocks,
            report33Rows = wb.report33Rows,
            historyCount = 5,
            remarksTemplates = cfg.remarksTemplates,
            dropdowns = cfg.dropdowns
        )
    }

    @Test
    fun operatorsListsDictsFStringsAndMethodsWork() {
        val code = """
            nums = [1, 2, 3, 4]
            total = sum([n * 2 for n in nums if n > 1])
            d = {"a": "40 mva t/f 1"}
            name = d.get("a", "").replace("40 mva t/f", "T/F").strip().upper()
            return f"{total}|{name}|{time_diff('1230', '1300')}|{','.join(re_find(r'\d+', 'CB-72 row 3'))}"
        """.trimIndent()
        // Use standard escaped pattern inside double quotes
        val safeCode = code.replace("r'\\d+'", "\"\\\\d+\"")
        val res = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = safeCode), null)
        assertTrue(res.error, res.ok)
        assertEquals("18|T/F 1|0030|72,3", res.output)
    }

    @Test
    fun defFunctionWhileMaxStepsAndRecursionGuardWork() {
        val defCode = """
            def tag(x):
                if int(x) >= 132:
                    return "EHV"
                elif int(x) >= 33:
                    return "HV"
                else:
                    return "LV"
            return f"{tag(132)}-{tag(33)}-{tag(11)}"
        """.trimIndent()
        val defRes = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = defCode), null)
        assertTrue(defRes.error, defRes.ok)
        assertEquals("EHV-HV-LV", defRes.output)

        val infLoop = PythonMiniScriptEngine.evaluate(
            ScriptTokenSpec(code = "i = 0\nwhile True:\n    i += 1", maxSteps = 500),
            null
        )
        assertFalse(infLoop.ok)
        assertTrue(infLoop.error.contains("Max steps limit (500)"))

        val recLoop = PythonMiniScriptEngine.evaluate(
            ScriptTokenSpec(code = "def f(x):\n    return f(x + 1)\nreturn f(0)", maxSteps = 50_000),
            null
        )
        assertFalse(recLoop.ok)
        assertTrue(recLoop.error.contains("Recursion limit"))
    }

    @Test
    fun multiSourceRegisterAndFeedersAndFunctionTokenCallWork() {
        val ctx = sampleContext()
        val multiTok = CustomTokenConfig(
            id = "sc1",
            key = "ehv_trips",
            scriptSpec = ScriptTokenSpec(
                code = """
                    kv_map = {f["cbNo"]: f["kv"] for f in feeders}
                    out = []
                    for r in register:
                        if r["tripSe"] != "" and kv_map.get(r["cbNo"], "") == "132":
                            out.append(f"CB-{r['cbNo']} {r['feederName']} {r['tripSe']}-{r['tripTak']} ({r['tripDur']})")
                    return "\n".join(out)
                """.trimIndent(),
                selectedSources = listOf("register", "feeders")
            )
        )
        val fnTok = CustomTokenConfig(
            id = "sc2",
            key = "short_dur",
            scriptSpec = ScriptTokenSpec(
                params = listOf("se", "tak"),
                code = """
                    if se == "" or tak == "":
                        return ""
                    return f"{se}-{tak} ({time_diff(se, tak)})"
                """.trimIndent(),
                selectedSources = listOf("events"),
                testArgs = listOf("0105", "0110")
            )
        )
        val tokens = listOf(multiTok, fnTok)

        val eval = TokenEngine.evaluateToken(multiTok, ctx, tokens)
        assertTrue(eval.reason, eval.resolvedValue.contains("CB-72 PTPJV 1230-1300 (0030)"))
        assertFalse(eval.resolvedValue.contains("Civil Line"))

        // Function token call inside Text Tpl per row
        val tpl = TextTemplateConfig(
            id = "t1", name = "T", source = "events",
            headerTemplate = "{ehv_trips}",
            itemTemplate = "CB-{cbNo} {short_dur(se, tak)}",
            skipCondition = "", itemSeparator = "\\n", footerTemplate = ""
        )
        val report = generateTextReport(tpl, "26/12/2026", ctx.report33Rows, tokens, ctx)
        assertTrue("Got: $report", report.contains("CB-72 PTPJV 1230-1300 (0030)"))
        assertTrue("Got: $report", report.contains("CB-1 0105-0110 (0005)"))

        // Complete untruncated list/dict shape preview works (no ... cutoffs)
        val regPreview = PythonMiniScriptEngine.buildDataSourcePreview("register", ctx, tokens)
        assertTrue(regPreview.sampleText.contains("\"tripSe\""))
        assertTrue(regPreview.sampleText.contains("\"tripTak\""))
        assertTrue(regPreview.sampleText.contains("\"tripDur\""))
        assertTrue(regPreview.sampleText.contains("\"usefulSupply\""))
        assertTrue(regPreview.sampleText.contains("PTPJV"))
        assertFalse(regPreview.sampleText.contains("..."))
    }

    @Test
    fun backupRenameAndHealthCheckCoverScriptTokens() {
        val defaults = DefaultConfig.create()
        val scTok = CustomTokenConfig(
            id = "s1",
            key = "use_peak",
            scriptSpec = ScriptTokenSpec(
                code = "return tokens.get(\"old_peak\", \"0\") + \" | {old_peak}\"",
                params = listOf("x"),
                selectedSources = listOf("tokens", "register"),
                maxSteps = 2500,
                testArgs = listOf("abc")
            )
        )
        val cfg = defaults.copy(customTokens = listOf(scTok))

        // Rename sync
        val (renamed, _) = ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "old_peak", "new_peak")
        val rCode = renamed.customTokens.first().scriptSpec!!.code
        assertTrue(rCode.contains("tokens.get(\"new_peak\""))
        assertTrue(rCode.contains("{new_peak}"))

        // Backup round-trip
        val json = BackupCodec.exportBackup(
            BackupPayload(
                exportedAt = "2026-12-26T00:00:00Z",
                date = "26/12/2026",
                mode = "R",
                isDarkTheme = false,
                events = emptyList(),
                feeders = emptyList(),
                history = emptyList(),
                config = renamed,
                askSaveHistory = true
            ),
            "2026-12-26T00:00:00Z"
        )
        val back = BackupCodec.importBackup(json).getOrThrow().payload.config.customTokens.first().scriptSpec!!
        assertEquals(2500, back.maxSteps)
        assertEquals(listOf("x"), back.params)
        assertEquals(listOf("tokens", "register"), back.selectedSources)
        assertEquals(listOf("abc"), back.testArgs)

        // HealthInspector catches syntax error
        val badCfg = defaults.copy(
            customTokens = listOf(
                CustomTokenConfig(id = "bad", key = "bad_sc", scriptSpec = ScriptTokenSpec(code = "if x == 1"))
            )
        )
        val issues = HealthInspector.inspectAll(badCfg, emptyList(), sampleContext())
        assertTrue(issues.any { it.id == "tok_script_err_bad" })
    }

    @Test
    fun lazyEvaluationAndFnRenameSyncWork() {
        val ctx = sampleContext()

        // 1. A broken infinite-loop sibling token is NOT evaluated when another script only uses `register`
        val brokenLoop = CustomTokenConfig(
            id = "broken_loop",
            key = "slow_broken",
            scriptSpec = ScriptTokenSpec(
                code = "while True:\n    pass\nreturn 'never'",
                maxSteps = 500
            )
        )
        val regOnly = CustomTokenConfig(
            id = "reg_only",
            key = "reg_count",
            scriptSpec = ScriptTokenSpec(
                code = "return str(len(register))",
                selectedSources = listOf("register"),
                maxSteps = 500
            )
        )
        val run = PythonMiniScriptEngine.evaluate(
            spec = regOnly.scriptSpec!!,
            context = ctx,
            allTokensByKey = listOf(brokenLoop, regOnly).associateBy { it.key.lowercase() },
            callArgs = emptyList()
        )
        assertTrue("Expected ok but got: ${run.error}", run.ok)
        assertEquals("2", run.output)
        assertTrue("Should take minimal steps, got ${run.stepsUsed}", run.stepsUsed < 50)

        // 2. validateRemarkTemplate does NOT eagerly evaluate unreferenced broken script tokens
        val defaults = DefaultConfig.create()
        val badRefCheck = com.example.core.engine.validateRemarkTemplate(
            template = "Feeder={feeder}",
            remarksTemplates = defaults.remarksTemplates,
            customTokens = listOf(brokenLoop, regOnly),
            tokenContext = ctx
        )
        assertTrue("Expected valid remark template, got: $badRefCheck", badRefCheck.isEmpty())

        // 3. Function-token calls {old_fn(se, tak)} rename cleanly across templates
        val cfg = defaults.copy(
            textTemplate = defaults.textTemplate.copy(
                itemTemplate = "{old_fn(tripSe, tripTak)}"
            )
        )
        val (renamed, _) = ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "old_fn", "new_fn")
        assertEquals("{new_fn(tripSe, tripTak)}", renamed.textTemplate.itemTemplate)
    }
}
