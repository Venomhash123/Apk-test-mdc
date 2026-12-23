package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.build33KvReport
import com.example.core.engine.evaluateWorkbook
import com.example.core.engine.generateTextReport
import com.example.core.engine.toParsedValidEvents
import com.example.core.model.BackupPayload
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.FeederRow
import com.example.core.model.TextTemplateConfig
import com.example.core.model.TokenCombine
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import com.example.core.model.TokenStatus
import com.example.core.model.ToolkitConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokensPhase7Test {

    private fun ev(
        index: Int,
        cbNo: String,
        se: String,
        flag: String,
        tak: String,
        type: String,
        side: String,
        jackBusCb: String = ""
    ) = EventRow(
        id = "ev-$index",
        cbNo = cbNo,
        se = se,
        flag = flag,
        tak = tak,
        type = type,
        side = side,
        jackBusCb = jackBusCb
    )

    private fun buildContext(
        mode: String,
        events: List<EventRow>,
        feeders: List<FeederRow>,
        config: ToolkitConfig,
        date: String = "12/22/2026"
    ): TokenEvalContext {
        val out = evaluateWorkbook(mode, events, feeders, config)
        return TokenEvalContext(
            date = date,
            mode = mode,
            feeders = feeders,
            validatedEvents = out.validatedEvents,
            registerBlocks = out.registerBlocks,
            report33Rows = out.report33Rows,
            historyCount = 3,
            errorCount = out.errorCount
        )
    }

    @Test
    fun civilLineUpyogiTracksLifecycle() {
        val config = DefaultConfig.create()
        val civilFeeder = config.feeders.first { it.cbNo == "1" }
        val token = CustomTokenConfig(
            id = "tok-civil-upyogi",
            key = "civil_upyogi",
            description = "Register > Civil Line > Upyogi supply",
            spec = TokenSpec(
                source = TokenSources.REGISTER,
                scope = TokenScope.SINGLE,
                rowIdentity = civilFeeder.id,
                fallbackCb = civilFeeder.cbNo,
                column = "usefulSupply",
                format = TokenFormat.RAW
            )
        )

        // 1) With event 1|0915|oc|1045|TR|D -> 2230
        val events1 = listOf(ev(1, "1", "0915", "oc", "1045", "TR", "D"))
        val res1 = TokenEngine.evaluateToken(token, buildContext("R", events1, config.feeders, config), listOf(token))
        assertEquals(TokenStatus.OK, res1.status)
        assertEquals("2230", res1.resolvedValue)

        // 2) Delete event -> 2400
        val res2 = TokenEngine.evaluateToken(token, buildContext("R", emptyList(), config.feeders, config), listOf(token))
        assertEquals(TokenStatus.OK, res2.status)
        assertEquals("2400", res2.resolvedValue)

        // 3) Rename feeder AND change CB -> still works because rowIdentity is feeder.id
        val renamedFeeders = config.feeders.map {
            if (it.id == civilFeeder.id) it.copy(name = "Civil Line New", cbNo = "11") else it
        }
        val renamedEvents = listOf(ev(1, "11", "0915", "oc", "1045", "TR", "D"))
        val res3 = TokenEngine.evaluateToken(token, buildContext("R", renamedEvents, renamedFeeders, config), listOf(token))
        assertEquals(TokenStatus.OK, res3.status)
        assertEquals("2230", res3.resolvedValue)

        // 4) Delete feeder -> BROKEN (not "0")
        val withoutCivil = config.feeders.filterNot { it.id == civilFeeder.id }
        val res4 = TokenEngine.evaluateToken(token, buildContext("R", events1, withoutCivil, config), listOf(token))
        assertEquals(TokenStatus.BROKEN, res4.status)
        assertTrue(res4.resolvedValue != "0")
    }

    @Test
    fun complexDayMatchesExpectedCb1AndCb5Values() {
        val base = DefaultConfig.create()
        val config = base.copy(
            dropdowns = base.dropdowns.copy(
                flag = base.dropdowns.flag + com.example.core.model.DropdownOptionItem("oc,ef", "Over Current,Earth Fault")
            )
        )
        val events = listOf(
            ev(1, "1", "0500", "oc", "0630", "TR", "D"),
            ev(2, "1", "0500", "ef", "0630", "BD", "D"),
            ev(3, "1", "0600", "", "0800", "RO", ""),
            ev(4, "1", "0900", "", "0930", "OP", ""),
            ev(5, "1", "1000", "", "1015", "FR", ""),
            ev(6, "1", "1400", "oc,ef", "1500", "TR", "T"),
            ev(7, "1", "1430", "", "1600", "SD", "D")
        )
        val ctx = buildContext("R", events, config.feeders, config)
        val cb1 = config.feeders.first { it.cbNo == "1" }
        val cb5 = config.feeders.first { it.cbNo == "5" }

        fun eval(spec: TokenSpec): String {
            val tok = CustomTokenConfig(id = "t", key = "t_val", spec = spec)
            val res = TokenEngine.evaluateToken(tok, ctx, listOf(tok))
            assertEquals("Expected OK for $spec but got ${res.status}: ${res.reason}", TokenStatus.OK, res.status)
            return res.resolvedValue
        }

        // CB 1 checks
        assertEquals("1815", eval(TokenSpec(source = TokenSources.REGISTER, rowIdentity = cb1.id, fallbackCb = "1", column = "usefulSupply")))
        assertEquals("18.15", eval(TokenSpec(source = TokenSources.REPORT33, rowIdentity = cb1.id, fallbackCb = "1", column = "actualSupply")))
        assertEquals("0545", eval(TokenSpec(source = TokenSources.REGISTER, rowIdentity = cb1.id, fallbackCb = "1", column = "totalWithRo")))
        assertEquals("0330", eval(TokenSpec(source = TokenSources.REGISTER, rowIdentity = cb1.id, fallbackCb = "1", column = "totalWithoutRo")))
        assertEquals("2", eval(TokenSpec(source = TokenSources.EVENTS, rowIdentity = cb1.id, fallbackCb = "1", column = "count", pick = TokenPick.COUNT, types = listOf("TR"))))
        assertEquals("0230", eval(TokenSpec(source = TokenSources.EVENTS, rowIdentity = cb1.id, fallbackCb = "1", column = "duration", pick = TokenPick.DURATION, format = TokenFormat.HHMM, types = listOf("TR"))))

        // CB 5 checks (no events)
        assertEquals("2400", eval(TokenSpec(source = TokenSources.REGISTER, rowIdentity = cb5.id, fallbackCb = "5", column = "usefulSupply")))
        assertEquals("24", eval(TokenSpec(source = TokenSources.REPORT33, rowIdentity = cb5.id, fallbackCb = "5", column = "actualSupply")))
    }

    @Test
    fun cycleModeERemoveLineRemarksBlockAndExcelSkip() {
        val config = DefaultConfig.create()
        val cb1 = config.feeders.first { it.cbNo == "1" }
        val events = listOf(ev(1, "1", "0915", "oc", "1045", "TR", "D"))

        // Circular reference detection
        val tokA = CustomTokenConfig(id = "a", key = "tok_a", value = "Hello {tok_b}")
        val tokB = CustomTokenConfig(id = "b", key = "tok_b", value = "World {tok_a}")
        assertNotNull(TokenEngine.detectCycle(tokB, listOf(tokA)))
        assertNull(TokenEngine.detectCycle(CustomTokenConfig(id = "c", key = "tok_c", value = "Safe"), listOf(tokA)))

        // Mode E returns MODE_E with "R mode on karein"
        val regTok = CustomTokenConfig(
            id = "r1",
            key = "cb1_upyogi",
            spec = TokenSpec(
                source = TokenSources.REGISTER,
                rowIdentity = cb1.id,
                fallbackCb = "1",
                column = "usefulSupply"
            )
        )
        val ctxE = buildContext("E", events, config.feeders, config)
        val modeERes = TokenEngine.evaluateToken(regTok, ctxE, listOf(regTok))
        assertEquals(TokenStatus.MODE_E, modeERes.status)
        assertEquals("R mode on karein", modeERes.displayValue)

        // REMOVE_LINE drops entire line when missing
        val missingSd = CustomTokenConfig(
            id = "sd1",
            key = "cb1_sd_reason",
            spec = TokenSpec(
                source = TokenSources.REGISTER,
                rowIdentity = cb1.id,
                fallbackCb = "1",
                column = "sdReason",
                fallback = TokenFallback.REMOVE_LINE
            )
        )
        val ctxR = buildContext("R", events, config.feeders, config)
        val txtTpl = TextTemplateConfig(
            id = "tpl-test",
            name = "Test",
            source = "33kv",
            headerTemplate = "Top\nSD: {cb1_sd_reason}\nEnd",
            itemTemplate = "",
            skipCondition = "none",
            itemSeparator = "\n",
            footerTemplate = ""
        )
        val generated = generateTextReport(
            template = txtTpl,
            date = "12/22/2026",
            report33Rows = ctxR.report33Rows,
            customTokens = listOf(missingSd),
            tokenContext = ctxR
        )
        assertFalse("Line with missing REMOVE_LINE token must be dropped", generated.contains("SD:"))
        assertTrue(generated.contains("Top") && generated.contains("End"))

        // Remarks template ignores Reason/Remarks custom tokens
        val reasonTok = CustomTokenConfig(
            id = "rs1",
            key = "bad_reason",
            spec = TokenSpec(
                source = TokenSources.REPORT33,
                rowIdentity = cb1.id,
                fallbackCb = "1",
                column = "reason"
            )
        )
        val safeStatic = CustomTokenConfig(id = "st1", key = "ss_tag", value = "MEERUT")
        val customConfig = config.copy(
            remarksTemplates = config.remarksTemplates.copy(
                tr = "{se} to {tak} trip {bad_reason} {ss_tag}"
            ),
            customTokens = listOf(reasonTok, safeStatic)
        )
        val evalOut = evaluateWorkbook("R", events, customConfig.feeders, customConfig)
        val r33Rows = build33KvReport(
            validEvents = toParsedValidEvents(evalOut.validatedEvents),
            feeders = customConfig.feeders,
            remarksTemplates = customConfig.remarksTemplates,
            dropdowns = customConfig.dropdowns,
            customTokens = customConfig.customTokens
        )
        val cb1Remark = r33Rows.first { it.cbNo == "1" }.remarks
        assertTrue(cb1Remark.contains("MEERUT"))
        assertFalse(cb1Remark.contains("distribution"))

        // resolveExcelTokenCells skips broken/mode-E/missing-cycle cells
        val brokenTok = CustomTokenConfig(
            id = "brk",
            key = "broken_tok",
            spec = TokenSpec(source = TokenSources.REGISTER, rowIdentity = "deleted-feeder", column = "usefulSupply")
        )
        val resolvedExcel = TokenEngine.resolveExcelTokenCells(
            cellTokenMappings = linkedMapOf(
                "D7" to "{cb1_upyogi}",
                "D8" to "{broken_tok}",
                "D9" to "{unknown_tok}"
            ),
            tokens = listOf(regTok, brokenTok),
            context = ctxR
        )
        assertEquals("2230", resolvedExcel["D7"])
        assertFalse(resolvedExcel.containsKey("D8"))
        assertFalse(resolvedExcel.containsKey("D9"))

        // Register heading extraction (regression for typo fix)
        val headingTok = CustomTokenConfig(
            id = "hd1",
            key = "cb1_heading",
            spec = TokenSpec(source = TokenSources.REGISTER, rowIdentity = cb1.id, fallbackCb = "1", column = "heading")
        )
        val headingRes = TokenEngine.evaluateToken(headingTok, ctxR, listOf(headingTok))
        assertEquals(TokenStatus.OK, headingRes.status)
        assertTrue(headingRes.resolvedValue.contains("Civil Line"))

        // Pre-export validation catches broken token + Check errors
        val badEvents = listOf(
            ev(1, "1", "1000", "oc", "0900", "TR", "D") // invalid: tak < se
        )
        val ctxBad = buildContext("R", badEvents, config.feeders, config)
        val issues = TokenEngine.validateBeforeExport(
            textsToScan = listOf("Val {broken_tok}"),
            tokens = listOf(brokenTok),
            context = ctxBad
        )
        assertTrue(issues.any { it.key == "Check errors" })
        assertTrue(issues.any { it.key == "broken_tok" })
    }

    @Test
    fun backupRoundTripPreservesCustomTokensAndSpec() {
        val base = DefaultConfig.create()
        val cb1 = base.feeders.first { it.cbNo == "1" }
        val customTok = CustomTokenConfig(
            id = "tok-1",
            key = "civil_tr_dur",
            value = "",
            description = "Civil Line TR duration",
            spec = TokenSpec(
                source = TokenSources.EVENTS,
                scope = TokenScope.SINGLE,
                rowIdentity = cb1.id,
                fallbackCb = "1",
                column = "duration",
                types = listOf("TR"),
                pick = TokenPick.DURATION,
                combine = TokenCombine.TOTAL,
                format = TokenFormat.HHMM,
                fallback = TokenFallback.CUSTOM,
                fallbackText = "N/A"
            )
        )
        val cfg = base.copy(customTokens = listOf(customTok))
        val payload = BackupPayload(
            exportedAt = "2026-12-22T10:00:00Z",
            date = "12/22/2026",
            mode = "R",
            isDarkTheme = true,
            events = emptyList(),
            feeders = cfg.feeders,
            config = cfg,
            history = emptyList(),
            askSaveHistory = true
        )
        val json = BackupCodec.exportBackup(payload, "2026-12-22T10:00:00Z")
        val preview = BackupCodec.importBackup(json).getOrThrow()
        assertEquals(1, preview.payload.config.customTokens.size)
        val restored = preview.payload.config.customTokens.first()
        assertEquals("civil_tr_dur", restored.key)
        assertEquals(cb1.id, restored.spec?.rowIdentity)
        assertEquals(listOf("TR"), restored.spec?.types)
        assertEquals(TokenPick.DURATION, restored.spec?.pick)
        assertEquals(TokenFormat.HHMM, restored.spec?.format)
        assertEquals(TokenFallback.CUSTOM, restored.spec?.fallback)
        assertEquals("N/A", restored.spec?.fallbackText)
    }
}
