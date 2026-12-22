package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.BackupCodec
import com.example.core.engine.ConditionalTokenEvaluator
import com.example.core.engine.HealthInspector
import com.example.core.engine.ManualTokenValidator
import com.example.core.engine.PdfLayoutModel
import com.example.core.engine.TokenEvalContext
import com.example.core.model.BackupPayload
import com.example.core.model.ConditionalTokenBranch
import com.example.core.model.ConditionalTokenSpec
import com.example.core.model.CustomTokenConfig
import com.example.core.model.HighlightJoin
import com.example.core.model.ManualInputType
import com.example.core.model.ManualTokenSpec
import com.example.core.model.TokenConditionClause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Turn2CustomizationTest {

    @Test
    fun healthInspector_doesNotFlagDateOrFeederDisplayInDefaultTextTemplate() {
        val config = DefaultConfig.create()
        val ctx = TokenEvalContext(
            date = "22/12/2026",
            mode = "R",
            feeders = DefaultConfig.defaultFeeders(),
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            customTabData = emptyMap()
        )
        val issues = HealthInspector.inspectAll(config, emptyList(), ctx)
        val textTplDateBugs = issues.filter {
            it.title.contains("date", ignoreCase = true) ||
                it.reason.contains("{date}", ignoreCase = true) ||
                it.reason.contains("{feederDisplay}", ignoreCase = true)
        }
        assertTrue(
            "Expected no false-positive {date}/{feederDisplay} Health issues, got: $textTplDateBugs",
            textTplDateBugs.isEmpty()
        )
    }

    @Test
    fun manualTokenValidator_validatesTypesAndProvidesCauseAndSolution() {
        val intSpec = ManualTokenSpec(
            inputType = ManualInputType.INTEGER,
            required = true,
            minNumber = "1",
            maxNumber = "100"
        )
        val badInt = ManualTokenValidator.validate("abc", intSpec)
        assertFalse(badInt.isValid)
        assertTrue(badInt.error.isNotBlank())
        assertTrue(badInt.cause.isNotBlank())
        assertTrue(badInt.solution.isNotBlank())

        val outOfRange = ManualTokenValidator.validate("150", intSpec)
        assertFalse(outOfRange.isValid)
        assertTrue(ManualTokenValidator.validate("42", intSpec).isValid)

        val pctSpec = ManualTokenSpec(inputType = ManualInputType.PERCENTAGE, required = true)
        assertFalse(ManualTokenValidator.validate("120", pctSpec).isValid)
        assertTrue(ManualTokenValidator.validate("98.5", pctSpec).isValid)

        val regexSpec = ManualTokenSpec(inputType = ManualInputType.CUSTOM_REGEX, customRegex = "^[A-Z]{2}-\\d{2}$")
        assertFalse(ManualTokenValidator.validate("ab-12", regexSpec).isValid)
        assertTrue(ManualTokenValidator.validate("SS-01", regexSpec).isValid)
    }

    @Test
    fun conditionalTokenEvaluator_evaluatesExistsInANotB() {
        val manualA = CustomTokenConfig(
            id = "m1",
            key = "opNote",
            description = "Operator Note",
            value = "Feeder energized",
            manualSpec = ManualTokenSpec(inputType = ManualInputType.ANY_TEXT)
        )
        val manualB = CustomTokenConfig(
            id = "m2",
            key = "jeRemark",
            description = "JE Remark",
            value = "",
            manualSpec = ManualTokenSpec(inputType = ManualInputType.ANY_TEXT)
        )
        val spec = ConditionalTokenSpec(
            branches = listOf(
                ConditionalTokenBranch(
                    name = "Only A present",
                    join = HighlightJoin.AND,
                    clauses = listOf(
                        TokenConditionClause(
                            source = "TOKEN",
                            column = "opNote",
                            op = "exists_in_a_not_b",
                            compareSource = "TOKEN",
                            compareColumn = "jeRemark"
                        )
                    ),
                    resultValue = "Pending JE review"
                )
            ),
            elseValue = "OK"
        )
        val condTok = CustomTokenConfig(
            id = "c1",
            key = "reviewStatus",
            description = "Review Status",
            conditionalSpec = spec
        )
        val ctx = TokenEvalContext(
            date = "22/12/2026",
            mode = "R",
            feeders = DefaultConfig.defaultFeeders(),
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            customTabData = emptyMap()
        )
        val byKey = listOf(manualA, manualB, condTok).associateBy { it.key.lowercase() }
        val res = ConditionalTokenEvaluator.evaluate(
            token = condTok,
            spec = spec,
            context = ctx,
            allTokensByKey = byKey,
            rowFeederId = null,
            rowCbNo = null,
            visiting = mutableSetOf("reviewstatus"),
            resolveNested = { it }
        )
        assertEquals("Pending JE review", res.resolvedValue)

        // When B also has data, rule should fall through to elseValue
        val manualBFilled = manualB.copy(value = "Checked")
        val byKey2 = listOf(manualA, manualBFilled, condTok).associateBy { it.key.lowercase() }
        val res2 = ConditionalTokenEvaluator.evaluate(
            token = condTok,
            spec = spec,
            context = ctx,
            allTokensByKey = byKey2,
            rowFeederId = null,
            rowCbNo = null,
            visiting = mutableSetOf("reviewstatus"),
            resolveNested = { it }
        )
        assertEquals("OK", res2.resolvedValue)
    }

    @Test
    fun pdfLayoutModel_respectsDeletedHeadersWidthOverridesAndSubLabels() {
        val headers33 = DefaultConfig.defaultReport33Headers().map {
            when (it.id) {
                "compensated" -> it.copy(deleted = true)
                "reason" -> it.copy(label = "Wajah")
                else -> it
            }
        }
        val layout33 = DefaultConfig.defaultReport33Layout().copy(
            columnWidths = mapOf("reason" to 220)
        )
        val cols33 = PdfLayoutModel.computeReport33PdfColumns(
            headers = headers33,
            layout = layout33
        )
        assertFalse(cols33.any { it.id == "compensated" })
        val reasonCol = cols33.firstOrNull { it.id == "reason" }
        assertNotNull(reasonCol)
        assertEquals("Wajah", reasonCol!!.label)

        val regHeaders = DefaultConfig.defaultRegisterHeaders().map {
            when (it.id) {
                "ro" -> it.copy(deleted = true)
                "trip" -> it.copy(groupLabel = "ट्रिप", subLabels = mapOf("se" to "From", "tak" to "To", "dur" to "Min"))
                else -> it
            }
        }
        val colsReg = PdfLayoutModel.computeRegisterPdfColumns(
            registerHeaders = regHeaders,
            layout = DefaultConfig.defaultRegisterLayout()
        )
        assertFalse(colsReg.any { it.groupKey == "ro" })
        val tripSe = colsReg.firstOrNull { it.key == "tripSe" }
        assertNotNull(tripSe)
        assertEquals("ट्रिप", tripSe!!.groupLabel)
        assertEquals("From", tripSe.label)
    }

    @Test
    fun backupCodec_roundTripsManualAndConditionalTokensAndLayouts() {
        val manualTok = CustomTokenConfig(
            id = "m1",
            key = "shiftLead",
            description = "Shift Lead",
            value = "Ramesh",
            manualSpec = ManualTokenSpec(
                inputType = ManualInputType.LETTERS_ONLY,
                required = true,
                unit = ""
            )
        )
        val config = DefaultConfig.create().copy(
            customTokens = listOf(manualTok),
            registerLayout = DefaultConfig.defaultRegisterLayout().copy(showBlockHeading = false, fontSizeSp = 11f),
            report33Layout = DefaultConfig.defaultReport33Layout().copy(headerHeightDp = 42)
        )
        val payload = BackupPayload(
            exportedAt = "2026-12-22T00:00:00Z",
            date = "22/12/2026",
            mode = "R",
            isDarkTheme = false,
            events = emptyList(),
            feeders = DefaultConfig.defaultFeeders(),
            config = config,
            history = emptyList(),
            askSaveHistory = false
        )
        val json = BackupCodec.exportBackup(payload, "2026-12-22T00:00:00Z")
        val parsed = BackupCodec.importBackup(json).getOrThrow()
        assertEquals(false, parsed.payload.config.registerLayout.showBlockHeading)
        assertEquals(11f, parsed.payload.config.registerLayout.fontSizeSp, 0.01f)
        assertEquals(42, parsed.payload.config.report33Layout.headerHeightDp)
        val rtTok = parsed.payload.config.customTokens.firstOrNull { it.key == "shiftLead" }
        assertNotNull(rtTok)
        assertEquals("Ramesh", rtTok!!.value)
        assertEquals(ManualInputType.LETTERS_ONLY, rtTok.manualSpec?.inputType)
    }

    @Test
    fun expandedConditionalOps_workAccurately() {
        val tokA = CustomTokenConfig(id = "a", key = "valA", value = "45", manualSpec = ManualTokenSpec(ManualInputType.INTEGER))
        val tokB = CustomTokenConfig(id = "b", key = "valB", value = "20", manualSpec = ManualTokenSpec(ManualInputType.INTEGER))
        val tokEmpty = CustomTokenConfig(id = "e", key = "emptyTok", value = "", manualSpec = ManualTokenSpec(ManualInputType.ANY_TEXT))
        val tokMode = CustomTokenConfig(id = "m", key = "modeTok", value = "BD", manualSpec = ManualTokenSpec(ManualInputType.ANY_TEXT))
        val ctx = TokenEvalContext("22/12/2026", "R", DefaultConfig.defaultFeeders(), emptyList(), emptyList(), emptyList(), customTabData = emptyMap())
        val byKey = listOf(tokA, tokB, tokEmpty, tokMode).associateBy { it.key.lowercase() }

        fun eval(clauses: List<TokenConditionClause>, resultSource: String = "", resultColumn: String = ""): String {
            val spec = ConditionalTokenSpec(
                branches = listOf(
                    ConditionalTokenBranch(
                        name = "Match",
                        join = HighlightJoin.AND,
                        clauses = clauses,
                        resultValue = "YES",
                        resultSource = resultSource,
                        resultColumn = resultColumn
                    )
                ),
                elseValue = "NO"
            )
            val ct = CustomTokenConfig(id = "c", key = "check", conditionalSpec = spec)
            return ConditionalTokenEvaluator.evaluate(ct, spec, ctx, byKey + ("check" to ct), null, null, mutableSetOf("check")) { it }.resolvedValue
        }

        // B exists, A does not
        assertEquals("YES", eval(listOf(TokenConditionClause(source = "TOKEN", column = "emptyTok", op = "exists_in_b_not_a", compareSource = "TOKEN", compareColumn = "valA"))))
        // A > B numeric comparison + dynamic live output pulled from TOKEN valA
        assertEquals("45", eval(listOf(TokenConditionClause(source = "TOKEN", column = "valA", op = "a_gt_b", compareSource = "TOKEN", compareColumn = "valB")), resultSource = "TOKEN", resultColumn = "valA"))
        // Between range
        assertEquals("YES", eval(listOf(TokenConditionClause(source = "TOKEN", column = "valA", op = "between", compareValue = "40,50"))))
        assertEquals("NO", eval(listOf(TokenConditionClause(source = "TOKEN", column = "valA", op = "between", compareValue = "50,60"))))
        // In list
        assertEquals("YES", eval(listOf(TokenConditionClause(source = "TOKEN", column = "modeTok", op = "in_list", compareValue = "TR, BD, SD"))))
        // Regex match
        assertEquals("YES", eval(listOf(TokenConditionClause(source = "TOKEN", column = "modeTok", op = "regex_match", compareValue = "^B[A-Z]$"))))
    }

    @Test
    fun referenceSyncEngine_propagatesTokenAndCbRenames() {
        val base = DefaultConfig.create()
        val condTok = CustomTokenConfig(
            id = "c1",
            key = "condCheck",
            conditionalSpec = ConditionalTokenSpec(
                branches = listOf(
                    ConditionalTokenBranch(
                        name = "B1",
                        clauses = listOf(TokenConditionClause(source = "TOKEN", column = "oldPeak", op = "not_empty")),
                        resultValue = "Peak={oldPeak}"
                    )
                ),
                elseValue = "None"
            )
        )
        val cfg = base.copy(
            textTemplate = base.textTemplate.copy(headerTemplate = "Load: {oldPeak}"),
            remarksTemplates = base.remarksTemplates.copy(tr = "Note {oldPeak}"),
            registerHeaders = base.registerHeaders.map { if (it.id == "cb") it.copy(staticOverride = "{oldPeak}") else it },
            report33Headers = base.report33Headers.map { if (it.id == "reason") it.copy(overrideExpr = "{oldPeak}") else it },
            customTokens = listOf(condTok)
        )
        val (syncedCfg, _) = com.example.core.engine.ReferenceSyncEngine.propagateTokenRename(cfg, emptyMap(), "oldPeak", "newPeak")
        assertEquals("Load: {newPeak}", syncedCfg.textTemplate.headerTemplate)
        assertEquals("Note {newPeak}", syncedCfg.remarksTemplates.tr)
        assertEquals("{newPeak}", syncedCfg.registerHeaders.first { it.id == "cb" }.staticOverride)
        assertEquals("{newPeak}", syncedCfg.report33Headers.first { it.id == "reason" }.overrideExpr)
        val syncedCond = syncedCfg.customTokens.first().conditionalSpec!!.branches.first()
        assertEquals("newPeak", syncedCond.clauses.first().column)
        assertEquals("Peak={newPeak}", syncedCond.resultValue)

        val ev = com.example.core.model.EventRow(id = "e1", cbNo = "3301", jackBusCb = "3301")
        val r33Cells = mapOf("3301" to mapOf("extra1" to "abc"))
        val tokWithCb = CustomTokenConfig(
            id = "t1",
            key = "cbTok",
            spec = com.example.core.model.TokenSpec(source = "FEEDERS", column = "name", fallbackCb = "3301")
        )
        val (newEvs, newCells, newToks) = com.example.core.engine.ReferenceSyncEngine.propagateFeederCbRename(
            events = listOf(ev),
            report33CustomCells = r33Cells,
            customTokens = listOf(tokWithCb),
            oldCb = "3301",
            newCb = "3399"
        )
        assertEquals("3399", newEvs.first().cbNo)
        assertEquals("3399", newEvs.first().jackBusCb)
        assertFalse(newCells.containsKey("3301"))
        assertEquals("abc", newCells["3399"]?.get("extra1"))
        assertEquals("3399", newToks.first().spec?.fallbackCb)
    }

    @Test
    fun report33ColumnRules_applyLiveAndRoundTripInBackup() {
        val headers = DefaultConfig.defaultReport33Headers().map { h ->
            when (h.id) {
                "compensated" -> h.copy(defaultValue = "0.00")
                "actualSupply" -> h.copy(format = com.example.core.model.TokenFormat.MINUTES)
                "reason" -> h.copy(
                    inputType = ManualInputType.DROPDOWN,
                    options = listOf("Distribution", "Transmission", "Low Supply Alert"),
                    conditionalRules = listOf(
                        ConditionalTokenBranch(
                            name = "Low supply alert",
                            join = HighlightJoin.AND,
                            clauses = listOf(TokenConditionClause(source = "REPORT33", column = "actualSupply", op = "lt", compareValue = "20")),
                            resultValue = "Low Supply Alert"
                        )
                    )
                )
                "substation" -> h.copy(
                    overrideExpr = "SS-{cb}",
                    minNumber = "10",
                    maxNumber = "5" // intentional invalid bound for Health test
                )
                else -> h
            }
        }
        val rowLow = com.example.core.model.Report33Row(
            cbNo = "3301",
            substation = "Main",
            feederDisplay = "Town Feeder",
            scheduledSupply = "24",
            actualSupply = "18.00",
            compensated = "",
            reason = "distribution",
            remarks = ""
        )
        val ctx = TokenEvalContext("22/12/2026", "R", DefaultConfig.defaultFeeders(), emptyList(), emptyList(), listOf(rowLow), customTabData = emptyMap())
        val applied = com.example.core.engine.applyReport33ColumnRules(
            rows = listOf(rowLow),
            headers = headers,
            feeders = DefaultConfig.defaultFeeders(),
            customTokens = emptyList(),
            tokenContext = ctx
        ).first()
        assertEquals("SS-3301", applied.substation)
        assertEquals("0.00", applied.compensated)
        assertEquals("1080", applied.actualSupply) // 18h in minutes
        assertEquals("Low Supply Alert", applied.reason)

        // Backup round-trip check
        val cfg = DefaultConfig.create().copy(report33Headers = headers)
        val json = BackupCodec.exportBackup(
            BackupPayload("2026-12-22T00:00:00Z", "22/12/2026", "R", false, emptyList(), DefaultConfig.defaultFeeders(), cfg, emptyList(), false),
            "2026-12-22T00:00:00Z"
        )
        val parsed = BackupCodec.importBackup(json).getOrThrow()
        val rtReason = parsed.payload.config.report33Headers.first { it.id == "reason" }
        assertEquals(ManualInputType.DROPDOWN, rtReason.inputType)
        assertEquals(3, rtReason.options.size)
        assertEquals(1, rtReason.conditionalRules.size)
        assertEquals("Low Supply Alert", rtReason.conditionalRules.first().resultValue)

        // Health Inspector flags minNumber > maxNumber
        val issues = HealthInspector.inspectAll(cfg, emptyList(), ctx)
        assertTrue(issues.any { it.id == "r33_num_range_substation" && it.solution.isNotBlank() })
    }

    @Test
    fun expandedRulesAndValidation_allEnginesAndBackupRoundTrip() {
        // 1. All new HighlightOp operators
        val fields = mapOf("cbNo" to "CB-3301", "load" to "45", "mode" to "TR", "time" to "1030")
        fun eval(f: String, op: com.example.core.model.HighlightOp, v: String): Boolean =
            com.example.core.engine.ExtraAndHighlightEngine.evaluateCondition(
                com.example.core.model.HighlightCondition(f, op, v),
                fields
            )
        assertTrue(eval("load", com.example.core.model.HighlightOp.GTE, "45"))
        assertFalse(eval("load", com.example.core.model.HighlightOp.GTE, "46"))
        assertTrue(eval("load", com.example.core.model.HighlightOp.LTE, "45"))
        assertTrue(eval("load", com.example.core.model.HighlightOp.BETWEEN, "40,50"))
        assertFalse(eval("load", com.example.core.model.HighlightOp.BETWEEN, "46,60"))
        assertTrue(eval("time", com.example.core.model.HighlightOp.BETWEEN, "0800,1200"))
        assertTrue(eval("cbNo", com.example.core.model.HighlightOp.STARTS_WITH, "CB-"))
        assertTrue(eval("cbNo", com.example.core.model.HighlightOp.ENDS_WITH, "01"))
        assertTrue(eval("cbNo", com.example.core.model.HighlightOp.NOT_CONTAINS, "999"))
        assertTrue(eval("cbNo", com.example.core.model.HighlightOp.REGEX_MATCH, "^CB-\\d{4}$"))
        assertTrue(eval("mode", com.example.core.model.HighlightOp.IN_LIST, "TR, BD, SD"))
        assertTrue(eval("mode", com.example.core.model.HighlightOp.NOT_IN_LIST, "OP, FR"))

        // 2. ColumnRuleConfig enforcing ManualInputType bounds & email
        val intRule = com.example.core.model.ColumnRuleConfig(
            key = com.example.core.model.EventColumnKey.CB_NO,
            label = "CB no.",
            required = true,
            allowedMode = com.example.core.model.ColumnAllowedMode.ANY,
            inputType = ManualInputType.INTEGER,
            minNumber = "100",
            maxNumber = "500"
        )
        assertEquals(null, com.example.core.engine.checkColumnRule("250", intRule, emptyList()))
        assertTrue(com.example.core.engine.checkColumnRule("99", intRule, emptyList()) != null)
        assertTrue(com.example.core.engine.checkColumnRule("abc", intRule, emptyList()) != null)

        val emailRule = intRule.copy(inputType = ManualInputType.EMAIL, minNumber = "", maxNumber = "")
        assertEquals(null, com.example.core.engine.checkColumnRule("ops@grid.in", emailRule, emptyList()))
        assertTrue(com.example.core.engine.checkColumnRule("not-email", emailRule, emptyList()) != null)

        // 3. ExtraColumnConfig defaultValue & conditionalRules live evaluation
        val extraCol = com.example.core.model.ExtraColumnConfig(
            id = "statusNote",
            label = "Status Note",
            kind = com.example.core.model.ExtraColKind.TEXT,
            inputType = ManualInputType.ALPHANUMERIC,
            required = true,
            minLength = 2,
            maxLength = 30,
            defaultValue = "OK",
            conditionalRules = listOf(
                ConditionalTokenBranch(
                    name = "Alert rule",
                    join = HighlightJoin.AND,
                    clauses = listOf(TokenConditionClause(source = "TOKEN", column = "alertTok", op = "eq", compareValue = "HIGH")),
                    resultValue = "CHECK NOW"
                )
            )
        )
        val tok = CustomTokenConfig(id = "tAlert", key = "alertTok", value = "HIGH", manualSpec = ManualTokenSpec())
        val ctx = TokenEvalContext("22/12/2026", "R", DefaultConfig.defaultFeeders(), emptyList(), emptyList(), emptyList(), customTabData = emptyMap())
        val (_, extraOut) = com.example.core.engine.ExtraAndHighlightEngine.evaluateExtraColumns(
            baseFields = emptyMap(),
            extraCols = listOf(extraCol),
            rawCustomValues = emptyMap(),
            customTokens = listOf(tok),
            tokenContext = ctx
        )
        assertEquals("CHECK NOW", extraOut["statusNote"])

        // 4. BackupCodec round-trip for ColumnRuleConfig, RegisterHeaderConfig, and ExtraColumnConfig
        val baseCfg = DefaultConfig.create()
        val cfg = baseCfg.copy(
            columnRules = baseCfg.columnRules.copy(cbNo = intRule),
            registerHeaders = baseCfg.registerHeaders.map { h ->
                if (h.id == "cb") h.copy(
                    inputType = ManualInputType.ALPHANUMERIC,
                    minLength = 2,
                    maxLength = 12,
                    conditionalRules = extraCol.conditionalRules
                ) else h
            },
            eventsExtraColumns = listOf(extraCol),
            customTokens = listOf(tok)
        )
        val json = BackupCodec.exportBackup(
            BackupPayload("2026-12-22T00:00:00Z", "22/12/2026", "R", false, emptyList(), DefaultConfig.defaultFeeders(), cfg, emptyList(), false),
            "2026-12-22T00:00:00Z"
        )
        val rt = BackupCodec.importBackup(json).getOrThrow().payload.config
        assertEquals(ManualInputType.INTEGER, rt.columnRules.cbNo.inputType)
        assertEquals("100", rt.columnRules.cbNo.minNumber)
        assertEquals("500", rt.columnRules.cbNo.maxNumber)
        val rtRegCb = rt.registerHeaders.first { it.id == "cb" }
        assertEquals(ManualInputType.ALPHANUMERIC, rtRegCb.inputType)
        assertEquals(1, rtRegCb.conditionalRules.size)
        val rtXCol = rt.eventsExtraColumns.first()
        assertEquals(ManualInputType.ALPHANUMERIC, rtXCol.inputType)
        assertEquals("OK", rtXCol.defaultValue)
        assertTrue(rtXCol.required)
        assertEquals(1, rtXCol.conditionalRules.size)
    }
}
