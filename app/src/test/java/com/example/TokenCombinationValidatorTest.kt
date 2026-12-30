package com.example

import com.example.core.config.DefaultConfig
import com.example.core.engine.ComboSeverity
import com.example.core.engine.TokenCombinationValidator
import com.example.core.engine.TokenEngine
import com.example.core.engine.TokenEvalContext
import com.example.core.engine.TokenSources
import com.example.core.engine.evaluateWorkbook
import com.example.core.model.ConditionalTokenBranch
import com.example.core.model.ConditionalTokenSpec
import com.example.core.model.CustomTokenConfig
import com.example.core.model.EventRow
import com.example.core.model.HighlightJoin
import com.example.core.model.ManualInputType
import com.example.core.model.ManualTokenSpec
import com.example.core.model.ScriptTokenSpec
import com.example.core.model.TokenCombine
import com.example.core.model.TokenConditionClause
import com.example.core.model.TokenFallback
import com.example.core.model.TokenFormat
import com.example.core.model.TokenPick
import com.example.core.model.TokenScope
import com.example.core.model.TokenSpec
import com.example.core.model.TokenStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenCombinationValidatorTest {

    private fun buildContext(
        mode: String = "R",
        events: List<EventRow> = emptyList()
    ): TokenEvalContext {
        val config = DefaultConfig.create()
        val out = evaluateWorkbook(mode, events, config.feeders, config)
        return TokenEvalContext(
            date = "12/29/2026",
            mode = mode,
            feeders = config.feeders,
            validatedEvents = out.validatedEvents,
            registerBlocks = out.registerBlocks,
            report33Rows = out.report33Rows,
            historyCount = 1,
            errorCount = out.errorCount,
            remarksTemplates = config.remarksTemplates,
            customTabs = config.customTabs
        )
    }

    private fun assertHasBlockingErrorWithFix(
        candidate: CustomTokenConfig,
        existing: List<CustomTokenConfig> = emptyList(),
        context: TokenEvalContext? = buildContext()
    ) {
        val issues = TokenCombinationValidator.validate(candidate, existing, context)
        val errors = issues.filter { it.severity == ComboSeverity.ERROR }
        assertTrue("Expected at least one blocking ERROR for ${candidate.key}, got $issues", errors.isNotEmpty())
        errors.forEach { err ->
            assertTrue("Reason should not be blank: $err", err.reason.isNotBlank())
            assertTrue("Solution should not be blank: $err", err.solution.isNotBlank())
        }
        assertNotNull(TokenCombinationValidator.firstBlockingErrorText(issues))
    }

    @Test
    fun validTokensAcrossAllTypesPassWithoutBlockingErrors() {
        val ctx = buildContext("R")
        val feeder = ctx.feeders.first { !it.hideIn33kV.equals("N", true) && !it.isJackBus.equals("Y", true) }

        val stdReg = CustomTokenConfig(
            id = "t1",
            key = "valid_reg",
            spec = TokenSpec(
                source = TokenSources.REGISTER,
                column = "usefulSupply",
                rowIdentity = feeder.id,
                fallbackCb = feeder.cbNo,
                scope = TokenScope.SINGLE
            )
        )
        val evDur = CustomTokenConfig(
            id = "t2",
            key = "valid_ev_dur",
            spec = TokenSpec(
                source = TokenSources.EVENTS,
                column = "duration",
                pick = TokenPick.DURATION,
                scope = TokenScope.ROW
            )
        )
        val rowCustom = CustomTokenConfig(
            id = "t3",
            key = "valid_custom_col",
            spec = TokenSpec(
                source = TokenSources.REGISTER,
                column = "custom:feeder_notes",
                scope = TokenScope.ROW
            )
        )
        val manual = CustomTokenConfig(
            id = "t4",
            key = "valid_manual",
            value = "24.5",
            manualSpec = ManualTokenSpec(
                inputType = ManualInputType.DECIMAL,
                minNumber = "0",
                maxNumber = "100",
                defaultValue = "24.5"
            )
        )
        val cond = CustomTokenConfig(
            id = "t5",
            key = "valid_cond",
            conditionalSpec = ConditionalTokenSpec(
                branches = listOf(
                    ConditionalTokenBranch(
                        name = "Has Upyogi",
                        join = HighlightJoin.AND,
                        clauses = listOf(
                            TokenConditionClause(
                                source = TokenSources.REGISTER,
                                column = "usefulSupply",
                                op = "not_empty"
                            )
                        ),
                        resultValue = "OK"
                    )
                ),
                elseValue = "NONE"
            )
        )
        val script = CustomTokenConfig(
            id = "t6",
            key = "valid_script",
            scriptSpec = ScriptTokenSpec(
                code = "return len(register)",
                selectedSources = listOf("register")
            )
        )

        listOf(stdReg, evDur, rowCustom, manual, cond, script).forEach { tok ->
            val issues = TokenCombinationValidator.validate(tok, emptyList(), ctx)
            assertNull("Unexpected error for ${tok.key}: $issues", TokenCombinationValidator.firstBlockingErrorText(issues))
        }

        // In Mode E, Register/Report33 shows non-blocking WARNING instead of ERROR
        val ctxE = buildContext("E")
        val issuesE = TokenCombinationValidator.validate(stdReg, emptyList(), ctxE)
        assertNull(TokenCombinationValidator.firstBlockingErrorText(issuesE))
        assertTrue(issuesE.any { it.severity == ComboSeverity.WARNING })
    }

    @Test
    fun standardTokenInvalidCombinationsProduceClearReasonAndSolution() {
        val ctx = buildContext("R")
        val feeder = ctx.feeders.first { !it.hideIn33kV.equals("N", true) && !it.isJackBus.equals("Y", true) }

        // 1. ALL + TOTAL on clock time column
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad1",
                key = "bad_total_time",
                spec = TokenSpec(
                    source = TokenSources.REGISTER,
                    column = "tripSe",
                    scope = TokenScope.ALL,
                    combine = TokenCombine.TOTAL
                )
            ),
            context = ctx
        )

        // 2. ALL + TOTAL on text column
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad2",
                key = "bad_total_text",
                spec = TokenSpec(
                    source = TokenSources.REGISTER,
                    column = "bdReason",
                    scope = TokenScope.ALL,
                    combine = TokenCombine.TOTAL
                )
            ),
            context = ctx
        )

        // 3. EVENTS column vs pick incompatibility (flag + DURATION, count + TIMINGS)
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad3",
                key = "bad_ev_flag_dur",
                spec = TokenSpec(
                    source = TokenSources.EVENTS,
                    column = "flag",
                    pick = TokenPick.DURATION,
                    scope = TokenScope.ROW
                )
            ),
            context = ctx
        )
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad4",
                key = "bad_ev_cnt_timings",
                spec = TokenSpec(
                    source = TokenSources.EVENTS,
                    column = "count",
                    pick = TokenPick.TIMINGS,
                    scope = TokenScope.SINGLE,
                    rowIdentity = feeder.id,
                    fallbackCb = feeder.cbNo
                )
            ),
            context = ctx
        )

        // 4. REPORT33 with Jack Bus / hideIn33kV='N' feeder
        val jbOrHidden = ctx.feeders.firstOrNull {
            it.isJackBus.equals("Y", true) || it.hideIn33kV.equals("N", true)
        }
        assertNotNull(jbOrHidden)
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad5",
                key = "bad_r33_jb",
                spec = TokenSpec(
                    source = TokenSources.REPORT33,
                    column = "actualSupply",
                    rowIdentity = jbOrHidden!!.id,
                    fallbackCb = jbOrHidden.cbNo,
                    scope = TokenScope.SINGLE
                )
            ),
            context = ctx
        )

        // 5. Invalid lineTemplate placeholder
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad6",
                key = "bad_line_tpl",
                spec = TokenSpec(
                    source = TokenSources.REGISTER,
                    column = "usefulSupply",
                    scope = TokenScope.ALL,
                    combine = TokenCombine.PER_LINE,
                    lineTemplate = "{name}: {unknown_col}"
                )
            ),
            context = ctx
        )

        // 6. Static wrong function arg count & row-only table token
        val fnTok = CustomTokenConfig(
            id = "fn1",
            key = "fmt_row",
            scriptSpec = ScriptTokenSpec(
                code = "return a + '-' + b",
                params = listOf("a", "b"),
                selectedSources = emptyList()
            )
        )
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad7",
                key = "bad_static_fn",
                value = "Val: {fmt_row(only_one)}"
            ),
            existing = listOf(fnTok),
            context = ctx
        )
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad8",
                key = "bad_static_row_col",
                value = "Upyogi={usefulSupply}"
            ),
            context = ctx
        )

        // 7. CTAB with ROW scope
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "bad9",
                key = "bad_ctab_row",
                spec = TokenSpec(
                    source = "CTAB:nonexistent",
                    column = "c1",
                    scope = TokenScope.ROW
                )
            ),
            context = ctx
        )
    }

    @Test
    fun manualTokenInvalidConfigurationsProduceErrors() {
        // 1. Empty dropdown options
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "m1",
                key = "man_empty_drop",
                manualSpec = ManualTokenSpec(inputType = ManualInputType.DROPDOWN, options = emptyList())
            ),
            context = null
        )

        // 2. Invalid regex
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "m2",
                key = "man_bad_regex",
                manualSpec = ManualTokenSpec(inputType = ManualInputType.CUSTOM_REGEX, customRegex = "[unclosed(")
            ),
            context = null
        )

        // 3. Min > Max number bounds
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "m3",
                key = "man_bad_bounds",
                manualSpec = ManualTokenSpec(
                    inputType = ManualInputType.INTEGER,
                    minNumber = "50",
                    maxNumber = "10"
                )
            ),
            context = null
        )

        // 4. Default value fails validation
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "m4",
                key = "man_bad_default",
                value = "abc",
                manualSpec = ManualTokenSpec(
                    inputType = ManualInputType.INTEGER,
                    defaultValue = "abc"
                )
            ),
            context = null
        )
    }

    @Test
    fun conditionalTokenInvalidCombinationsProduceErrors() {
        val ctx = buildContext("R")

        // 1. opNeedsSourceB without compareSource
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "c1",
                key = "cond_no_srcb",
                conditionalSpec = ConditionalTokenSpec(
                    branches = listOf(
                        ConditionalTokenBranch(
                            clauses = listOf(
                                TokenConditionClause(
                                    source = TokenSources.REPORT33,
                                    column = "actualSupply",
                                    op = "matches_other",
                                    compareSource = "",
                                    compareColumn = ""
                                )
                            ),
                            resultValue = "Match"
                        )
                    )
                )
            ),
            context = ctx
        )

        // 2. Invalid column name in Register source
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "c2",
                key = "cond_bad_col",
                conditionalSpec = ConditionalTokenSpec(
                    branches = listOf(
                        ConditionalTokenBranch(
                            clauses = listOf(
                                TokenConditionClause(
                                    source = TokenSources.REGISTER,
                                    column = "no_such_col",
                                    op = "not_empty"
                                )
                            ),
                            resultValue = "Yes"
                        )
                    )
                )
            ),
            context = ctx
        )

        // 3. Invalid 'between' compare value & missing target token
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "c3",
                key = "cond_bad_between",
                conditionalSpec = ConditionalTokenSpec(
                    branches = listOf(
                        ConditionalTokenBranch(
                            clauses = listOf(
                                TokenConditionClause(
                                    source = TokenSources.REGISTER,
                                    column = "usefulSupply",
                                    op = "between",
                                    compareValue = "100"
                                )
                            ),
                            resultValue = "{missing_tok}"
                        )
                    )
                )
            ),
            context = ctx
        )
    }

    @Test
    fun scriptTokenInvalidConfigurationsAndFixHintsWork() {
        val ctx = buildContext("R")

        // 1. Parameter matching Python keyword or reserved global
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "s1",
                key = "script_bad_param",
                scriptSpec = ScriptTokenSpec(
                    code = "return 1",
                    params = listOf("for", "register"),
                    selectedSources = emptyList()
                )
            ),
            context = ctx
        )

        // 2. Self-referencing tokens['script_self']
        assertHasBlockingErrorWithFix(
            CustomTokenConfig(
                id = "s2",
                key = "script_self",
                scriptSpec = ScriptTokenSpec(
                    code = "return tokens['script_self']",
                    selectedSources = listOf("tokens")
                )
            ),
            context = ctx
        )

        // 3. Script using register without selecting 'register' produces WARNING with fix
        val unpickedSrc = CustomTokenConfig(
            id = "s3",
            key = "script_unpicked_src",
            scriptSpec = ScriptTokenSpec(
                code = "return len(register)",
                selectedSources = listOf("feeders")
            )
        )
        val issues = TokenCombinationValidator.validate(unpickedSrc, emptyList(), ctx)
        assertTrue(issues.any { it.solution.contains("register", ignoreCase = true) })

        // 4. Runtime fix hints
        assertTrue(TokenCombinationValidator.scriptRuntimeFixHint("KeyError: 'foo'").contains("key", true))
        assertTrue(TokenCombinationValidator.scriptRuntimeFixHint("ZeroDivisionError: div by zero").contains("0"))
        assertTrue(TokenCombinationValidator.scriptRuntimeFixHint("NameError: register").contains("chip", true))
    }

    @Test
    fun evReasonAndConditionalRegisterColumnsEvaluateProperly() {
        val evRow = EventRow(
            id = "e1",
            cbNo = "1",
            se = "0900",
            flag = "oc",
            tak = "1000",
            type = "TR",
            side = "D",
            reason = "Line Fault"
        )
        val ctx = buildContext("R", events = listOf(evRow))
        val feeder1 = ctx.feeders.first { it.cbNo == "1" }

        // TokenEngine Events evReason should return "Line Fault", NOT "0900"
        val evReasonTok = CustomTokenConfig(
            id = "er1",
            key = "ev_reason_tok",
            spec = TokenSpec(
                source = TokenSources.EVENTS,
                column = "evReason",
                rowIdentity = feeder1.id,
                fallbackCb = "1",
                scope = TokenScope.SINGLE,
                pick = TokenPick.FIRST
            )
        )
        val evRes = TokenEngine.evaluateToken(evReasonTok, ctx, listOf(evReasonTok))
        assertEquals(TokenStatus.OK, evRes.status)
        assertEquals("Line Fault", evRes.resolvedValue)

        // Conditional reading Register tripSe should detect 0900 instead of returning empty
        val condRegTok = CustomTokenConfig(
            id = "cr1",
            key = "has_trip_se",
            conditionalSpec = ConditionalTokenSpec(
                branches = listOf(
                    ConditionalTokenBranch(
                        clauses = listOf(
                            TokenConditionClause(
                                source = TokenSources.REGISTER,
                                column = "tripSe",
                                fallbackCb = "1",
                                op = "not_empty"
                            )
                        ),
                        resultValue = "Tripped"
                    )
                ),
                elseValue = "Clear"
            )
        )
        val condRes = TokenEngine.evaluateToken(condRegTok, ctx, listOf(condRegTok))
        assertEquals("Tripped", condRes.resolvedValue)
    }
}
