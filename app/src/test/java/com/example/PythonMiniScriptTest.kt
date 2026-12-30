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
            digits = re_find(r'\d+', 'CB-72 row 3')
            return f"{total}|{name}|{time_diff('1230', '1300')}|{','.join(digits)}"
        """.trimIndent()
        val res = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = code), null)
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
                    kv_map = {f["fdCbNo"]: f["kv"] for f in feeders}
                    out = []
                    for r in register:
                        if r["tripSe"] != "" and kv_map.get(r["regCbNo"], "") == "132":
                            out.append(f"CB-{r['regCbNo']} {r['feederName']} {r['tripSe']}-{r['tripTak']} ({r['tripDur']})")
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
            itemTemplate = "CB-{evCbNo} {short_dur(se, tak)}",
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

    @Test
    fun emptySourcePreviewIsHonestAndFdRemarkWorks() {
        val defaults = DefaultConfig.create()
        val emptyModeECtx = TokenEvalContext(
            date = "27/12/2026",
            mode = "E",
            feeders = defaults.feeders,
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            errorCount = 0,
            remarksTemplates = defaults.remarksTemplates,
            dropdowns = defaults.dropdowns
        )
        val regPreviewE = PythonMiniScriptEngine.buildDataSourcePreview("register", emptyModeECtx, emptyList())
        assertEquals("0", regPreviewE.countLabel)
        assertTrue("Expected empty marker: ${regPreviewE.structureLabel}", regPreviewE.structureLabel.contains("empty"))
        assertTrue("Preview must start with []:\n${regPreviewE.sampleText}", regPreviewE.sampleText.startsWith("[]"))
        assertTrue("Expected Mode E hint:\n${regPreviewE.sampleText}", regPreviewE.sampleText.contains("Mode E"))
        assertTrue("Should include unique key regCbNo", regPreviewE.keys.contains("regCbNo"))
        assertFalse("register must not include report33 key cbNo", regPreviewE.keys.contains("cbNo"))
        assertEquals("list[dict]", regPreviewE.previewStructureLabel)
        assertTrue("Preview tab must show list[dict] schema even when actual is empty", regPreviewE.previewText.contains("list[dict]") && regPreviewE.previewText.contains("\"regCbNo\""))
        assertFalse("register previewText must not contain cbNo", regPreviewE.previewText.contains("\"cbNo\""))

        val feedersPreview = PythonMiniScriptEngine.buildDataSourcePreview("feeders", emptyModeECtx, emptyList())
        assertTrue("Should include unique key fdCbNo", feedersPreview.keys.contains("fdCbNo"))
        assertFalse("feeders must not include report33 key cbNo", feedersPreview.keys.contains("cbNo"))
        assertTrue("feeders previewText must contain fdCbNo", feedersPreview.previewText.contains("\"fdCbNo\""))

        val eventsPreview = PythonMiniScriptEngine.buildDataSourcePreview("events", emptyModeECtx, emptyList())
        assertTrue("Should include unique key evCbNo", eventsPreview.keys.contains("evCbNo"))
        assertFalse("events must not include report33 key cbNo", eventsPreview.keys.contains("cbNo"))
        assertTrue("events previewText must contain evCbNo", eventsPreview.previewText.contains("\"evCbNo\""))

        val report33Preview = PythonMiniScriptEngine.buildDataSourcePreview("report33", emptyModeECtx, emptyList())
        assertTrue("report33 previewText must contain cbNo", report33Preview.previewText.contains("\"cbNo\""))

        val remarksPreview = PythonMiniScriptEngine.buildDataSourcePreview("remarks", null, emptyList())
        assertEquals("0", remarksPreview.countLabel)
        assertTrue(remarksPreview.sampleText.startsWith("{}"))
        assertTrue("remarks previewText must show dict keys", remarksPreview.previewText.contains("\"kv132Remarks\""))

        // User's original loop over empty register returns ""
        val loopOnly = ScriptTokenSpec(
            code = """
