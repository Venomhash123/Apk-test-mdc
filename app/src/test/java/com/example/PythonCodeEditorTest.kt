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
}
