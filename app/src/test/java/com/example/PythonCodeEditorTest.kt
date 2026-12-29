package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.core.engine.PythonMiniScriptEngine
import com.example.ui.components.PythonEditorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PythonCodeEditorTest {

    @Test
    fun autoIndentAddsFourSpacesAfterColonAndPreservesNestedIndent() {
        val old1 = TextFieldValue("if x == 1:", TextRange(10))
        val new1 = TextFieldValue("if x == 1:\n", TextRange(11))
        val res1 = PythonEditorUtils.applyAutoIndentOnEdit(old1, new1)
        assertEquals("if x == 1:\n    ", res1.text)
        assertEquals(TextRange(15), res1.selection)

        val old2 = TextFieldValue("if a:\n    for r in register:", TextRange(28))
        val new2 = TextFieldValue("if a:\n    for r in register:\n", TextRange(29))
        val res2 = PythonEditorUtils.applyAutoIndentOnEdit(old2, new2)
        assertEquals("if a:\n    for r in register:\n        ", res2.text)
        assertEquals(TextRange(37), res2.selection)

        // Pressing Enter after `return` dedents one 4-space level
        val old3 = TextFieldValue("if a:\n    return 1", TextRange(18))
        val new3 = TextFieldValue("if a:\n    return 1\n", TextRange(19))
        val res3 = PythonEditorUtils.applyAutoIndentOnEdit(old3, new3)
        assertEquals("if a:\n    return 1\n", res3.text)
        assertEquals(TextRange(19), res3.selection)
    }

    @Test
    fun smartBackspaceAndIndentSelectionWorkCleanly() {
        // Backspace at column 5 (after 4 spaces) snaps to column 1
        val old = TextFieldValue("if a:\n    ", TextRange(10))
        val afterOneSpaceDel = TextFieldValue("if a:\n   ", TextRange(9))
        val snapped = PythonEditorUtils.applyAutoIndentOnEdit(old, afterOneSpaceDel)
        assertEquals("if a:\n", snapped.text)
        assertEquals(TextRange(6), snapped.selection)

        // Multi-line indent & dedent
        val multi = TextFieldValue("a = 1\nb = 2", TextRange(0, 11))
        val indented = PythonEditorUtils.indentSelection(multi, +4)
        assertEquals("    a = 1\n    b = 2", indented.text)
        val dedented = PythonEditorUtils.indentSelection(indented, -4)
        assertEquals("a = 1\nb = 2", dedented.text)
    }

    @Test
    fun smartKeywordAndAutoFormatProduceValidPython() {
        val insideIf = TextFieldValue("if x == 1:\n    a = 1\n    ", TextRange(25))
        val withElse = PythonEditorUtils.insertSmartKeyword(insideIf, "else:\n    ")
        assertEquals("if x == 1:\n    a = 1\nelse:\n    ", withElse.text)

        val messy = "x = 1\nif x == 1:\n\u00A0\u00A0a = 2\n  elif x == 2:\n\ta = 3\nelse:\n a = 4"
        val fixed = PythonEditorUtils.autoFormatCode(messy)
        assertNull("Expected valid Python after autoFormatCode, got error for:\n$fixed", PythonMiniScriptEngine.validateSyntax(fixed))

        // Non-breaking space inside lexer is accepted cleanly
        val nbspCode = "if 1 == 1:\n\u00A0\u00A0\u00A0\u00A0return 'ok'"
        assertNull(PythonMiniScriptEngine.validateSyntax(nbspCode))

        // Leading space on line 1 gives clear error
        val badFirstLine = "    x = 1"
        val err = PythonMiniScriptEngine.validateSyntax(badFirstLine)
        assertNotNull(err)
        assertTrue("Unexpected msg: $err", err!!.contains("Shuru ki line"))
        assertEquals(1, PythonEditorUtils.parseErrorLine("Syntax error: $err"))
    }

    @Test
    fun autocompleteSuggestsSourcesKeywordsBuiltinsAndAppliesCleanly() {
        val code = "re"
        val items = PythonEditorUtils.getAutocompleteSuggestions(code, code.length)
        val labels = items.map { it.label }
        assertTrue("Expected register in $labels", "register" in labels)
        assertTrue("Expected report33 in $labels", "report33" in labels)
        assertTrue("Expected remarks in $labels", "remarks" in labels)
        assertTrue("Expected return in $labels", "return" in labels)
        assertTrue("Expected re_find in $labels", "re_find" in labels)

        val reFind = items.first { it.label == "re_find" }
        val applied = PythonEditorUtils.applySuggestion(TextFieldValue(code, TextRange(2)), reFind)
        assertEquals("re_find()", applied.text)
        assertEquals(TextRange(8), applied.selection)

        // No suggestions inside comments
        val commented = "# re"
        assertTrue(PythonEditorUtils.getAutocompleteSuggestions(commented, commented.length).isEmpty())
    }

    @Test
    fun autocompleteSuggestsExactDictKeysAndReplacesAutoPairedQuotes() {
        val keys = listOf("cbNo", "tripSe", "tripTak", "tripDur", "usefulSupply")
        val code = "r[\"tr\"]"
        val cursor = 5 // right after `tr`, before auto-paired `"]`
        val items = PythonEditorUtils.getAutocompleteSuggestions(code, cursor, dictKeys = keys)
        assertEquals(listOf("tripSe", "tripTak", "tripDur"), items.map { it.label })

        val applied = PythonEditorUtils.applySuggestion(TextFieldValue(code, TextRange(cursor)), items.first())
        assertEquals("r[\"tripSe\"]", applied.text)
        assertEquals(TextRange(applied.text.length), applied.selection)
    }

    @Test
    fun autocompleteIncludesUserFunctionsAndVariablesAndBracketHintsWorkAfterComments() {
        val script = "def calc_loss(a):\n    total_val = a + 1\n    return tot"
        val varHits = PythonEditorUtils.getAutocompleteSuggestions(script, script.length)
        assertTrue("Expected total_val in ${varHits.map { it.label }}", varHits.any { it.label == "total_val" && it.kind == "VAR" })

        val fnCall = script + "\ncal"
        val fnHits = PythonEditorUtils.getAutocompleteSuggestions(fnCall, fnCall.length)
        val calcItem = fnHits.firstOrNull { it.label == "calc_loss" }
        assertNotNull(calcItem)
        assertEquals("FN", calcItem!!.kind)

        val withCommentAndUnclosed = "# header comment (ignored)\nx = len(register\n"
        val hint = PythonEditorUtils.findBracketOrQuoteHint(withCommentAndUnclosed)
        assertNotNull(hint)
        assertTrue("Expected Line 2 unclosed '(', got: $hint", hint!!.contains("Line 2") && hint.contains("("))

        assertNull(PythonEditorUtils.findBracketOrQuoteHint("# only comment (\nreturn \"ok\""))
    }

    @Test
    fun toggleLineCommentsWorksForSingleAndMultiLineSelections() {
        // Single collapsed line comment -> uncomment
        val single = TextFieldValue("    x = 1\n    y = 2", TextRange(6))
        val commentedSingle = PythonEditorUtils.toggleLineComments(single)
        assertEquals("    # x = 1\n    y = 2", commentedSingle.text)
        val uncommentedSingle = PythonEditorUtils.toggleLineComments(commentedSingle)
        assertEquals("    x = 1\n    y = 2", uncommentedSingle.text)

        // Multi-line selection with uneven indents & blank line uses common min indent
        val multi = TextFieldValue("if a:\n    x = 1\n\n    y = 2\nz = 3", TextRange(0, 26))
        val commentedMulti = PythonEditorUtils.toggleLineComments(multi)
        assertEquals("# if a:\n#     x = 1\n\n#     y = 2\nz = 3", commentedMulti.text)
        val uncommentedMulti = PythonEditorUtils.toggleLineComments(commentedMulti)
        assertEquals("if a:\n    x = 1\n\n    y = 2\nz = 3", uncommentedMulti.text)
    }

    @Test
    fun selectionReplacingEnterAndTrailingNewlineIndentWorkProperly() {
        // Replacing selected text with Enter after colon still auto-indents +4
        val oldSel = TextFieldValue("if x > 0: # note\n    abc", TextRange(16, 24))
        val afterEnter = TextFieldValue("if x > 0: # note\n", TextRange(17))
        // Here '\n' was at index 16 (replacing "\n    abc"), previous line ends with ":" (ignoring "# note")
        val res = PythonEditorUtils.applyAutoIndentOnEdit(oldSel, afterEnter)
        assertEquals("if x > 0: # note\n    ", res.text)
        assertEquals(TextRange(21), res.selection)

        // Multi-line selection ending right at '\n' must NOT indent the next untouched line
        val doc = TextFieldValue("a = 1\nb = 2\nc = 3", TextRange(0, 12))
        val indented = PythonEditorUtils.indentSelection(doc, +4)
        assertEquals("    a = 1\n    b = 2\nc = 3", indented.text)
        val dedented = PythonEditorUtils.indentSelection(indented, -4)
        assertEquals("a = 1\nb = 2\nc = 3", dedented.text)

        // Single-line Shift+Tab with cursor inside leading spaces clamps cleanly
        val singleCursor = TextFieldValue("    val = 1", TextRange(2))
        val singleDedent = PythonEditorUtils.indentSelection(singleCursor, -4)
        assertEquals("val = 1", singleDedent.text)
        assertEquals(TextRange(0), singleDedent.selection)
    }

    @Test
    fun manualTokenDefaultValueResolvesWithoutManualTabClick() {
        val tok = com.example.core.model.CustomTokenConfig(
            id = "m_op",
            key = "load_mw",
            value = "",
            manualSpec = com.example.core.model.ManualTokenSpec(defaultValue = "25")
        )
        val evaluated = com.example.core.engine.TokenEngine.evaluateToken(
            token = tok,
            context = com.example.core.engine.TokenEvalContext(
                date = "28/12/2026",
                mode = "R",
                feeders = emptyList(),
                validatedEvents = emptyList(),
                registerBlocks = emptyList(),
                report33Rows = emptyList()
            ),
            allTokens = listOf(tok)
        )
        assertEquals("25", evaluated.resolvedValue)
        assertEquals("25", evaluated.displayValue)

        // Also verify ExtraAndHighlightEngine.evaluateCalculatedColumn with null tokenContext resolves manualSpec.defaultValue
        val calcCol = com.example.core.model.ExtraColumnConfig(
            id = "total_mw",
            label = "Total MW",
            kind = com.example.core.model.ExtraColKind.CALCULATED,
            calc = com.example.core.model.ExtraColCalcSpec(
                op = com.example.core.model.CalcOp.ADD,
                colA = "base",
                operandBMode = com.example.core.model.CalcOperandMode.TOKEN,
                tokenKeyB = "load_mw"
            )
        )
        val out = com.example.core.engine.ExtraAndHighlightEngine.evaluateCalculatedColumn(
            col = calcCol,
            fields = mapOf("base" to "10"),
            customTokens = listOf(tok),
            tokenContext = null
        )
        assertEquals("35", out)
    }

    @Test
    fun applyAutoIndentPreservesImeCompositionAndComputesAccurateTabShift() {
        // Active IME composing span on 'Amp' must NOT be cleared or rewritten
        val old = TextFieldValue(
            text = "x = 'Am')",
            selection = TextRange(7),
            composition = TextRange(5, 7)
        )
        val rawNew = TextFieldValue(
            text = "x = 'Amp')",
            selection = TextRange(8),
            composition = TextRange(5, 8)
        )
        val processed = PythonEditorUtils.applyAutoIndentOnEdit(old, rawNew)
        assertEquals("x = 'Amp')", processed.text)
        assertEquals(TextRange(8), processed.selection)
        assertEquals(TextRange(5, 8), processed.composition)

        // Backspace while composing must NOT trigger smart 4-space dedent
        val oldInd = TextFieldValue("    ", TextRange(4), composition = TextRange(0, 4))
        val newInd = TextFieldValue("   ", TextRange(3), composition = TextRange(0, 3))
        val keepComp = PythonEditorUtils.applyAutoIndentOnEdit(oldInd, newInd)
        assertEquals("   ", keepComp.text)
        assertEquals(TextRange(3), keepComp.selection)
        assertEquals(TextRange(0, 3), keepComp.composition)

        // Tab AFTER cursor must NOT shift cursor forward
        val beforeTab = TextFieldValue("a = 1", TextRange(2))
        val withTrailingTab = TextFieldValue("a = 1\t", TextRange(2))
        val normRes = PythonEditorUtils.applyAutoIndentOnEdit(beforeTab, withTrailingTab)
        assertEquals("a = 1    ", normRes.text)
        assertEquals(TextRange(2), normRes.selection)
    }

    @Test
    fun syntaxCheckerFlagsAccidentalBraceSetLiteralsInCode() {
        val code = """
            if isinstance({tokens['mLoad74']}, int):
                Mload74 = {tokens['mLoad74']}
            if isinstance({tokens['mLoad74']}, str):
                Mload74 = {tokens['mLoad74']}.replace('Amp', '')
        """.trimIndent()
        val diags = com.example.core.engine.PythonSyntaxChecker.check(
            code,
            selectedSources = listOf("tokens")
        )
        val warnings = diags.filter { it.severity == com.example.core.engine.PythonSyntaxChecker.Severity.WARNING }
        val errors = diags.filter { it.severity == com.example.core.engine.PythonSyntaxChecker.Severity.ERROR }
        assertTrue("Expected isinstance set-literal warning, got: $diags", warnings.any { it.line == 1 && it.message.contains("set") })
        assertTrue("Expected isinstance set-literal warning on line 3, got: $diags", warnings.any { it.line == 3 && it.message.contains("set") })
        assertTrue("Expected .replace on set error on line 4, got: $diags", errors.any { it.line == 4 && it.message.contains("replace") })

        // Valid set usage must NOT be flagged
        val valid = "s = {1, 2}\nif isinstance(s, set):\n    {1, 2}.add(3)"
        val validDiags = com.example.core.engine.PythonSyntaxChecker.check(valid)
        assertTrue("Expected no set-literal false positives, got: $validDiags", validDiags.isEmpty())
    }
}
