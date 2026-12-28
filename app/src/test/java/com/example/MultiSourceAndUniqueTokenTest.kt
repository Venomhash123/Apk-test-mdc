package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.DefaultTokensCatalog
import com.example.core.engine.HealthInspector
import com.example.core.engine.HealthSeverity
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.formatRemarkTemplate
import com.example.core.engine.generateTextReportForSource
import com.example.core.engine.ExtraAndHighlightEngine
import com.example.core.model.BackupPayload
import com.example.core.model.CustomTabConfig
import com.example.core.model.CustomTabRow
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.ExtraColumnConfig
import com.example.core.model.FeederRow
import com.example.core.model.HighlightColor
import com.example.core.model.HighlightCondition
import com.example.core.model.HighlightJoin
import com.example.core.model.HighlightOp
import com.example.core.model.HighlightRuleConfig
import com.example.core.model.ManualTokenSpec
import com.example.core.model.RemarkCustomPlaceholder
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenScope
import com.example.core.model.TokenSourceRef
import com.example.core.model.TokenSpec
import com.example.core.model.TokenStatus
import com.example.ui.MainTab
import com.example.ui.ReportSubTab
import com.example.ui.ToolkitUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiSourceAndUniqueTokenTest {

    private fun sampleFeeders() = listOf(
        FeederRow(id = "f1", cbNo = "1", kv = "33", name = "City", hideIn33kV = "Y", isJackBus = "N"),
        FeederRow(id = "f2", cbNo = "2", kv = "33", name = "Rural", hideIn33kV = "Y", isJackBus = "N")
    )

    private fun sampleEvents() = listOf(
        EventRow(id = "e1", cbNo = "1", se = "0500", flag = "OC", tak = "0600", type = "TR", side = "D")
    )

    private fun sampleCustomTab() = CustomTabConfig(
        id = "notes_tab",
        name = "Shift Notes",
        columns = listOf(
            ExtraColumnConfig(id = "col_cb", label = "CB"),
            ExtraColumnConfig(id = "col_note", label = "Operator Note")
        )
    )

    private fun sampleContext(): TokenEvalContext {
        val feeders = sampleFeeders()
        val events = sampleEvents()
        val tab = sampleCustomTab()
        val config = DefaultConfig.create().copy(feeders = feeders, customTabs = listOf(tab))
        val out = evaluateWorkbook("R", events, feeders, config, emptyMap())
        return TokenEvalContext(
            date = "23/12/2026",
            mode = "R",
            feeders = feeders,
            validatedEvents = out.validatedEvents,
            registerBlocks = out.registerBlocks,
            report33Rows = out.report33Rows,
            historyCount = 3,
            errorCount = out.errorCount,
            customTabs = listOf(tab),
            customTabData = mapOf(
                tab.id to listOf(
                    CustomTabRow(id = "r1", cells = mapOf("col_cb" to "1", "col_note" to "Line OK"))
                )
            )
        )
    }

    @Test
    fun defaultTokensCatalogHasStrictlyUniqueKeysAndReturnMeta() {
        val catalog = DefaultTokensCatalog.buildCatalog(sampleContext())
        val seen = HashSet<String>()
        val duplicates = ArrayList<String>()
        for (info in catalog) {
            val low = info.key.trim().lowercase()
            if (!seen.add(low)) duplicates.add(info.key)
            assertTrue("Missing returnType for ${info.key}", info.returnType.isNotBlank())
            assertTrue("Missing returnExample for ${info.key}", info.returnExample.isNotBlank())
        }
        assertTrue("Duplicate built-in tokens found: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun findReservedBuiltInSourceAndHealthBlockDuplicates() {
        val ctx = sampleContext()
        assertEquals("33 kV Report", TokenEngine.findReservedBuiltInSource("cbNo"))
        assertEquals("Register", TokenEngine.findReservedBuiltInSource("regCbNo"))
        assertEquals("Events", TokenEngine.findReservedBuiltInSource("evCbNo"))
        assertEquals("Feeders", TokenEngine.findReservedBuiltInSource("fdCbNo"))
        assertEquals("Remarks Template", TokenEngine.findReservedBuiltInSource("remarkSe"))
        assertEquals("Remarks Custom Placeholder", TokenEngine.findReservedBuiltInSource("shiftTag", listOf(RemarkCustomPlaceholder("shiftTag", "Day"))))
        assertNull(TokenEngine.findReservedBuiltInSource("brandNewUniqueToken"))

        val badConfig = DefaultConfig.create().copy(
            feeders = ctx.feeders,
            customTokens = listOf(
                CustomTokenConfig(id = "t1", key = "actualSupply", value = "12"),
                CustomTokenConfig(id = "t2", key = "my_flag", value = "X")
            ),
            remarksTemplates = DefaultConfig.defaultRemarksTemplates().copy(
                customPlaceholders = listOf(
                    RemarkCustomPlaceholder(key = "se", value = "dup"),
                    RemarkCustomPlaceholder(key = "my_flag", value = "dup")
                )
            )
        )
        val issues = HealthInspector.inspectAll(badConfig, sampleEvents(), ctx)
            .filter { it.severity == HealthSeverity.ERROR }
        assertTrue("Expected error for custom token colliding with built-in", issues.any { it.id == "tok_res_t1" })
        assertTrue("Expected error for remarks placeholder colliding with built-in", issues.any { it.id == "rem_ph_dup_bi_se" })
        assertTrue("Expected error for remarks placeholder colliding with custom token", issues.any { it.id == "rem_ph_dup_tok_my_flag" })
        issues.forEach {
            assertTrue("Issue reason blank for ${it.id}", it.reason.isNotBlank())
            assertTrue("Issue solution blank for ${it.id}", it.solution.isNotBlank())
        }
    }

    @Test
    fun multiSourceTextTemplateCombinesAllAppSources() {
        val ctx = sampleContext()
        val manual = CustomTokenConfig(
            id = "m1",
            key = "shift_lead",
            value = "Amit",
            manualSpec = ManualTokenSpec()
        )
        val tpl = TextTemplateConfig(
            id = "multi1",
            name = "Multi",
            source = "report33",
            sources = listOf("report33", "register", "events", "feeders", "CUSTOM_TAB:notes_tab", "inputs", "meta"),
            headerTemplate = "D={date} M={mode}",
            itemTemplate = "{cbNo}|{feederDisplay}|{regCbNo}|{evCbNo}:{flag}|{fdCbNo}:{kv}|{col_note}|{shift_lead}",
            skipCondition = "",
            itemSeparator = "\\n",
            footerTemplate = "V={validCount}"
        )
        val errs = HealthInspector.validateTextTemplateIssues(tpl, listOf(manual), ctx)
        assertTrue("Unexpected template errors: $errs", errs.isEmpty())

        val rendered = generateTextReportForSource(tpl, "23/12/2026", ctx, listOf(manual))
        assertTrue("Header missing meta: $rendered", rendered.contains("D=23/12/2026 M=R"))
        assertTrue("Row 1 missing multi-source fields: $rendered", rendered.contains("1|City, (CB-1)|1|1:OC|1:33|Line OK|Amit"))
        assertTrue("Row 2 leaked raw placeholder: $rendered", !rendered.contains("{regCbNo}") && !rendered.contains("{evCbNo}") && !rendered.contains("{col_note}"))
        assertTrue("Footer missing validCount: $rendered", rendered.contains("V=1"))
    }

    @Test
    fun multiSourcePickedTokenFallbackAndJoinModes() {
        val ctx = sampleContext()
        val fallbackTok = CustomTokenConfig(
            id = "tf1",
            key = "fb_tok",
            spec = TokenSpec(
                source = TokenSources.EVENTS,
                column = "flag",
                rowIdentity = "f2", // no events on feeder 2
                fallbackCb = "2",
                scope = TokenScope.SINGLE,
                extraSources = listOf(
                    TokenSourceRef(source = TokenSources.FEEDERS, column = "name", rowIdentity = "f2", fallbackCb = "2")
                ),
                combineSources = "fallback"
            )
        )
        val resFb = TokenEngine.evaluateToken(fallbackTok, ctx, listOf(fallbackTok))
        assertEquals(TokenStatus.OK, resFb.status)
        assertEquals("Rural", resFb.resolvedValue)

        val joinTok = CustomTokenConfig(
            id = "tj1",
            key = "jn_tok",
            spec = TokenSpec(
                source = TokenSources.FEEDERS,
                column = "name",
                rowIdentity = "f1",
                fallbackCb = "1",
                scope = TokenScope.SINGLE,
                extraSources = listOf(
                    TokenSourceRef(source = TokenSources.EVENTS, column = "flag", rowIdentity = "f1", fallbackCb = "1")
                ),
                combineSources = "join",
                sourcesSeparator = " - "
            )
        )
        val resJoin = TokenEngine.evaluateToken(joinTok, ctx, listOf(joinTok))
        assertEquals(TokenStatus.OK, resJoin.status)
        assertEquals("City - OC", resJoin.resolvedValue)
    }

    @Test
    fun backupCodecRoundTripsMultiSourceTemplateAndToken() {
        val multiTpl = TextTemplateConfig(
            id = "t_multi",
            name = "Multi Tpl",
            source = "report33",
            sources = listOf("report33", "register", "events", "custom:notes_tab"),
            headerTemplate = "H",
            itemTemplate = "{cbNo} {regCbNo} {evCbNo}",
            skipCondition = "",
            itemSeparator = "\\n",
            footerTemplate = "F"
        )
        val multiTok = CustomTokenConfig(
            id = "tok_multi",
            key = "combo_val",
            spec = TokenSpec(
                source = TokenSources.EVENTS,
                column = "flag",
                rowIdentity = "f1",
                fallbackCb = "1",
                extraSources = listOf(
                    TokenSourceRef(source = TokenSources.FEEDERS, column = "kv", rowIdentity = "f1", fallbackCb = "1")
                ),
                combineSources = "join",
                sourcesSeparator = " | "
            )
        )
        val cfg = DefaultConfig.create().copy(
            textTemplate = multiTpl,
            textTemplates = listOf(multiTpl),
            activeTextTemplateId = multiTpl.id,
            customTokens = listOf(multiTok)
        )
        val payload = BackupPayload(
            exportedAt = "2026-12-23T00:00:00.000Z",
            date = "23/12/2026",
            mode = "R",
            isDarkTheme = true,
            events = sampleEvents(),
            feeders = sampleFeeders(),
            config = cfg,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, payload.exportedAt)
        val imported = BackupCodec.importBackup(json).getOrThrow().payload
        val rtTpl = imported.config.effectiveTextTemplates().first()
        assertEquals(listOf("report33", "register", "events", "custom:notes_tab"), rtTpl.effectiveSources())
        val rtTok = imported.config.customTokens.first()
        assertNotNull(rtTok.spec)
        assertEquals("join", rtTok.spec?.combineSources)
        assertEquals(" | ", rtTok.spec?.sourcesSeparator)
        assertEquals(1, rtTok.spec?.extraSources?.size)
        assertEquals(TokenSources.FEEDERS, rtTok.spec?.extraSources?.first()?.source)
    }

    @Test
    fun legacyAliasesRemainCompatible() {
        val ctx = sampleContext()
        val singleEvents = TextTemplateConfig(
            id = "leg_ev",
            name = "Strict Events",
            source = "events",
            headerTemplate = "",
            itemTemplate = "{evCbNo}:{se}-{tak}({dur})",
            skipCondition = "",
            itemSeparator = "\\n",
            footerTemplate = ""
        )
        val rendered = generateTextReportForSource(singleEvents, "23/12/2026", ctx)
        assertEquals("1:0500-0600(0100)", rendered)

        val legacyEvents = singleEvents.copy(itemTemplate = "{cbNo}:{se}-{tak}({dur})")
        val legacyRendered = generateTextReportForSource(legacyEvents, "23/12/2026", ctx)
        org.junit.Assert.assertFalse("events must not emit legacy report33 key cbNo", legacyRendered.startsWith("1:"))

        val ev = ctx.parsedValidEvents.first()
        val fd = sampleFeeders().first()
        val legacyRemark = formatRemarkTemplate(
            template = "{se}->{tak} ({dur})",
            seHHMM = ev.seHHMM,
            takHHMM = ev.takHHMM,
            seMin = ev.seMin,
            takMin = ev.takMin,
            flag = ev.flag,
            side = ev.side,
            rawSide = ev.rawSide,
            typeCode = ev.customTypeCode ?: ev.normalizedType.name,
            cbNo = ev.cbNo,
            feederName = fd.name,
            kv = fd.kv,
            dropdowns = DefaultConfig.defaultDropdowns()
        )
        assertEquals("0500->0600 (0100)", legacyRemark)
        val newRemark = formatRemarkTemplate(
            template = "{remarkSe}->{remarkTak} ({remarkDur})",
            seHHMM = ev.seHHMM,
            takHHMM = ev.takHHMM,
            seMin = ev.seMin,
            takMin = ev.takMin,
            flag = ev.flag,
            side = ev.side,
            rawSide = ev.rawSide,
            typeCode = ev.customTypeCode ?: ev.normalizedType.name,
            cbNo = ev.cbNo,
            feederName = fd.name,
            kv = fd.kv,
            dropdowns = DefaultConfig.defaultDropdowns()
        )
        assertEquals("0500->0600 (0100)", newRemark)
    }

    @Test
    fun perTabZoomIsIndependent() {
        val base = ToolkitUiState(
            config = DefaultConfig.create().copy(customTabs = listOf(sampleCustomTab())),
            sheetZoomScale = 1.0f,
            tabZoomScales = mapOf(
                "events" to 1.3f,
                "feeders" to 0.8f,
                "register" to 1.1f,
                "report33" to 1.5f,
                "inputs" to 0.9f,
                "custom:notes_tab" to 1.2f
            )
        )
        assertEquals(1.3f, base.copy(activeTab = MainTab.EVENTS).currentSheetZoom, 0.001f)
        assertEquals(0.8f, base.copy(activeTab = MainTab.FEEDERS).currentSheetZoom, 0.001f)
        assertEquals(1.1f, base.copy(activeTab = MainTab.REPORTS, activeReportTab = ReportSubTab.REGISTER).currentSheetZoom, 0.001f)
        assertEquals(1.5f, base.copy(activeTab = MainTab.REPORTS, activeReportTab = ReportSubTab.REPORT_33KV).currentSheetZoom, 0.001f)
        assertEquals(0.9f, base.copy(activeTab = MainTab.INPUTS).currentSheetZoom, 0.001f)
        assertEquals(1.2f, base.copy(activeCustomTabId = "notes_tab").currentSheetZoom, 0.001f)
    }

    @Test
    fun registerHighlightRulesEvaluateAndRoundTrip() {
        val feeders = sampleFeeders()
        val events = sampleEvents()
        val rule = HighlightRuleConfig(
            id = "reg_hl_1",
            name = "CB 1 Trip",
            enabled = true,
            join = HighlightJoin.AND,
            conditions = listOf(
                HighlightCondition(field = "cbNo", op = HighlightOp.EQ, value = "1")
            ),
            color = HighlightColor.RED,
            message = "Check CB 1"
        )
        val cfg = DefaultConfig.create().copy(
            feeders = feeders,
            registerHighlightRules = listOf(rule)
        )
        val out = evaluateWorkbook("R", events, feeders, cfg, emptyMap())
        val key = ExtraAndHighlightEngine.registerRowHighlightKey("1", 0)
        val hl = out.registerHighlights[key]
        assertNotNull("Expected register highlight for $key", hl)
        assertEquals(HighlightColor.RED, hl?.color)
        assertEquals("Check CB 1", hl?.message)

        val payload = BackupPayload(
            exportedAt = "2026-12-23T00:00:00.000Z",
            date = "23/12/2026",
            mode = "R",
            isDarkTheme = true,
            events = events,
            feeders = feeders,
            config = cfg,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, payload.exportedAt)
        val imported = BackupCodec.importBackup(json).getOrThrow().payload
        assertEquals(1, imported.config.registerHighlightRules.size)
        assertEquals("reg_hl_1", imported.config.registerHighlightRules.first().id)
        assertEquals("Check CB 1", imported.config.registerHighlightRules.first().message)
    }

    @Test
    fun defaultConfigFromUserBackupIsCleanAndComplete() {
        val cfg = DefaultConfig.create()
        assertEquals(15, cfg.feeders.size)
        assertEquals(6, cfg.dropdowns.flag.size)
        assertEquals(
            cfg.dropdowns.flag.size,
            cfg.dropdowns.flag.map { it.code.trim().lowercase() }.distinct().size
        )
        assertTrue(cfg.customTokens.isEmpty())
        assertTrue(cfg.textTemplate.footerTemplate.contains("40-MVA T/F I-"))
        assertTrue(cfg.textTemplate.footerTemplate.contains("CB NO 74 STB NAGAR - 2400"))

        val out = evaluateWorkbook("R", emptyList(), cfg.feeders, cfg, emptyMap())
        val ctx = TokenEvalContext(
            date = "23/12/2026",
            mode = "R",
            feeders = cfg.feeders,
            validatedEvents = out.validatedEvents,
            registerBlocks = out.registerBlocks,
            report33Rows = out.report33Rows,
            historyCount = 0,
            errorCount = out.errorCount
        )
        val errors = HealthInspector.inspectAll(cfg, emptyList(), ctx)
            .filter { it.severity == HealthSeverity.ERROR }
        assertTrue("Expected zero Health errors on default config, got: $errors", errors.isEmpty())
    }
}
