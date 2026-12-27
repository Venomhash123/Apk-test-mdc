package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.HealthInspector
import com.example.core.engine.HealthSeverity
import com.example.core.engine.ReferenceSyncEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReport
import com.example.core.model.BackupPayload
import com.example.core.model.ConditionalTokenBranch
import com.example.core.model.ConditionalTokenSpec
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.ManualTokenSpec
import com.example.core.model.ScriptTokenSpec
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenCombine
import com.example.core.model.TokenConditionClause
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTemplateModeTest {

    private fun sampleContext(): TokenEvalContext {
        val feeders = listOf(
            FeederRow("f1", "72", "132", "PTPJV", "", ""),
            FeederRow("f2", "1", "33", "TOWN-1", "", "")
        )
        val events = listOf(
            EventRow("e1", "72", "1230", "", "1300", "TR", "", ""),
            EventRow("e2", "1", "0105", "", "0110", "BD", "", "")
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
            historyCount = 0,
            remarksTemplates = cfg.remarksTemplates,
            dropdowns = cfg.dropdowns
        )
    }

    @Test
    fun simpleTextModeGeneratesOnceWithoutIteratingAndAllowsFixedTokens() {
        val ctx = sampleContext()
        val fixedSingle = CustomTokenConfig(
            id = "t_single",
            key = "f1_supply",
            spec = TokenSpec(
                source = TokenSources.REPORT33,
                column = "actualSupply",
                rowIdentity = "f2",
                fallbackCb = "1",
                scope = TokenScope.SINGLE
            )
        )
        val fixedAll = CustomTokenConfig(
            id = "t_all",
            key = "trip_count",
            spec = TokenSpec(
                source = TokenSources.EVENTS,
                column = "dur",
                scope = TokenScope.ALL,
                combine = TokenCombine.COUNT
            )
        )
        val manualTok = CustomTokenConfig(
            id = "t_man",
            key = "operator",
            value = "Ramesh",
            manualSpec = ManualTokenSpec(defaultValue = "Ramesh")
        )
        val scriptTok = CustomTokenConfig(
            id = "t_sc",
            key = "tag_line",
            scriptSpec = ScriptTokenSpec(code = "return 'OK-' + str(len(events))")
        )
        val tokens = listOf(fixedSingle, fixedAll, manualTok, scriptTok)

        val tpl = TextTemplateConfig(
            id = "tpl_simple",
            name = "Daily Summary",
            source = "report33",
            headerTemplate = "Date: {date}",
            itemTemplate = "{feederDisplay}: {actualSupply}",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "By: {operator}",
            mode = TextTemplateConfig.MODE_SIMPLE,
            simpleTextTemplate = "Rows={totalRows}\nEvents={trip_count}\nTag={tag_line}\nTown={f1_supply}"
        )

        val out = generateTextReport(tpl, "26/12/2026", ctx.report33Rows, tokens, ctx)
        assertTrue("Expected Date line: $out", out.contains("Date: 26/12/2026"))
        assertTrue("Expected fixed script token: $out", out.contains("Tag=OK-2"))
        assertTrue("Expected fixed count token: $out", out.contains("Events="))
        assertTrue("Expected footer: $out", out.contains("By: Ramesh"))
        // Only generated ONCE (not repeated per row)
        assertEquals(1, out.lines().count { it.startsWith("Tag=OK-2") })

        val issues = HealthInspector.validateTextTemplateDetailed(tpl, tokens, ctx)
        assertTrue("Expected no issues for valid fixed tokens, got: $issues", issues.isEmpty())
    }

    @Test
    fun simpleTextModeWarnsOnIteratingTableFieldsAndRowTokens() {
        val ctx = sampleContext()
        val rowTok = CustomTokenConfig(
            id = "t_row",
            key = "row_supply",
            spec = TokenSpec(
                source = TokenSources.REPORT33,
                column = "actualSupply",
                scope = TokenScope.ROW
            )
        )
        val rowCondTok = CustomTokenConfig(
            id = "t_cond_row",
            key = "row_flag",
            conditionalSpec = ConditionalTokenSpec(
                branches = listOf(
                    ConditionalTokenBranch(
                        clauses = listOf(
                            TokenConditionClause(
                                source = "REPORT33",
                                column = "actualSupply",
                                rowIdentity = "",
                                fallbackCb = "",
                                op = "not_empty"
                            )
                        ),
                        resultValue = "YES"
                    )
                ),
                elseValue = "NO"
            )
        )
        val fnTok = CustomTokenConfig(
            id = "t_fn",
            key = "fmt_t",
            scriptSpec = ScriptTokenSpec(
                code = "return '[' + str(t) + ']'",
                params = listOf("t")
            )
        )
        val tokens = listOf(rowTok, rowCondTok, fnTok)

        val simpleTpl = TextTemplateConfig(
            id = "tpl_bad_simple",
            name = "Bad Simple",
            source = "report33",
            headerTemplate = "",
            itemTemplate = "",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "",
            mode = TextTemplateConfig.MODE_SIMPLE,
            simpleTextTemplate = "{feederDisplay} {row_supply} {row_flag} {fmt_t(tripSe)}"
        )

        val detailed = HealthInspector.validateTextTemplateDetailed(simpleTpl, tokens, ctx)
        assertTrue("Expected warning for feederDisplay: $detailed", detailed.any { it.isWarning && it.message.contains("feederDisplay") })
        assertTrue("Expected warning for row_supply: $detailed", detailed.any { it.isWarning && it.message.contains("row_supply") })
        assertTrue("Expected warning for row_flag: $detailed", detailed.any { it.isWarning && it.message.contains("row_flag") })
        assertTrue("Expected warning for fmt_t(tripSe): $detailed", detailed.any { it.isWarning && it.message.contains("tripSe") })

        // Surface in HealthInspector.inspectAll as WARNING severity
        val cfg = DefaultConfig.create().copy(
            customTokens = tokens,
            textTemplate = simpleTpl,
            textTemplates = listOf(simpleTpl)
        )
        val allIssues = HealthInspector.inspectAll(cfg, emptyList(), ctx)
        assertTrue(
            "Expected WARNING in HealthInspector: $allIssues",
            allIssues.any { it.severity == HealthSeverity.WARNING && it.category == "Text Templates" }
        )

        // Meanwhile, Item Template mode allows BOTH iterating and fixed tokens cleanly!
        val itemTpl = simpleTpl.copy(
            id = "tpl_good_item",
            name = "Good Item",
            mode = TextTemplateConfig.MODE_ITEM,
            sources = listOf("report33", "register"),
            itemTemplate = "{feederDisplay} {row_supply} {row_flag} {fmt_t(tripSe)}"
        )
        val itemIssues = HealthInspector.validateTextTemplateDetailed(itemTpl, tokens, ctx)
        assertTrue("Expected Item mode to allow both iterating & fixed tokens, got: $itemIssues", itemIssues.isEmpty())

        // Simple mode must NOT silently substitute row fields like feederDisplay
        val rendered = generateTextReport(simpleTpl, "26/12/2026", ctx.report33Rows, tokens, ctx)
        assertFalse("Should not silently pick PTPJV in Simple mode: $rendered", rendered.contains("PTPJV"))
    }

    @Test
    fun backupAndRenameSyncCoverSimpleTextMode() {
        val defaults = DefaultConfig.create()
        val tpl = defaults.textTemplate.copy(
            mode = TextTemplateConfig.MODE_SIMPLE,
            simpleTextTemplate = "Summary: {old_val} | {old_fn(1)}"
        )
        val cfg = defaults.copy(textTemplate = tpl, textTemplates = listOf(tpl))

        val (renamed, _) = ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "old_val", "new_val")
        assertTrue(renamed.textTemplate.simpleTextTemplate.contains("{new_val}"))
        assertTrue(renamed.textTemplates.first().simpleTextTemplate.contains("{new_val}"))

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
        val back = BackupCodec.importBackup(json).getOrThrow().payload.config.textTemplates.first()
        assertEquals(TextTemplateConfig.MODE_SIMPLE, back.mode)
        assertEquals("Summary: {new_val} | {old_fn(1)}", back.simpleTextTemplate)
    }

    @Test
    fun crossVerifyAuditFixesWork() {
        val ctx = sampleContext()

        // 1. extractTokenKeys finds both {fn(args)} and {plain}
        val keys = com.example.core.engine.TokenEngine.extractTokenKeys("{my_fn(tripSe, 1)} | {fixed_tok}")
        assertEquals(listOf("my_fn", "fixed_tok"), keys)

        // 2. validateBeforeExport catches missing function token & syntax-broken function script token
        val badFn = CustomTokenConfig(
            id = "bad_fn",
            key = "bad_fn",
            scriptSpec = ScriptTokenSpec(code = "if x == 1", params = listOf("x"))
        )
        val issues = com.example.core.engine.TokenEngine.validateBeforeExport(
            textsToScan = listOf("{missing_fn(1)} {bad_fn(2)}"),
            tokens = listOf(badFn),
            context = ctx
        )
        assertTrue("Expected missing_fn issue: $issues", issues.any { it.key == "missing_fn" })
        assertTrue("Expected bad_fn syntax issue: $issues", issues.any { it.key == "bad_fn" && it.message.contains("syntax") })

        // 3. propagateTokenRename updates main template skipValue too
        val defaults = DefaultConfig.create()
        val tpl = defaults.textTemplate.copy(skipValue = "{old_limit}")
        val cfg = defaults.copy(textTemplate = tpl, textTemplates = listOf(tpl))
        val (renamed, _) = ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "old_limit", "new_limit")
        assertEquals("{new_limit}", renamed.textTemplate.skipValue)
        assertEquals("{new_limit}", renamed.textTemplates.first().skipValue)
    }
}