for usefull_supply in register:
    usefullsup = usefull_supply["usefulSupply"]
    fd_name = usefull_supply["feederName"]
    CBNO = usefull_supply["regCbNo"]
    if CBNO == "" or fd_name == "" or usefullsup == "":
        return f"CB NO {feeders[5]['fdCbNo']} {feeders[5]['name']} : 2400hrs"
            """.trimIndent(),
            selectedSources = listOf("register", "feeders")
        )
        val loopRes = PythonMiniScriptEngine.evaluate(loopOnly, emptyModeECtx)
        assertTrue(loopRes.ok)
        assertEquals("", loopRes.output)

        // With explicit len(register) == 0 check, fallback returns cleanly
        val safeCheck = ScriptTokenSpec(
            code = """
if len(register) == 0:
    return f"CB NO {feeders[5]['fdCbNo']} {feeders[5]['name']} : 2400hrs | rem={feeders[5]['fdRemark']}"
return "non-empty"
            """.trimIndent(),
            selectedSources = listOf("register", "feeders")
        )
        val safeRes = PythonMiniScriptEngine.evaluate(safeCheck, emptyModeECtx)
        assertTrue(safeRes.ok)
        assertEquals("CB NO 1 Civil Line : 2400hrs | rem=", safeRes.output)

        // With an actual event for CB-1, feeders[5]['fdRemark'] carries the real remark
        val evOut = com.example.core.engine.evaluateWorkbook(
            "R",
            listOf(com.example.core.model.EventRow("e1", "1", "1000", "oc", "1030", "TR", "D")),
            defaults.feeders,
            defaults
        )
        val withEvCtx = emptyModeECtx.copy(
            mode = "R",
            validatedEvents = evOut.validatedEvents,
            registerBlocks = evOut.registerBlocks,
            report33Rows = evOut.report33Rows
        )
        val remRes = PythonMiniScriptEngine.evaluate(
            ScriptTokenSpec(code = "return feeders[5]['fdRemark']", selectedSources = listOf("feeders")),
            withEvCtx
        )
        assertTrue(remRes.ok)
        assertTrue("Expected real remark for CB-1, got '${remRes.output}'", remRes.output.contains("1000"))

        // Verify validateTokenExtras catches conflicts with Remarks customPlaceholders
        val ctxWithPh = emptyModeECtx.copy(
            remarksTemplates = defaults.remarksTemplates.copy(
                customPlaceholders = listOf(com.example.core.model.RemarkCustomPlaceholder("shift_lead", "Raj"))
            )
        )
        val errs = com.example.core.engine.HealthInspector.validateTokenExtras(
            candidateKey = "shift_lead",
            existingTokens = emptyList(),
            editingTokenId = null,
            staticText = "",
            fallbackText = "",
            tokenContext = ctxWithPh
        )
        assertTrue("Expected duplicate conflict against Remarks placeholder, got $errs", errs.any { it.contains("shift_lead") })
    }

    @Test
    fun missingPlusInReturnRaisesSyntaxErrorAndValidJoinWorks() {
        val badCode = """
            def fdremk(fdre):
                if fdre != "":
                    return '\n'fdre
                return ""
            return fdremk("1020 to 1105 s/d 'd'")
        """.trimIndent()
        val badRes = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = badCode), null)
        assertFalse("Expected SyntaxError when '+' is missing between '\\n' and fdre", badRes.ok)
        assertTrue(badRes.error.contains("SyntaxError", ignoreCase = true) || badRes.error.contains("missing", ignoreCase = true))

        val goodCode = """
            def fdremk(fdre):
                if fdre == "":
                    return ""
                return '\n' + fdre
            return "2315hrs" + fdremk("1020 to 1105 s/d 'd'")
        """.trimIndent()
        val goodRes = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = goodCode), null)
        assertTrue(goodRes.error, goodRes.ok)
        assertEquals("2315hrs\n1020 to 1105 s/d 'd'", goodRes.output)
    }
}
