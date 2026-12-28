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
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.ManualTokenSpec
import com.example.core.model.ScriptTokenSpec
import com.example.core.model.TextBlockType
import com.example.core.model.TextTemplateBlock
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TextTemplateSection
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
        assertTrue("Expected ERROR for feederDisplay: $detailed", detailed.any { !it.isWarning && it.message.contains("feederDisplay") })
        assertTrue("Expected ERROR for row_supply: $detailed", detailed.any { !it.isWarning && it.message.contains("row_supply") })
        assertTrue("Expected ERROR for row_flag: $detailed", detailed.any { !it.isWarning && it.message.contains("row_flag") })
        assertTrue("Expected ERROR for fmt_t(tripSe): $detailed", detailed.any { !it.isWarning && it.message.contains("tripSe") })

        // Surface in HealthInspector.inspectAll as ERROR severity (plus non-iterating PDF Summary Title & Tab Export Header)
        val cfg = DefaultConfig.create().copy(
            customTokens = tokens,
            textTemplate = simpleTpl,
            textTemplates = listOf(simpleTpl),
            registerLayout = DefaultConfig.defaultRegisterLayout().copy(pdfSummaryTitle = "Summary {evCbNo}"),
            customTabs = listOf(CustomTabConfig(id = "shift", name = "Shift", exportHeader = "Header {row_supply}"))
        )
        val allIssues = HealthInspector.inspectAll(cfg, emptyList(), ctx)
        assertTrue(
            "Expected ERROR in HealthInspector for Text Templates: $allIssues",
            allIssues.any { it.severity == HealthSeverity.ERROR && it.category == "Text Templates" && it.title.contains("iteration-only") }
        )
        assertTrue(
            "Expected ERROR for PDF Summary Title: $allIssues",
            allIssues.any { it.severity == HealthSeverity.ERROR && it.title.contains("PDF Summary Title") }
        )
        assertTrue(
            "Expected ERROR for Custom Tab Export Header: $allIssues",
            allIssues.any { it.severity == HealthSeverity.ERROR && it.title.contains("Export Header") }
        )

        // Strict unique key check: register/events/feeders do NOT accept report33's cbNo anymore
        assertFalse(HealthInspector.validPlaceholdersForSource("register").contains("cbno"))
        assertFalse(HealthInspector.validPlaceholdersForSource("events").contains("cbno"))
        assertFalse(HealthInspector.validPlaceholdersForSource("feeders").contains("cbno"))
        assertTrue(HealthInspector.validPlaceholdersForSource("report33").contains("cbno"))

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

        // Extra section Title must NOT allow iterable tokens
        val badSecTitleTpl = itemTpl.copy(
            extraSections = listOf(
                TextTemplateSection("s1", "Line {fdCbNo}", "feeders", "{fdCbNo}: {name}")
            )
        )
        val secIssues = HealthInspector.validateTextTemplateDetailed(badSecTitleTpl, tokens, ctx)
        assertTrue("Expected ERROR for iterable token in Section Title: $secIssues", secIssues.any { !it.isWarning && it.message.contains("Section 1 Title") })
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

    @Test
    fun unifiedBlockBasedTextTemplateWorksEndToEnd() {
        val ctx = sampleContext()
        val fixedTok = CustomTokenConfig(
            id = "t_hdr",
            key = "shift_tag",
            value = "Morning",
            manualSpec = ManualTokenSpec(defaultValue = "Morning")
        )
        val rowTok = CustomTokenConfig(
            id = "t_row_u",
            key = "row_val",
            spec = TokenSpec(
                source = TokenSources.REPORT33,
                column = "actualSupply",
                scope = TokenScope.ROW
            )
        )
        val tokens = listOf(fixedTok, rowTok)

        // Multiple Simple Boxes + multiple Item Boxes in custom interleaved order
        val blockTpl = TextTemplateConfig(
            id = "tpl_blocks",
            name = "Unified Report",
            source = "report33",
            headerTemplate = "",
            itemTemplate = "",
            skipCondition = "",
            itemSeparator = "\n",
            footerTemplate = "",
            blocks = listOf(
                TextTemplateBlock(
                    id = "b1",
                    type = TextBlockType.SIMPLE.raw,
                    text = "Shift: {shift_tag} | Date: {date}"
                ),
                TextTemplateBlock(
                    id = "b2",
                    type = TextBlockType.ITEM.raw,
                    title = "*33 kV:*",
                    source = "feeders",
                    sources = listOf("feeders", "report33"),
                    itemTemplate = "CB-{fdCbNo} {name}: {actualSupply}",
                    itemSeparator = "\n",
                    filterField = "kv",
                    filterOp = "=",
                    filterValue = "33"
                ),
                TextTemplateBlock(
                    id = "b3",
                    type = TextBlockType.SIMPLE.raw,
                    text = "--- Mid Note ---"
                ),
                TextTemplateBlock(
                    id = "b4",
                    type = TextBlockType.ITEM.raw,
                    title = "*132 kV:*",
                    source = "feeders",
                    sources = listOf("feeders"),
                    itemTemplate = "CB-{fdCbNo} {name}",
                    itemSeparator = ", ",
                    filterField = "kv",
                    filterOp = "=",
                    filterValue = "132"
                ),
                TextTemplateBlock(
                    id = "b5",
                    type = TextBlockType.SIMPLE.raw,
                    text = "Total rows: {totalRows}"
                )
            )
        )

        val out = generateTextReport(blockTpl, "26/12/2026", ctx.report33Rows, tokens, ctx)
        val idxShift = out.indexOf("Shift: Morning | Date: 26/12/2026")
        val idx33 = out.indexOf("*33 kV:*")
        val idxTown = out.indexOf("CB-1 TOWN-1:")
        val idxMid = out.indexOf("--- Mid Note ---")
        val idx132 = out.indexOf("*132 kV:*")
        val idxPtp = out.indexOf("CB-72 PTPJV")
        val idxFooter = out.indexOf("Total rows:")
        assertTrue("Expected exact block ordering, got:\n$out", idxShift >= 0 && idxShift < idx33 && idx33 < idxTown && idxTown < idxMid && idxMid < idx132 && idx132 < idxPtp && idxPtp < idxFooter)

        // Valid block template has 0 Health issues
        val okIssues = HealthInspector.validateTextTemplateDetailed(blockTpl, tokens, ctx)
        assertTrue("Expected 0 issues for valid unified block template, got: $okIssues", okIssues.isEmpty())

        // Strict iteration-only ERROR on Simple Box AND Item Box Title
        val badBlockTpl = blockTpl.copy(
            blocks = listOf(
                TextTemplateBlock(id = "bs", type = TextBlockType.SIMPLE.raw, text = "{feederDisplay} {row_val}"),
                TextTemplateBlock(id = "bi", type = TextBlockType.ITEM.raw, title = "Line {evCbNo}", source = "events", sources = listOf("events"), itemTemplate = "{evCbNo}: {se}")
            )
        )
        val badIssues = HealthInspector.validateTextTemplateDetailed(badBlockTpl, tokens, ctx)
        assertTrue("Expected ERROR for feederDisplay in Simple Box 1: $badIssues", badIssues.any { !it.isWarning && it.message.contains("Simple Box 1") && it.message.contains("feederDisplay") })
        assertTrue("Expected ERROR for row_val in Simple Box 1: $badIssues", badIssues.any { !it.isWarning && it.message.contains("Simple Box 1") && it.message.contains("row_val") })
        assertTrue("Expected ERROR for evCbNo in Item Box 2 Title: $badIssues", badIssues.any { !it.isWarning && it.message.contains("Item Box 2 Title") && it.message.contains("evCbNo") })

        // BackupCodec round-trip + ReferenceSyncEngine rename propagation
        val defaults = DefaultConfig.create()
        val cfg = defaults.copy(textTemplate = blockTpl, textTemplates = listOf(blockTpl))
        val (renamed, _) = ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "shift_tag", "duty_tag")
        assertTrue(renamed.textTemplate.blocks.first().text.contains("{duty_tag}"))
        assertTrue(renamed.textTemplates.first().blocks.first().text.contains("{duty_tag}"))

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
        val restored = BackupCodec.importBackup(json).getOrThrow().payload.config.textTemplates.first()
        assertEquals(5, restored.blocks.size)
        assertEquals(TextBlockType.SIMPLE.raw, restored.blocks[0].type)
        assertEquals("Shift: {duty_tag} | Date: {date}", restored.blocks[0].text)
        assertEquals(TextBlockType.ITEM.raw, restored.blocks[1].type)
        assertEquals(listOf("feeders", "report33"), restored.blocks[1].effectiveSources())
        assertEquals("33", restored.blocks[1].filterValue)

        // Blank template defaults to 1 Simple Box
        val blankTpl = TextTemplateConfig(
            id = "tpl_blank", name = "Blank", source = "report33",
            headerTemplate = "", itemTemplate = "", skipCondition = "",
            itemSeparator = "\\n", footerTemplate = ""
        )
        val editableBlank = blankTpl.toEditableBlocks()
        assertEquals(1, editableBlank.size)
        assertTrue(editableBlank.first().isSimple())

        // Legacy template converts cleanly to Simple + Item + Simple blocks
        val legacyTpl = TextTemplateConfig(
            id = "tpl_leg", name = "Legacy", source = "feeders",
            headerTemplate = "HDR", itemTemplate = "{fdCbNo}", skipCondition = "",
            itemSeparator = "\\n", footerTemplate = "FTR"
        )
        val converted = legacyTpl.toEditableBlocks()
        assertEquals(3, converted.size)
        assertTrue(converted[0].isSimple() && converted[0].text == "HDR")
        assertTrue(converted[1].isItem() && converted[1].itemTemplate == "{fdCbNo}" && converted[1].effectiveSources() == listOf("feeders"))
        assertTrue(converted[2].isSimple() && converted[2].text == "FTR")
    }
}
