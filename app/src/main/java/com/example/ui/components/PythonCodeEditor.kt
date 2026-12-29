package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.engine.PythonMiniScriptEngine
import com.example.ui.theme.JetBrainsMonoFont

object PythonEditorUtils {
    private const val TAB = "    "
    private val ERROR_LINE_RX = Regex("^Line\\s+(\\d+)\\s*:", RegexOption.IGNORE_CASE)
    private val DEDENT_AFTER_KW_RX = Regex("^(return|break|continue|pass|raise)(\\b|$)")
    private val UNICODE_SPACE_RX = Regex("[\u00A0\u2002\u2003\u2009\u3000]")
    private val DICT_KEY_RX = Regex("""\[\s*(['"])([^'"\n]*)$""")
    private val DOT_METHOD_RX = Regex("""(?:[A-Za-z0-9_)\]"'])\s*\.([A-Za-z_]*)$""")
    private val IDENT_TAIL_RX = Regex("""([A-Za-z_][A-Za-z0-9_]*)$""")
    private val USER_DEF_RX = Regex("""^\s*def\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val USER_VAR_RX = Regex("""^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(?!=)""")
    private val USER_FOR_RX = Regex("""^\s*for\s+([A-Za-z_][A-Za-z0-9_]*)\s+in\b""")

    data class AutoCompleteItem(
        val label: String,
        val insertText: String,
        val cursorOffset: Int = insertText.length,
        val kind: String,
        val replaceStart: Int = 0,
        val replaceEnd: Int = -1
    )

    fun normalizeSpaces(text: String): String =
        text.replace(UNICODE_SPACE_RX, " ").replace("\t", TAB)

    fun parseErrorLine(errorMsg: String?): Int? {
        if (errorMsg.isNullOrBlank()) return null
        val cleaned = errorMsg.removePrefix("Syntax error:").trim()
        return ERROR_LINE_RX.find(cleaned)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun cursorLineCol(text: String, cursor: Int): Pair<Int, Int> {
        val safe = cursor.coerceIn(0, text.length)
        val before = text.substring(0, safe)
        val line = before.count { it == '\n' } + 1
        val lastNl = before.lastIndexOf('\n')
        val col = if (lastNl < 0) safe + 1 else safe - lastNl
        return line to col
    }

    fun lineStartOffset(text: String, lineNumber1Based: Int): Int {
        if (lineNumber1Based <= 1) return 0
        var curLine = 1
        for (i in text.indices) {
            if (text[i] == '\n') {
                curLine++
                if (curLine == lineNumber1Based) return i + 1
            }
        }
        return text.length
    }

    internal fun computeEnterAutoIndent(textBeforeNewline: String): String {
        val lastNl = textBeforeNewline.lastIndexOf('\n')
        val prevLineBeforeCursor = if (lastNl < 0) textBeforeNewline else textBeforeNewline.substring(lastNl + 1)
        val baseIndent = prevLineBeforeCursor.takeWhile { it == ' ' }
        val codeOnly = stripTrailingComment(prevLineBeforeCursor).trim()
        return when {
            codeOnly.endsWith(":") -> baseIndent + TAB
            DEDENT_AFTER_KW_RX.containsMatchIn(codeOnly) && baseIndent.length >= 4 -> baseIndent.dropLast(4)
            else -> baseIndent
        }
    }

    internal fun computeSmartBackspaceExtraSpaces(origTextBeforeDeletedEnd: String): Int {
        if (origTextBeforeDeletedEnd.isEmpty() || origTextBeforeDeletedEnd.last() != ' ') return 0
        val delPos = origTextBeforeDeletedEnd.length - 1
        val lineStart = origTextBeforeDeletedEnd.lastIndexOf('\n', (delPos - 1).coerceAtLeast(0))
            .let { if (delPos == 0) 0 else if (it < 0) 0 else it + 1 }
        val beforeDel = origTextBeforeDeletedEnd.substring(lineStart, delPos + 1)
        if (!beforeDel.all { it == ' ' } || beforeDel.length <= 1) return 0
        val removeCount = ((beforeDel.length - 1) % 4) + 1
        return (removeCount - 1).coerceAtLeast(0)
    }

    /**
     * Handles smart Python auto-indent on Enter, smart 4-space Backspace dedent,
     * and unicode/tab normalization on typing or paste while preserving active IME composition.
     */
    fun applyAutoIndentOnEdit(old: TextFieldValue, rawNew: TextFieldValue): TextFieldValue {
        val needsNorm = rawNew.text.indexOf('\t') >= 0 || UNICODE_SPACE_RX.containsMatchIn(rawNew.text)
        val newVal = if (needsNorm) {
            val normalizedText = normalizeSpaces(rawNew.text)
            val addedByNorm = normalizedText.length - rawNew.text.length
            val nextComp = rawNew.composition?.let { c ->
                TextRange(c.start.coerceIn(0, normalizedText.length), c.end.coerceIn(0, normalizedText.length))
            }
            rawNew.copy(
                text = normalizedText,
                selection = TextRange(
                    (rawNew.selection.start + addedByNorm).coerceIn(0, normalizedText.length),
                    (rawNew.selection.end + addedByNorm).coerceIn(0, normalizedText.length)
                ),
                composition = nextComp
            )
        } else {
            rawNew
        }

        // Never rewrite text while Android IME holds an active composing span
        if (newVal.composition != null) return newVal

        val oldT = old.text
        val newT = newVal.text

        // Case 1: Single newline inserted (Enter pressed, including replacing active selection)
        if (newVal.selection.collapsed && newVal.selection.start > 0) {
            val insPos = newVal.selection.start - 1
            val oldSelMin = old.selection.min.coerceIn(0, oldT.length)
            val oldSelMax = old.selection.max.coerceIn(oldSelMin, oldT.length)
            val replacedSelectionWithNewline = insPos == oldSelMin &&
                newT.length - newVal.selection.start == oldT.length - oldSelMax &&
                newT[insPos] == '\n' &&
                oldT.regionMatches(0, newT, 0, oldSelMin) &&
                oldT.regionMatches(oldSelMax, newT, newVal.selection.start, oldT.length - oldSelMax)
            val simpleSingleInsert = old.selection.collapsed &&
                newT.length == oldT.length + 1 &&
                newT[insPos] == '\n'
            if (replacedSelectionWithNewline || simpleSingleInsert) {
                val nextIndent = computeEnterAutoIndent(newT.substring(0, insPos))
                if (nextIndent.isNotEmpty()) {
                    val inserted = newT.substring(0, insPos + 1) + nextIndent + newT.substring(insPos + 1)
                    val nextCursor = insPos + 1 + nextIndent.length
                    return TextFieldValue(inserted, TextRange(nextCursor))
                }
            }
        }

        // Case 2: Smart Backspace inside leading indentation (snaps to 4-space tab stop)
        if (newVal.selection.collapsed && old.selection.collapsed &&
            newT.length == oldT.length - 1
        ) {
            val delPos = newVal.selection.start
            if (delPos in oldT.indices && oldT[delPos] == ' ') {
                val extra = computeSmartBackspaceExtraSpaces(oldT.substring(0, delPos + 1))
                if (extra > 0 && delPos - extra >= 0) {
                    val targetStart = delPos - extra
                    val updated = oldT.substring(0, targetStart) + oldT.substring(delPos + 1)
                    return TextFieldValue(updated, TextRange(targetStart))
                }
            }
        }

        return newVal
    }

    fun insertAtCursor(
        value: TextFieldValue,
        snippet: String,
        cursorOffsetFromStart: Int = snippet.length
    ): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(0, text.length)
        val updated = text.substring(0, start) + snippet + text.substring(end)
        val nextCursor = (start + cursorOffsetFromStart).coerceIn(0, updated.length)
        return TextFieldValue(updated, TextRange(nextCursor))
    }

    fun insertSmartKeyword(value: TextFieldValue, snippet: String): TextFieldValue {
        val text = value.text
        val start = value.selection.min.coerceIn(0, text.length)
        val end = value.selection.max.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (start - 1).coerceAtLeast(0))
            .let { if (start == 0) 0 else if (it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', end).let { if (it < 0) text.length else it }
        val curBefore = text.substring(lineStart, start)
        val curIndent = text.substring(lineStart, lineEnd).takeWhile { it == ' ' }
        val isBlockHeader = snippet.trimStart().let {
            it.startsWith("elif") || it.startsWith("else") || it.startsWith("except") || it.startsWith("finally")
        }

        if (isBlockHeader && curBefore.all { it == ' ' }) {
            val targetIndent = if (curIndent.length >= 4) curIndent.dropLast(4) else ""
            val indentedSnippet = if (snippet.contains('\n')) {
                val parts = snippet.split('\n', limit = 2)
                "$targetIndent${parts[0]}\n$targetIndent$TAB${parts[1].trimStart()}"
            } else {
                "$targetIndent$snippet"
            }
            val updated = text.substring(0, lineStart) + indentedSnippet + text.substring(end)
            return TextFieldValue(updated, TextRange(lineStart + indentedSnippet.length))
        }

        val adjusted = if (snippet.contains('\n') && curBefore.all { it == ' ' }) {
            val parts = snippet.split('\n', limit = 2)
            "${parts[0]}\n$curIndent$TAB${parts[1].trimStart()}"
        } else snippet
        return insertAtCursor(value, adjusted)
    }

    fun indentSelection(value: TextFieldValue, deltaSpaces: Int): TextFieldValue {
        val text = value.text
        val selStart = value.selection.min.coerceIn(0, text.length)
        val selEnd = value.selection.max.coerceIn(0, text.length)

        // Single cursor + indent forward -> just insert 4 spaces at cursor
        if (selStart == selEnd && deltaSpaces > 0) {
            return insertAtCursor(value, " ".repeat(deltaSpaces))
        }

        val effectiveEnd = if (selEnd > selStart && text[selEnd - 1] == '\n') selEnd - 1 else selEnd
        val blockStart = text.lastIndexOf('\n', (selStart - 1).coerceAtLeast(0))
            .let { if (selStart == 0) 0 else if (it < 0) 0 else it + 1 }
        val blockEnd = text.indexOf('\n', effectiveEnd).let { if (it < 0) text.length else it }
        val segment = text.substring(blockStart, blockEnd)
        val lines = segment.split('\n')

        var deltaTotal = 0
        var firstDelta = 0
        val newLines = lines.mapIndexed { idx, line ->
            val updated = if (deltaSpaces > 0) {
                " ".repeat(deltaSpaces) + line
            } else {
                val remove = line.takeWhile { it == ' ' }.length.coerceAtMost(-deltaSpaces)
                line.substring(remove)
            }
            val d = updated.length - line.length
            if (idx == 0) firstDelta = d
            deltaTotal += d
            updated
        }
        val replaced = newLines.joinToString("\n")
        val updatedText = text.substring(0, blockStart) + replaced + text.substring(blockEnd)
        val newStart = (selStart + firstDelta).coerceIn(blockStart, updatedText.length)
        val newEnd = if (selStart == selEnd) {
            newStart
        } else {
            (selEnd + deltaTotal).coerceIn(newStart, updatedText.length)
        }
        return TextFieldValue(updatedText, TextRange(newStart, newEnd))
    }

    /**
     * Toggles `# ` line comments on the active line or all lines spanned by selection (Ctrl/Cmd + /).
     */
    fun toggleLineComments(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val selStart = value.selection.min.coerceIn(0, text.length)
        val selEnd = value.selection.max.coerceIn(0, text.length)
        val effectiveEnd = if (selEnd > selStart && text[selEnd - 1] == '\n') selEnd - 1 else selEnd
        val blockStart = text.lastIndexOf('\n', (selStart - 1).coerceAtLeast(0))
            .let { if (selStart == 0) 0 else if (it < 0) 0 else it + 1 }
        val blockEnd = text.indexOf('\n', effectiveEnd).let { if (it < 0) text.length else it }
        val segment = text.substring(blockStart, blockEnd)
        val lines = segment.split('\n')
        val nonBlank = lines.filter { it.isNotBlank() }

        var firstDelta = 0
        var totalDelta = 0
        val newLines = if (nonBlank.isEmpty()) {
            lines.mapIndexed { idx, line ->
                val updated = if (idx == 0 || lines.size == 1) "$line# " else line
                val d = updated.length - line.length
                if (idx == 0) firstDelta = d
                totalDelta += d
                updated
            }
        } else {
            val allCommented = nonBlank.all { it.trimStart().startsWith("#") }
            if (allCommented) {
                lines.mapIndexed { idx, line ->
                    val updated = if (line.isBlank()) {
                        line
                    } else {
                        val hashPos = line.indexOfFirst { it != ' ' }
                        when {
                            hashPos >= 0 && line.startsWith("# ", hashPos) ->
                                line.removeRange(hashPos, hashPos + 2)
                            hashPos >= 0 && line[hashPos] == '#' ->
                                line.removeRange(hashPos, hashPos + 1)
                            else -> line
                        }
                    }
                    val d = updated.length - line.length
                    if (idx == 0) firstDelta = d
                    totalDelta += d
                    updated
                }
            } else {
                val minIndent = nonBlank.minOf { it.takeWhile { ch -> ch == ' ' }.length }
                lines.mapIndexed { idx, line ->
                    val updated = if (line.isBlank()) {
                        line
                    } else {
                        line.substring(0, minIndent) + "# " + line.substring(minIndent)
                    }
                    val d = updated.length - line.length
                    if (idx == 0) firstDelta = d
                    totalDelta += d
                    updated
                }
            }
        }

        val replaced = newLines.joinToString("\n")
        val updatedText = text.substring(0, blockStart) + replaced + text.substring(blockEnd)
        val newStart = (selStart + firstDelta).coerceIn(blockStart, updatedText.length)
        val newEnd = if (selStart == selEnd) {
            newStart
        } else {
            (selEnd + totalDelta).coerceIn(newStart, updatedText.length)
        }
        return TextFieldValue(updatedText, TextRange(newStart, newEnd))
    }

    /**
     * Auto-fixes common mobile Python indentation mistakes:
     * - normalizes tabs & unicode spaces to 4 regular spaces
     * - trims trailing whitespace
     * - aligns block depth cleanly (4 spaces after `:`, matching `elif`/`else` dedent)
     */
    fun autoFormatCode(code: String): String {
        val rawLines = normalizeSpaces(code).replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val out = ArrayList<String>(rawLines.size)
        var expectedDepth = 0
        val dedentKwRx = Regex("^(elif\\b|else\\s*:|except\\b|finally\\s*:)")
        val returnKwRx = Regex("^(return|break|continue|pass|raise)(\\b|$)")
        var parenDepth = 0
        var inTriple: Char? = null

        for (raw in rawLines) {
            if (inTriple != null) {
                out.add(raw)
                inTriple = advanceTripleQuote(raw, inTriple)
                continue
            }
            val nextTriple = advanceTripleQuote(raw, null)
            val trimmedRight = raw.trimEnd()
            val trimmed = trimmedRight.trimStart()
            if (trimmed.isEmpty()) {
                out.add("")
                inTriple = nextTriple
                continue
            }
            if (parenDepth > 0) {
                out.add(TAB.repeat(expectedDepth + 1) + trimmed)
                parenDepth = (parenDepth + countParenDelta(trimmed)).coerceAtLeast(0)
                inTriple = nextTriple
                continue
            }
            if (dedentKwRx.containsMatchIn(trimmed) && expectedDepth > 0) {
                expectedDepth--
            }
            out.add(TAB.repeat(expectedDepth) + trimmed)
            if (nextTriple == null) {
                val codeOnly = stripTrailingComment(trimmed).trim()
                parenDepth = (parenDepth + countParenDelta(codeOnly)).coerceAtLeast(0)
                if (parenDepth == 0) {
                    when {
                        codeOnly.endsWith(":") -> expectedDepth++
                        returnKwRx.containsMatchIn(codeOnly) && expectedDepth > 0 -> expectedDepth--
                    }
                }
            }
            inTriple = nextTriple
        }
        return out.joinToString("\n")
    }

    private fun advanceTripleQuote(line: String, current: Char?): Char? {
        var triple = current
        var single: Char? = null
        var i = 0
        val n = line.length
        while (i < n) {
            val c = line[i]
            if (triple != null) {
                if (c == '\\' && i + 1 < n) { i += 2; continue }
                if (i + 2 < n && c == triple && line[i + 1] == triple && line[i + 2] == triple) {
                    triple = null; i += 3; continue
                }
                i++; continue
            }
            if (single != null) {
                if (c == '\\' && i + 1 < n) { i += 2; continue }
                if (c == single) single = null
                i++; continue
            }
            if (c == '#') return null
            if (c == '\'' || c == '"') {
                if (i + 2 < n && line[i + 1] == c && line[i + 2] == c) {
                    triple = c; i += 3; continue
                }
                single = c
            }
            i++
        }
        return triple
    }

    private fun countParenDelta(line: String): Int {
        var delta = 0
        var inStr: Char? = null
        var escaped = false
        for (c in line) {
            if (escaped) { escaped = false; continue }
            if (c == '\\' && inStr != null) { escaped = true; continue }
            if (inStr != null) {
                if (c == inStr) inStr = null
                continue
            }
            when (c) {
                '\'', '"' -> inStr = c
                '#' -> break
                '(', '[', '{' -> delta++
                ')', ']', '}' -> delta--
            }
        }
        return delta
    }

    private fun stripTrailingComment(line: String): String {
        var inStr: Char? = null
        var escaped = false
        for (i in line.indices) {
            val c = line[i]
            if (escaped) { escaped = false; continue }
            if (c == '\\' && inStr != null) { escaped = true; continue }
            if (inStr != null) {
                if (c == inStr) inStr = null
                continue
            }
            if (c == '\'' || c == '"') {
                inStr = c
            } else if (c == '#') {
                return line.substring(0, i)
            }
        }
        return line
    }

    /**
     * Context-aware auto-completion inspired by lightweight Python IDEs:
     * 1. Inside `["` or `['`, suggests exact dict keys from selected data sources.
     * 2. Otherwise suggests matching data sources, user-defined functions/vars,
     *    Python keywords, and built-in helpers.
     */
    fun getAutocompleteSuggestions(
        text: String,
        cursor: Int,
        dictKeys: List<String> = emptyList(),
        sourceNames: List<String> = emptyList(),
        maxItems: Int = 12
    ): List<AutoCompleteItem> {
        val safe = cursor.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (safe - 1).coerceAtLeast(0))
            .let { if (safe == 0) 0 else if (it < 0) 0 else it + 1 }
        val beforeOnLine = text.substring(lineStart, safe)
        val after = text.substring(safe)

        // Do not show suggestions inside a # comment
        if (isInsideComment(beforeOnLine)) return emptyList()

        // Mode 1: Dict key completion after [" or ['
        val dictMatch = DICT_KEY_RX.find(beforeOnLine)
        if (dictMatch != null) {
            val quote = dictMatch.groupValues[1]
            val prefix = dictMatch.groupValues[2]
            val prefixLower = prefix.lowercase()
            val keyStart = safe - prefix.length
            val hasClosingQuoteBracket = after.startsWith("$quote]")
            val hasClosingQuote = !hasClosingQuoteBracket && after.startsWith(quote)
            val replaceEnd = when {
                hasClosingQuoteBracket -> safe + 2
                hasClosingQuote -> safe + 1
                else -> safe
            }
            val insertSuffix = "$quote]"
            val keysPool = dictKeys.distinct()
            val prefixHits = keysPool.filter {
                it.lowercase().startsWith(prefixLower) && it != prefix
            }
            val containsHits = if (prefixLower.isNotEmpty()) {
                keysPool.filter {
                    !it.lowercase().startsWith(prefixLower) &&
                        it.lowercase().contains(prefixLower)
                }
            } else emptyList()
            return (prefixHits + containsHits)
                .take(maxItems)
                .map { k ->
                    AutoCompleteItem(
                        label = k,
                        insertText = k + insertSuffix,
                        cursorOffset = k.length + insertSuffix.length,
                        kind = "KEY",
                        replaceStart = keyStart,
                        replaceEnd = replaceEnd
                    )
                }
        }

        // Mode 1.5: Method completion after `expr.partial`
        val methodMatch = DOT_METHOD_RX.find(beforeOnLine)
        if (methodMatch != null) {
            val prefix = methodMatch.groupValues[1]
            val prefixLower = prefix.lowercase()
            val replaceStart = safe - prefix.length
            return PY_EDITOR_METHODS
                .filter { it.lowercase().startsWith(prefixLower) && it != prefix }
                .take(maxItems)
                .map { m ->
                    val cursorOff = m.length + 1
                    AutoCompleteItem(
                        label = ".$m()",
                        insertText = "$m()",
                        cursorOffset = cursorOff,
                        kind = "MTH",
                        replaceStart = replaceStart,
                        replaceEnd = safe
                    )
                }
        }

        // Mode 2: Identifier completion (sources, user defs/vars, keywords, built-ins)
        val identMatch = IDENT_TAIL_RX.find(beforeOnLine) ?: return emptyList()
        val prefix = identMatch.groupValues[1]
        if (prefix.isEmpty()) return emptyList()
        val prefixLower = prefix.lowercase()
        val replaceStart = safe - prefix.length

        // Collect user-defined functions & variables from the current script
        val userFuncs = linkedSetOf<String>()
        val userVars = linkedSetOf<String>()
        for (line in text.split('\n')) {
            USER_DEF_RX.find(line)?.groupValues?.get(1)?.let { userFuncs.add(it) }
            USER_VAR_RX.find(line)?.groupValues?.get(1)?.let { userVars.add(it) }
            USER_FOR_RX.find(line)?.groupValues?.get(1)?.let { userVars.add(it) }
        }

        val allSources = (sourceNames + PY_EDITOR_SOURCES).distinct()
        val candidates = ArrayList<AutoCompleteItem>()

        fun addIfMatch(label: String, insertText: String, cursorOff: Int, kind: String, skipExact: Boolean = true) {
            if (skipExact && label == prefix) return
            if (label.lowercase().startsWith(prefixLower)) {
                candidates.add(
                    AutoCompleteItem(
                        label = label,
                        insertText = insertText,
                        cursorOffset = cursorOff,
                        kind = kind,
                        replaceStart = replaceStart,
                        replaceEnd = safe
                    )
                )
            }
        }

        allSources.forEach { addIfMatch(it, it, it.length, "SRC") }
        userFuncs.forEach { addIfMatch(it, "$it()", it.length + 1, "FN", skipExact = false) }
        userVars.forEach { addIfMatch(it, it, it.length, "VAR") }
        PY_EDITOR_KEYWORDS.forEach { kw ->
            val (ins, off) = when (kw) {
                "if", "elif", "for", "while", "def" -> "$kw " to (kw.length + 1)
                "else" -> "else:\n    " to 10
                else -> kw to kw.length
            }
            addIfMatch(kw, ins, off, "KW", skipExact = kw !in setOf("if", "elif", "else", "for", "while", "def"))
        }
        PY_EDITOR_BUILTINS.forEach { fn ->
            addIfMatch(fn, "$fn()", fn.length + 1, "FN", skipExact = false)
        }

        return candidates
            .distinctBy { it.label }
            .take(maxItems)
    }

    fun applySuggestion(value: TextFieldValue, item: AutoCompleteItem): TextFieldValue {
        val text = value.text
        val start = item.replaceStart.coerceIn(0, text.length)
        val rawEnd = if (item.replaceEnd >= 0) item.replaceEnd else value.selection.max
        val end = rawEnd.coerceIn(start, text.length)
        val updated = text.substring(0, start) + item.insertText + text.substring(end)
        val nextCursor = (start + item.cursorOffset).coerceIn(0, updated.length)
        return TextFieldValue(updated, TextRange(nextCursor))
    }

    /**
     * Lightweight debugger hint for unclosed brackets/quotes when the main parser
     * hasn't already flagged a line error.
     */
    fun findBracketOrQuoteHint(code: String): String? {
        data class OpenSym(val ch: Char, val line: Int)
        data class HintFState(var inFormatSpec: Boolean = false, var bracketDepth: Int = 0, var dictDepth: Int = 0)
        val stack = ArrayDeque<OpenSym>()
        var inStr: Char? = null
        var inTriple = false
        var isFStr = false
        var isRawStr = false
        val fStack = ArrayDeque<HintFState>()
        var fInnerQ: Char? = null
        var fInnerTriple = false
        var fInnerComment = false
        var strLine = 1
        var inComment = false
        var line = 1
        var i = 0
        val n = code.length

        while (i < n) {
            val c = code[i]
            if (c == '\n') {
                if (inStr != null && !inTriple) return "Line $strLine: Unclosed quote $inStr"
                line++
                inComment = false
                fInnerComment = false
                i++
                continue
            }
            if (inComment) { i++; continue }
            if (inStr != null) {
                if (isFStr && fStack.isNotEmpty()) {
                    val top = fStack.last()
                    if (top.inFormatSpec) {
                        when {
                            !inTriple && c == inStr -> return "Line $line: Unclosed '{' in f-string"
                            inTriple && i + 2 < n && c == inStr && code[i + 1] == inStr && code[i + 2] == inStr ->
                                return "Line $line: Unclosed '{' in f-string"
                            c == '{' -> fStack.addLast(HintFState())
                            c == '}' -> fStack.removeLast()
                        }
                        i++; continue
                    }
                    if (fInnerComment) { i++; continue }
                    if (fInnerQ != null) {
                        if (c == '\\' && i + 1 < n) { i += 2; continue }
                        if (fInnerTriple && i + 2 < n && c == fInnerQ && code[i + 1] == fInnerQ && code[i + 2] == fInnerQ) {
                            fInnerQ = null; fInnerTriple = false; i += 3; continue
                        }
                        if (!fInnerTriple && c == fInnerQ) fInnerQ = null
                        i++; continue
                    }
                    when (c) {
                        '#' -> fInnerComment = true
                        '\'', '"' -> {
                            if (i + 2 < n && code[i + 1] == c && code[i + 2] == c) {
                                fInnerQ = c; fInnerTriple = true; i += 3; continue
                            } else {
                                fInnerQ = c; fInnerTriple = false
                            }
                        }
                        '(', '[' -> top.bracketDepth++
                        ')', ']' -> if (top.bracketDepth > 0) top.bracketDepth--
                        '{' -> top.dictDepth++
                        '}' -> if (top.dictDepth > 0) top.dictDepth-- else fStack.removeLast()
                        ':' -> if (top.bracketDepth == 0 && top.dictDepth == 0 && !(i + 1 < n && code[i + 1] == '=')) {
                            top.inFormatSpec = true
                        }
                    }
                    i++; continue
                }
                if (!isRawStr && c == '\\' && i + 1 < n) {
                    if (code[i + 1] == '\n') line++
                    i += 2
                    continue
                }
                if (isRawStr && c == '\\' && i + 1 < n && (code[i + 1] == inStr || code[i + 1] == '\\')) {
                    i += 2
                    continue
                }
                if (isFStr && c == '{') {
                    if (i + 1 < n && code[i + 1] == '{') { i += 2; continue }
                    fStack.addLast(HintFState()); i++; continue
                }
                if (isFStr && c == '}') {
                    if (i + 1 < n && code[i + 1] == '}') { i += 2; continue }
                    return "Line $line: Unescaped '}' in f-string"
                }
                if (inTriple && i + 2 < n && c == inStr && code[i + 1] == inStr && code[i + 2] == inStr) {
                    inStr = null; inTriple = false; isFStr = false; isRawStr = false
                    i += 3; continue
                }
                if (!inTriple && c == inStr) {
                    inStr = null; isFStr = false; isRawStr = false
                }
                i++; continue
            }

            // Detect string prefix (rf, fr, f, r, u, b)
            if (i == 0 || (!code[i - 1].isLetterOrDigit() && code[i - 1] != '_')) {
                if (i + 2 < n && (code[i + 2] == '\'' || code[i + 2] == '"')) {
                    val p2 = "${c.lowercaseChar()}${code[i + 1].lowercaseChar()}"
                    if (p2 in setOf("rf", "fr", "rb", "br")) {
                        isFStr = p2.contains('f')
                        isRawStr = p2.contains('r')
                        val q = code[i + 2]
                        inStr = q
                        inTriple = i + 4 < n && code[i + 3] == q && code[i + 4] == q
                        strLine = line
                        fStack.clear(); fInnerQ = null
                        i += if (inTriple) 5 else 3
                        continue
                    }
                }
                if (c.lowercaseChar() in setOf('f', 'r', 'b', 'u') &&
                    i + 1 < n && (code[i + 1] == '\'' || code[i + 1] == '"')
                ) {
                    isFStr = c.lowercaseChar() == 'f'
                    isRawStr = c.lowercaseChar() == 'r'
                    val q = code[i + 1]
                    inStr = q
                    inTriple = i + 3 < n && code[i + 2] == q && code[i + 3] == q
                    strLine = line
                    fStack.clear(); fInnerQ = null
                    i += if (inTriple) 4 else 2
                    continue
                }
            }

            when (c) {
                '#' -> inComment = true
                '\'', '"' -> {
                    inStr = c
                    isFStr = false
                    isRawStr = false
                    fStack.clear(); fInnerQ = null
                    inTriple = i + 2 < n && code[i + 1] == c && code[i + 2] == c
                    strLine = line
                    i += if (inTriple) 3 else 1
                    continue
                }
                '(', '[', '{' -> stack.addLast(OpenSym(c, line))
                ')', ']', '}' -> {
                    val expected = when (c) { ')' -> '('; ']' -> '['; else -> '{' }
                    if (stack.isEmpty()) return "Line $line: Extra closing '$c'"
                    val top = stack.removeLast()
                    if (top.ch != expected) {
                        return "Line $line: Expected closing for '${top.ch}' (Line ${top.line}), got '$c'"
                    }
                }
            }
            i++
        }
        if (inStr != null) {
            return if (inTriple) "Line $strLine: Unclosed triple quote $inStr$inStr$inStr"
            else "Line $strLine: Unclosed quote $inStr"
        }
        val leftover = stack.lastOrNull() ?: return null
        return "Line ${leftover.line}: Unclosed '${leftover.ch}'"
    }

    private fun isInsideComment(beforeOnLine: String): Boolean {
        var inStr: Char? = null
        var escaped = false
        for (c in beforeOnLine) {
            if (escaped) { escaped = false; continue }
            if (c == '\\' && inStr != null) { escaped = true; continue }
            if (inStr != null) {
                if (c == inStr) inStr = null
                continue
            }
            if (c == '\'' || c == '"') inStr = c
            else if (c == '#') return true
        }
        return false
    }
}

private val PY_EDITOR_KEYWORDS = setOf(
    "if", "elif", "else", "for", "in", "is", "while", "def", "lambda", "return",
    "break", "continue", "pass", "del", "try", "except", "finally", "raise",
    "assert", "global", "nonlocal", "as", "and", "or", "not", "True", "False", "None"
)

private val PY_EDITOR_BUILTINS = setOf(
    "len", "sum", "str", "int", "float", "bool", "min", "max", "abs", "round",
    "range", "sorted", "reversed", "list", "dict", "set", "frozenset", "tuple",
    "enumerate", "zip", "map", "filter", "any", "all", "repr", "ascii", "ord", "chr",
    "bin", "oct", "hex", "callable", "id", "pow", "divmod", "format", "isinstance",
    "type", "print",
    "re_find", "re_sub", "re_match", "hhmm_to_min", "min_to_hhmm", "time_diff",
    "hhmm", "minutes", "fmt_dur", "dot_fmt", "safe_int", "safe_float",
    "join_non_empty", "unique", "contains", "to_dict"
)

private val PY_EDITOR_METHODS = listOf(
    "strip", "lstrip", "rstrip", "upper", "lower", "casefold", "title", "capitalize", "swapcase",
    "replace", "split", "rsplit", "splitlines", "partition", "rpartition", "join",
    "find", "rfind", "index", "rindex", "startswith", "endswith", "removeprefix", "removesuffix",
    "count", "zfill", "ljust", "rjust", "center", "expandtabs", "format",
    "isdigit", "isdecimal", "isalpha", "isalnum", "isspace", "islower", "isupper", "isnumeric", "istitle",
    "append", "extend", "insert", "copy", "pop", "remove", "reverse", "sort", "clear",
    "get", "setdefault", "update", "keys", "values", "items", "popitem", "fromkeys",
    "add", "discard", "union", "intersection", "intersection_update", "difference",
    "difference_update", "symmetric_difference", "symmetric_difference_update",
    "issubset", "issuperset", "isdisjoint"
)

private val PY_EDITOR_SOURCES = setOf(
    "register", "report33", "events", "feeders", "tabs", "tokens", "remarks", "meta"
)

private class PythonSyntaxPalette(isDark: Boolean) {
    val keyword = if (isDark) Color(0xFFC792EA) else Color(0xFF7B1FA2)
    val builtin = if (isDark) Color(0xFF82AAFF) else Color(0xFF1565C0)
    val source = if (isDark) Color(0xFF4EC9B0) else Color(0xFF00695C)
    val string = if (isDark) Color(0xFFC3E88D) else Color(0xFF2E7D32)
    val number = if (isDark) Color(0xFFF78C6C) else Color(0xFFD84315)
    val comment = if (isDark) Color(0xFF7F8C9A) else Color(0xFF607D8B)
    val funcName = if (isDark) Color(0xFFFFCB6B) else Color(0xFFB26A00)
    val punct = if (isDark) Color(0xFF89DDFF) else Color(0xFF0277BD)
}

internal fun highlightPythonSyntax(
    src: String,
    isDark: Boolean,
    applyStyle: (SpanStyle, Int, Int) -> Unit
) {
    val palette = PythonSyntaxPalette(isDark)
    val n = src.length
    var i = 0
    var afterDef = false
    while (i < n) {
        val c = src[i]
        when {
            c == '#' -> {
                val start = i
                while (i < n && src[i] != '\n') i++
                applyStyle(SpanStyle(color = palette.comment), start, i)
            }
            run {
                val isIdentStartBoundary = (i == 0 || (!src[i - 1].isLetterOrDigit() && src[i - 1] != '_'))
                val prefixMatch = if (isIdentStartBoundary) {
                    when {
                        i + 2 < n && (src[i + 2] == '"' || src[i + 2] == '\'') &&
                            "${c.lowercaseChar()}${src[i + 1].lowercaseChar()}" in setOf("rf", "fr", "rb", "br") ->
                            Triple(2, "${c.lowercaseChar()}${src[i + 1].lowercaseChar()}".contains('f'), "${c.lowercaseChar()}${src[i + 1].lowercaseChar()}".contains('r'))
                        c.lowercaseChar() in setOf('f', 'r', 'u', 'b') &&
                            i + 1 < n && (src[i + 1] == '"' || src[i + 1] == '\'') ->
                            Triple(1, c.lowercaseChar() == 'f', c.lowercaseChar() == 'r')
                        c == '"' || c == '\'' -> Triple(0, false, false)
                        else -> null
                    }
                } else if (c == '"' || c == '\'') {
                    Triple(0, false, false)
                } else null

                if (prefixMatch != null) {
                    val (pLen, isF, isRaw) = prefixMatch
                    val start = i
                    val qIdx = i + pLen
                    val q = src[qIdx]
                    val isTriple = qIdx + 2 < n && src[qIdx + 1] == q && src[qIdx + 2] == q
                    i = qIdx + if (isTriple) 3 else 1
                    var segStart = start
                    data class VisFState(var inFormatSpec: Boolean = false, var bracketDepth: Int = 0, var dictDepth: Int = 0)
                    val fStack = ArrayDeque<VisFState>()
                    var innerQ: Char? = null
                    var innerComment = false
                    while (i < n) {
                        val ch = src[i]
                        if (!isTriple && ch == '\n') break
                        if (isF && fStack.isNotEmpty()) {
                            val top = fStack.last()
                            if (top.inFormatSpec) {
                                if (!isTriple && ch == q) break
                                when (ch) {
                                    '{' -> fStack.addLast(VisFState())
                                    '}' -> {
                                        fStack.removeLast()
                                        if (fStack.isEmpty()) {
                                            applyStyle(SpanStyle(color = palette.punct, fontWeight = FontWeight.SemiBold), i, i + 1)
                                            i++
                                            segStart = i
                                            continue
                                        }
                                    }
                                }
                                i++; continue
                            }
                            if (ch == '\n') { innerComment = false; i++; continue }
                            if (innerComment) { i++; continue }
                            if (innerQ != null) {
                                if (ch == '\\' && i + 1 < n) { i += 2; continue }
                                if (ch == innerQ) innerQ = null
                                i++; continue
                            }
                            when (ch) {
                                '#' -> innerComment = true
                                '\'', '"' -> innerQ = ch
                                '(', '[' -> top.bracketDepth++
                                ')', ']' -> if (top.bracketDepth > 0) top.bracketDepth--
                                '{' -> top.dictDepth++
                                '}' -> {
                                    if (top.dictDepth > 0) {
                                        top.dictDepth--
                                    } else {
                                        fStack.removeLast()
                                        if (fStack.isEmpty()) {
                                            applyStyle(SpanStyle(color = palette.punct, fontWeight = FontWeight.SemiBold), i, i + 1)
                                            i++
                                            segStart = i
                                            continue
                                        }
                                    }
                                }
                                ':' -> if (top.bracketDepth == 0 && top.dictDepth == 0 && !(i + 1 < n && src[i + 1] == '=')) {
                                    top.inFormatSpec = true
                                }
                            }
                            i++; continue
                        }
                        if (isF && ch == '{') {
                            if (i + 1 < n && src[i + 1] == '{') { i += 2; continue }
                            if (i > segStart) applyStyle(SpanStyle(color = palette.string), segStart, i)
                            applyStyle(SpanStyle(color = palette.punct, fontWeight = FontWeight.SemiBold), i, i + 1)
                            fStack.addLast(VisFState())
                            i++
                            continue
                        }
                        if (!isRaw && ch == '\\' && i + 1 < n) { i += 2; continue }
                        if (isRaw && ch == '\\' && i + 1 < n && (src[i + 1] == q || src[i + 1] == '\\')) { i += 2; continue }
                        if (isTriple && i + 2 < n && ch == q && src[i + 1] == q && src[i + 2] == q) {
                            i += 3; break
                        }
                        if (!isTriple && ch == q) {
                            i++; break
                        }
                        i++
                    }
                    if (i > segStart && fStack.isEmpty()) {
                        applyStyle(SpanStyle(color = palette.string), segStart, i)
                    }
                    true
                } else false
            } -> { /* string highlighted */ }
            c.isDigit() || (c == '.' && i + 1 < n && src[i + 1].isDigit()) -> {
                val start = i
                if (c == '0' && i + 1 < n && src[i + 1].lowercaseChar() in setOf('x', 'o', 'b')) {
                    i += 2
                    while (i < n && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                } else {
                    while (i < n && (src[i].isDigit() || src[i] == '.' || src[i] == '_')) i++
                    if (i < n && (src[i] == 'e' || src[i] == 'E')) {
                        i++
                        if (i < n && (src[i] == '+' || src[i] == '-')) i++
                        while (i < n && (src[i].isDigit() || src[i] == '_')) i++
                    }
                }
                applyStyle(SpanStyle(color = palette.number), start, i)
            }
            c.isLetter() || c == '_' -> {
                val start = i
                while (i < n && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                val word = src.substring(start, i)
                when {
                    afterDef -> {
                        applyStyle(SpanStyle(color = palette.funcName, fontWeight = FontWeight.SemiBold), start, i)
                        afterDef = false
                    }
                    word in PY_EDITOR_KEYWORDS -> {
                        applyStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold), start, i)
                        afterDef = (word == "def")
                    }
                    word in PY_EDITOR_BUILTINS -> {
                        applyStyle(SpanStyle(color = palette.builtin), start, i)
                    }
                    word in PY_EDITOR_SOURCES -> {
                        applyStyle(SpanStyle(color = palette.source, fontWeight = FontWeight.Medium), start, i)
                    }
                    else -> afterDef = false
                }
            }
            c == ':' || c == '(' || c == ')' || c == '[' || c == ']' || c == '{' || c == '}' -> {
                applyStyle(SpanStyle(color = palette.punct, fontWeight = FontWeight.SemiBold), i, i + 1)
                i++
            }
            c == ' ' || c == '\t' || c == '\n' -> i++
            else -> {
                afterDef = false
                i++
            }
        }
    }
}

internal class PythonSyntaxVisualTransformation(private val isDark: Boolean) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val annotated = buildAnnotatedString {
            append(text.text)
            highlightPythonSyntax(text.text, isDark) { style, start, end ->
                addStyle(style, start, end)
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}

internal class PythonSyntaxOutputTransformation(private val isDark: Boolean) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        highlightPythonSyntax(asCharSequence().toString(), isDark) { style, start, end ->
            addStyle(style, start, end)
        }
    }
}

@Composable
fun PythonCodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    syntaxError: String?,
    modifier: Modifier = Modifier,
    autoCompleteKeys: List<String> = emptyList(),
    autoCompleteSources: List<String> = emptyList(),
    sourcePreviews: List<PythonMiniScriptEngine.DataSourcePreview> = emptyList(),
    editorTitle: String = "Python",
    livePreview: PythonMiniScriptEngine.RunResult? = null,
    liveMaxSteps: Int = PythonMiniScriptEngine.DEFAULT_MAX_STEPS,
    isPreviewLoading: Boolean = false,
    syntaxWarning: String? = null
) {
    // Atomic TextFieldState + shared undo/redo state preserved across inline <-> fullscreen transitions.
    // Owning TextFieldState prevents parent recomposition latency from resetting Android IME batch edits or wiping composing words.
    val editorState = remember { TextFieldState(value.text, value.selection) }
    var fontSp by remember { mutableFloatStateOf(12f) }
    var isFullscreen by remember { mutableStateOf(false) }
    var toolbarVisible by remember { mutableStateOf(true) }
    var showSourcesDialog by remember { mutableStateOf(false) }
    var showLiveDialog by remember { mutableStateOf(false) }
    val undoStack = remember { mutableStateListOf<TextFieldValue>() }
    val redoStack = remember { mutableStateListOf<TextFieldValue>() }
    var prevTrackedValue by remember { mutableStateOf(value) }
    val emittedEchoQueue = remember { ArrayDeque<Pair<String, TextRange>>() }
    var externalScrollSeq by remember { mutableIntStateOf(0) }

    fun currentSnapshot(): TextFieldValue =
        TextFieldValue(editorState.text.toString(), editorState.selection)

    fun applyProgrammaticToState(
        next: TextFieldValue,
        recordUndo: Boolean = true,
        bumpScroll: Boolean = true
    ) {
        val cur = currentSnapshot()
        val safeStart = next.selection.start.coerceIn(0, next.text.length)
        val safeEnd = next.selection.end.coerceIn(0, next.text.length)
        val clamped = TextFieldValue(next.text, TextRange(safeStart, safeEnd))
        if (recordUndo && clamped.text != cur.text) {
            undoStack.add(cur)
            if (undoStack.size > 100) undoStack.removeAt(0)
            redoStack.clear()
        }
        prevTrackedValue = clamped
        emittedEchoQueue.addLast(clamped.text to clamped.selection)
        if (emittedEchoQueue.size > 32) emittedEchoQueue.removeFirst()
        editorState.edit {
            if (asCharSequence().toString() != clamped.text) {
                replace(0, length, clamped.text)
            }
            selection = clamped.selection
        }
        onValueChange(clamped)
        if (bumpScroll) externalScrollSeq++
    }

    LaunchedEffect(editorState) {
        snapshotFlow { editorState.text.toString() to editorState.selection }
            .collect { (text, sel) ->
                val prev = prevTrackedValue
                if (text != prev.text || sel != prev.selection) {
                    if (text != prev.text) {
                        undoStack.add(prev)
                        if (undoStack.size > 100) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    val nextVal = TextFieldValue(text, sel)
                    prevTrackedValue = nextVal
                    emittedEchoQueue.addLast(text to sel)
                    if (emittedEchoQueue.size > 32) emittedEchoQueue.removeFirst()
                    onValueChange(nextVal)
                }
            }
    }

    LaunchedEffect(value.text, value.selection) {
        val key = value.text to value.selection
        val matchIdx = emittedEchoQueue.indexOfFirst { it == key }
        if (matchIdx >= 0) {
            repeat(matchIdx + 1) { emittedEchoQueue.removeFirst() }
            return@LaunchedEffect
        }
        val cur = currentSnapshot()
        if (value.text != cur.text || value.selection != cur.selection) {
            if (value.text != cur.text) {
                undoStack.add(cur)
                if (undoStack.size > 100) undoStack.removeAt(0)
                redoStack.clear()
            }
            emittedEchoQueue.clear()
            val safeStart = value.selection.start.coerceIn(0, value.text.length)
            val safeEnd = value.selection.end.coerceIn(0, value.text.length)
            val clamped = TextFieldValue(value.text, TextRange(safeStart, safeEnd))
            prevTrackedValue = clamped
            editorState.edit {
                if (asCharSequence().toString() != clamped.text) {
                    replace(0, length, clamped.text)
                }
                selection = clamped.selection
            }
            externalScrollSeq++
        }
    }

    val handleUndo: () -> Unit = {
        if (undoStack.isNotEmpty()) {
            val cur = currentSnapshot()
            val prev = undoStack.removeAt(undoStack.lastIndex)
            redoStack.add(cur)
            applyProgrammaticToState(prev, recordUndo = false, bumpScroll = true)
        }
    }

    val handleRedo: () -> Unit = {
        if (redoStack.isNotEmpty()) {
            val cur = currentSnapshot()
            val next = redoStack.removeAt(redoStack.lastIndex)
            undoStack.add(cur)
            applyProgrammaticToState(next, recordUndo = false, bumpScroll = true)
        }
    }

    if (isFullscreen) {
        Dialog(
            onDismissRequest = { isFullscreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("py_fullscreen_root")
            ) {
                PythonCodeEditorSurface(
                    editorState = editorState,
                    commitProgrammatic = { next -> applyProgrammaticToState(next) },
                    externalScrollSeq = externalScrollSeq,
                    syntaxError = syntaxError,
                    syntaxWarning = syntaxWarning,
                    autoCompleteKeys = autoCompleteKeys,
                    autoCompleteSources = autoCompleteSources,
                    sourceCount = sourcePreviews.size,
                    editorTitle = editorTitle,
                    fontSp = fontSp,
                    onFontSpChange = { fontSp = it },
                    undoEnabled = undoStack.isNotEmpty(),
                    redoEnabled = redoStack.isNotEmpty(),
                    onUndo = handleUndo,
                    onRedo = handleRedo,
                    toolbarVisible = toolbarVisible,
                    onToggleToolbar = { toolbarVisible = !toolbarVisible },
                    isFullscreen = true,
                    onToggleFullscreen = { isFullscreen = false },
                    onOpenSources = { showSourcesDialog = true },
                    livePreview = livePreview,
                    onOpenLivePreview = { showLiveDialog = true },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    } else {
        PythonCodeEditorSurface(
            editorState = editorState,
            commitProgrammatic = { next -> applyProgrammaticToState(next) },
            externalScrollSeq = externalScrollSeq,
            syntaxError = syntaxError,
            syntaxWarning = syntaxWarning,
            autoCompleteKeys = autoCompleteKeys,
            autoCompleteSources = autoCompleteSources,
            sourceCount = sourcePreviews.size,
            editorTitle = editorTitle,
            fontSp = fontSp,
            onFontSpChange = { fontSp = it },
            undoEnabled = undoStack.isNotEmpty(),
            redoEnabled = redoStack.isNotEmpty(),
            onUndo = handleUndo,
            onRedo = handleRedo,
            toolbarVisible = toolbarVisible,
            onToggleToolbar = { toolbarVisible = !toolbarVisible },
            isFullscreen = false,
            onToggleFullscreen = { isFullscreen = true },
            onOpenSources = { showSourcesDialog = true },
            livePreview = livePreview,
            onOpenLivePreview = { showLiveDialog = true },
            modifier = modifier.fillMaxWidth()
        )
    }

    if (showSourcesDialog) {
        PythonDataSourcesDialog(
            sourcePreviews = sourcePreviews,
            onInsertSnippet = { snippet ->
                applyProgrammaticToState(PythonEditorUtils.insertSmartKeyword(currentSnapshot(), snippet))
            },
            onDismiss = { showSourcesDialog = false }
        )
    }

    if (showLiveDialog && livePreview != null) {
        PythonLiveOutputDialog(
            tokenTitle = editorTitle,
            preview = livePreview,
            maxSteps = liveMaxSteps,
            isCalculating = isPreviewLoading,
            onDismiss = { showLiveDialog = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PythonCodeEditorSurface(
    editorState: TextFieldState,
    commitProgrammatic: (TextFieldValue) -> Unit,
    externalScrollSeq: Int,
    syntaxError: String?,
    syntaxWarning: String?,
    autoCompleteKeys: List<String>,
    autoCompleteSources: List<String>,
    sourceCount: Int,
    editorTitle: String,
    fontSp: Float,
    onFontSpChange: (Float) -> Unit,
    undoEnabled: Boolean,
    redoEnabled: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    toolbarVisible: Boolean,
    onToggleToolbar: () -> Unit,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenSources: () -> Unit,
    livePreview: PythonMiniScriptEngine.RunResult?,
    onOpenLivePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val editorBg = if (isDark) Color(0xFF1A1E24) else Color(0xFFF6F8FA)
    val gutterBg = if (isDark) Color(0xFF14171C) else Color(0xFFECEFF4)
    val headerBg = if (isDark) Color(0xFF111419) else Color(0xFFE3E8EF)
    val activeLineBg = if (isDark) Color(0xFF262D38) else Color(0xFFE7EEF8)
    val errorLineBg = if (isDark) Color(0xFF4A1F24) else Color(0xFFFFE5E8)
    val textColor = if (isDark) Color(0xFFE6EDF3) else Color(0xFF1F2328)
    val gutterText = if (isDark) Color(0xFF6E7681) else Color(0xFF7B8794)
    val guideColor = if (isDark) Color(0x338B949E) else Color(0x3357606A)
    val warnColor = if (isDark) Color(0xFFE3B341) else Color(0xFFB26A00)

    val currentText = editorState.text.toString()
    val currentSelection = editorState.selection
    fun currentSnapshot(): TextFieldValue = TextFieldValue(editorState.text.toString(), editorState.selection)

    val bracketHint = remember(syntaxError, currentText) {
        if (syntaxError == null && currentText.isNotBlank()) {
            PythonEditorUtils.findBracketOrQuoteHint(currentText)
        } else null
    }
    val activeWarning = bracketHint ?: syntaxWarning
    val borderCol = when {
        syntaxError != null -> MaterialTheme.colorScheme.error
        activeWarning != null -> warnColor
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val outputTransform = remember(isDark) { PythonSyntaxOutputTransformation(isDark) }
    val pythonInputTransform = remember {
        InputTransformation {
            // Normalize unicode spaces and tabs pasted or typed from custom keyboards
            var i = 0
            while (i < length) {
                val ch = charAt(i)
                when {
                    ch == '\t' -> {
                        replace(i, i + 1, "    ")
                        i += 4
                    }
                    ch == '\u00A0' || ch == '\u2002' || ch == '\u2003' || ch == '\u2009' || ch == '\u3000' -> {
                        replace(i, i + 1, " ")
                        i++
                    }
                    else -> i++
                }
            }
            if (changes.changeCount == 1) {
                val newRange = changes.getRange(0)
                val origRange = changes.getOriginalRange(0)
                val buf = asCharSequence()
                if (newRange.length == 1 && newRange.start in buf.indices && buf[newRange.start] == '\n') {
                    val insPos = newRange.start
                    val nextIndent = PythonEditorUtils.computeEnterAutoIndent(buf.subSequence(0, insPos).toString())
                    if (nextIndent.isNotEmpty()) {
                        replace(insPos + 1, insPos + 1, nextIndent)
                        selection = TextRange(insPos + 1 + nextIndent.length)
                    }
                } else if (newRange.collapsed &&
                    origRange.length == 1 &&
                    origRange.start in originalText.indices &&
                    originalText[origRange.start] == ' '
                ) {
                    val delPos = newRange.start
                    val origBeforeEnd = originalText.subSequence(0, origRange.end).toString()
                    val extraRemove = PythonEditorUtils.computeSmartBackspaceExtraSpaces(origBeforeEnd)
                    if (extraRemove > 0 && delPos - extraRemove >= 0) {
                        val targetStart = delPos - extraRemove
                        replace(targetStart, delPos, "")
                        selection = TextRange(targetStart)
                    }
                }
            }
        }
    }
    val errorLine = remember(syntaxError, activeWarning) {
        PythonEditorUtils.parseErrorLine(syntaxError)
            ?: PythonEditorUtils.parseErrorLine(activeWarning)
    }
    val (cursorLine, cursorCol) = remember(currentText, currentSelection.start) {
        PythonEditorUtils.cursorLineCol(currentText, currentSelection.start)
    }
    val lines = remember(currentText) { currentText.split('\n') }
    val suggestions = remember(currentText, currentSelection.start, currentSelection.collapsed, autoCompleteKeys, autoCompleteSources) {
        if (currentSelection.collapsed) {
            PythonEditorUtils.getAutocompleteSuggestions(
                text = currentText,
                cursor = currentSelection.start,
                dictKeys = autoCompleteKeys,
                sourceNames = autoCompleteSources
            )
        } else emptyList()
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val focusRequester = remember { FocusRequester() }
    var lastTextLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var prevTextForScroll by remember { mutableStateOf(currentText) }
    var scrollRequestSeq by remember { mutableIntStateOf(0) }
    var actualViewportHeightPx by remember { mutableFloatStateOf(0f) }
    var actualCodeWidthPx by remember { mutableFloatStateOf(0f) }

    val lineHeightSp = (fontSp * 1.5f).sp
    val lineHeightDp = with(density) { lineHeightSp.toDp() }
    val monoStyle = TextStyle(
        fontFamily = JetBrainsMonoFont,
        fontSize = fontSp.sp,
        lineHeight = lineHeightSp,
        color = textColor
    )
    val fourSpacePx = remember(fontSp, density) {
        textMeasurer.measure("    ", style = monoStyle).size.width.toFloat().coerceAtLeast(1f)
    }
    val lineWidthCache = remember(fontSp, density) { HashMap<String, Float>() }
    val longestLinePx = remember(lines, fontSp, density) {
        if (lineWidthCache.size > 2000) lineWidthCache.clear()
        var maxW = 0f
        for (ln in lines) {
            if (ln.isEmpty()) continue
            val w = lineWidthCache[ln] ?: textMeasurer.measure(ln, style = monoStyle).size.width.toFloat().also {
                lineWidthCache[ln] = it
            }
            if (w > maxW) maxW = w
        }
        maxW
    }
    val horizontalPadPx = with(density) { 8.dp.toPx() }
    val verticalPadPx = with(density) { 8.dp.toPx() }
    val lineHeightPx = with(density) { lineHeightSp.toPx() }
    val gutterDigits = lines.size.toString().length.coerceAtLeast(2)
    val gutterWidthDp = (14f + gutterDigits * (fontSp * 0.72f)).dp.coerceAtLeast(36.dp)

    fun commitProgrammaticEdit(next: TextFieldValue) {
        commitProgrammatic(next)
        scrollRequestSeq++
        focusRequester.requestFocus()
    }

    fun triggerUndo() {
        onUndo()
        scrollRequestSeq++
        focusRequester.requestFocus()
    }

    fun triggerRedo() {
        onRedo()
        scrollRequestSeq++
        focusRequester.requestFocus()
    }

    // Bring cursor into view on text edits or explicit external jumps, never on manual viewport scrolling
    LaunchedEffect(currentText) {
        if (currentText != prevTextForScroll) {
            prevTextForScroll = currentText
            scrollRequestSeq++
        }
    }
    LaunchedEffect(externalScrollSeq) {
        if (externalScrollSeq > 0) scrollRequestSeq++
    }

    Surface(
        shape = if (isFullscreen) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp),
        color = editorBg,
        border = if (isFullscreen) null else BorderStroke(1.dp, borderCol),
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth().then(if (isFullscreen) Modifier.fillMaxHeight() else Modifier)) {
            // Always-visible Slim Header Bar: Title + Data Popup + Hide/Unhide Toolbar + Fullscreen
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = editorTitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = JetBrainsMonoFont,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // Live Output Preview Popup Button
                if (livePreview != null) {
                    val liveBg = if (livePreview.ok) {
                        if (isDark) Color(0xFF1F3B2C) else Color(0xFFDFF4E5)
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    }
                    val liveFg = if (livePreview.ok) {
                        if (isDark) Color(0xFF7EE787) else Color(0xFF1B6E33)
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = liveBg,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = "View live token output" }
                            .clickable(onClick = onOpenLivePreview)
                            .testTag("py_btn_live_preview")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (livePreview.ok) Icons.Rounded.Visibility else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = liveFg
                            )
                            Text(
                                text = if (livePreview.ok) "Live" else "Live!",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = liveFg
                            )
                        }
                    }
                }

                // Data Sources Popup Button
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = "View selected data sources" }
                        .clickable(onClick = onOpenSources)
                        .testTag("py_btn_sources")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (sourceCount > 0) "Data ($sourceCount)" else "Data",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                // Toolbar Hide / Unhide Toggle
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (toolbarVisible) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics {
                            contentDescription = if (toolbarVisible) "Hide coding toolbar" else "Show coding toolbar"
                        }
                        .clickable(onClick = onToggleToolbar)
                        .testTag("py_btn_toggle_toolbar")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Tools",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Icon(
                            imageVector = if (toolbarVisible) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Fullscreen Expand / Exit Button
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isFullscreen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    border = if (isFullscreen) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics {
                            contentDescription = if (isFullscreen) "Exit full screen editor" else "Open full screen editor"
                        }
                        .clickable(onClick = onToggleFullscreen)
                        .testTag("py_btn_fullscreen")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (isFullscreen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                        if (isFullscreen) {
                            Text(
                                text = "Done",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }

            // Collapsible Mobile IDE Coding Toolbar
            AnimatedVisibility(visible = toolbarVisible) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = borderCol.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(gutterBg)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("py_coding_toolbar"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorIconKey(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDesc = "Undo",
                            tag = "py_key_undo",
                            enabled = undoEnabled,
                            onClick = ::triggerUndo
                        )
                        EditorIconKey(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            contentDesc = "Redo",
                            tag = "py_key_redo",
                            enabled = redoEnabled,
                            onClick = ::triggerRedo
                        )
                        EditorKeyChip("⇥", "Indent +4", "py_key_indent") {
                            commitProgrammaticEdit(PythonEditorUtils.indentSelection(currentSnapshot(), +4))
                        }
                        EditorKeyChip("⇤", "Dedent -4", "py_key_dedent") {
                            commitProgrammaticEdit(PythonEditorUtils.indentSelection(currentSnapshot(), -4))
                        }
                        EditorKeyChip(":", "Colon", "py_key_colon") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), ":"))
                        }
                        EditorKeyChip("()", "Parens", "py_key_parens") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), "()", 1))
                        }
                        EditorKeyChip("[]", "Brackets", "py_key_brackets") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), "[]", 1))
                        }
                        EditorKeyChip("{}", "Braces", "py_key_braces") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), "{}", 1))
                        }
                        EditorKeyChip("\"\"", "Double quotes", "py_key_dquote") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), "\"\"", 1))
                        }
                        EditorKeyChip("''", "Single quotes", "py_key_squote") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), "''", 1))
                        }
                        EditorKeyChip("f\"\"", "f-string", "py_key_fstr") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), "f\"\"", 2))
                        }
                        EditorKeyChip("==", "Equals", "py_key_eqeq") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), " == "))
                        }
                        EditorKeyChip("!=", "Not equal", "py_key_neq") {
                            commitProgrammaticEdit(PythonEditorUtils.insertAtCursor(currentSnapshot(), " != "))
                        }
                        EditorKeyChip("#/", "Toggle comment", "py_key_hash") {
                            commitProgrammaticEdit(PythonEditorUtils.toggleLineComments(currentSnapshot()))
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    val formatted = PythonEditorUtils.autoFormatCode(currentSnapshot().text)
                                    commitProgrammaticEdit(
                                        TextFieldValue(
                                            formatted,
                                            TextRange(formatted.length)
                                        )
                                    )
                                }
                                .testTag("py_key_format")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AutoFixHigh,
                                    contentDescription = "Auto-fix indentation",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "Fix Indent",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    // Extra quick keywords strip in fullscreen for faster mobile coding
                    if (isFullscreen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(gutterBg)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(
                                "if " to "if",
                                "elif " to "elif",
                                "else:\n    " to "else",
                                "for r in register:\n    " to "for",
                                "while " to "while",
                                "def helper(x):\n    return x" to "def",
                                "return " to "return",
                                " and " to "and",
                                " or " to "or",
                                " in " to "in",
                                "not " to "not"
                            ).forEach { (ins, lbl) ->
                                EditorKeyChip(lbl, "Insert $lbl", "py_fs_kw_$lbl") {
                                    commitProgrammaticEdit(PythonEditorUtils.insertSmartKeyword(currentSnapshot(), ins))
                                }
                            }
                        }
                    }
                }
            }

            // Live Smart Auto-Complete Strip
            if (suggestions.isNotEmpty()) {
                HorizontalDivider(color = borderCol.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isDark) Color(0xFF1F252E) else Color(0xFFEFF3F9))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("py_autocomplete_bar"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    suggestions.forEach { item ->
                        val badgeColor = when (item.kind) {
                            "KEY" -> if (isDark) Color(0xFFC3E88D) else Color(0xFF2E7D32)
                            "SRC" -> if (isDark) Color(0xFF4EC9B0) else Color(0xFF00695C)
                            "KW" -> if (isDark) Color(0xFFC792EA) else Color(0xFF7B1FA2)
                            "FN" -> if (isDark) Color(0xFF82AAFF) else Color(0xFF1565C0)
                            else -> if (isDark) Color(0xFFFFCB6B) else Color(0xFFB26A00)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.5.dp, badgeColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    commitProgrammaticEdit(PythonEditorUtils.applySuggestion(currentSnapshot(), item))
                                }
                                .testTag("py_ac_${item.label}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.kind,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                                Text(
                                    text = item.label,
                                    fontFamily = JetBrainsMonoFont,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = borderCol.copy(alpha = 0.6f))

            // Code body with exact horizontal scrolling (no wrapping), synchronized gutter, and non-locking cursor scroll
            BoxWithConstraints(
                modifier = (if (isFullscreen) {
                    Modifier.fillMaxWidth().weight(1f)
                } else {
                    Modifier.fillMaxWidth().heightIn(min = 170.dp, max = 320.dp)
                })
                    .onSizeChanged { actualViewportHeightPx = it.height.toFloat() }
                    .drawScrollIndicators(vScroll = vScroll, hScroll = hScroll)
            ) {
                val viewportHeightPx = if (actualViewportHeightPx > 0f) {
                    actualViewportHeightPx
                } else {
                    constraints.maxHeight.toFloat().coerceAtLeast(lineHeightPx * 2f)
                }
                val viewportMinHeightDp = with(density) {
                    if (isFullscreen) constraints.maxHeight.toDp() else constraints.minHeight.toDp()
                }.coerceAtLeast(170.dp)
                val codeMinWidthDp = (maxWidth - gutterWidthDp).coerceAtLeast(160.dp)
                val codeViewportWidthPx = if (actualCodeWidthPx > 0f) {
                    actualCodeWidthPx
                } else {
                    with(density) { codeMinWidthDp.toPx() }.coerceAtLeast(100f)
                }
                val longestLineDp = with(density) { longestLinePx.toDp() } + 40.dp
                val canvasWidthDp = maxOf(codeMinWidthDp, longestLineDp)
                val contentHeightDp = 16.dp + lineHeightDp * lines.size.coerceAtLeast(1)
                val minEditorHeightDp = maxOf(viewportMinHeightDp, contentHeightDp)

                // Scroll viewport ONLY when cursorScrollSeq increments (edits, shortcuts, nav keys, error jump).
                // Never triggers on manual scroll or layout changes.
                    LaunchedEffect(scrollRequestSeq) {
                        if (scrollRequestSeq == 0) return@LaunchedEffect
                        withFrameNanos { }
                        var layout = lastTextLayout ?: return@LaunchedEffect
                        val latestText = editorState.text.toString()
                        if (layout.layoutInput.text.text != latestText) {
                            withFrameNanos { }
                            layout = lastTextLayout ?: return@LaunchedEffect
                        }
                        if (vScroll.isScrollInProgress || hScroll.isScrollInProgress) return@LaunchedEffect

                        val safeEnd = editorState.selection.end.coerceIn(0, layout.layoutInput.text.length)
                        val rect = layout.getCursorRect(safeEnd)

                        val curTop = rect.top + verticalPadPx
                        val curBottom = rect.bottom + verticalPadPx
                        val bottomPad = lineHeightPx * 1.25f
                        val topPad = lineHeightPx * 0.5f

                        val visibleTop = vScroll.value.toFloat()
                        val visibleBottom = visibleTop + viewportHeightPx
                        when {
                            curBottom + bottomPad > visibleBottom -> {
                                val target = (curBottom + bottomPad - viewportHeightPx).toInt().coerceIn(0, vScroll.maxValue)
                                if (kotlin.math.abs(target - vScroll.value) > lineHeightPx * 4f) {
                                    vScroll.scrollTo(target)
                                } else {
                                    vScroll.animateScrollTo(target)
                                }
                            }
                            curTop - topPad < visibleTop -> {
                                val target = (curTop - topPad).toInt().coerceIn(0, vScroll.maxValue)
                                if (kotlin.math.abs(target - vScroll.value) > lineHeightPx * 4f) {
                                    vScroll.scrollTo(target)
                                } else {
                                    vScroll.animateScrollTo(target)
                                }
                            }
                        }

                        val curLeft = rect.left + horizontalPadPx
                        val curRight = rect.right + horizontalPadPx
                        val hPad = with(density) { 40.dp.toPx() }
                        val visibleLeft = hScroll.value.toFloat()
                        val visibleRight = visibleLeft + codeViewportWidthPx
                        when {
                            curRight + hPad > visibleRight -> {
                                val target = (curRight + hPad - codeViewportWidthPx).toInt().coerceIn(0, hScroll.maxValue)
                                hScroll.scrollTo(target)
                            }
                            curLeft - hPad < visibleLeft -> {
                                val target = (curLeft - hPad).toInt().coerceIn(0, hScroll.maxValue)
                                hScroll.scrollTo(target)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isFullscreen) Modifier.fillMaxHeight() else Modifier)
                            .verticalScroll(vScroll)
                    ) {
                        // Fixed-width line number gutter synced lockstep with vertical scroll
                        Column(
                            modifier = Modifier
                                .width(gutterWidthDp)
                                .heightIn(min = minEditorHeightDp)
                                .background(gutterBg)
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            for (idx in lines.indices) {
                                val ln = idx + 1
                                val isErr = errorLine == ln
                                val isCur = cursorLine == ln
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(lineHeightDp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    Text(
                                        text = ln.toString(),
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFont,
                                            fontSize = (fontSp - 1f).coerceAtLeast(9f).sp,
                                            lineHeight = lineHeightSp,
                                            fontWeight = if (isErr || isCur) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                isErr -> if (syntaxError != null) MaterialTheme.colorScheme.error else warnColor
                                                isCur -> MaterialTheme.colorScheme.primary
                                                else -> gutterText
                                            },
                                            textAlign = TextAlign.End
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Horizontally scrollable code canvas (long lines never wrap)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = minEditorHeightDp)
                                .onSizeChanged { actualCodeWidthPx = it.width.toFloat() }
                                .horizontalScroll(hScroll)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(canvasWidthDp)
                                    .heightIn(min = minEditorHeightDp)
                                    .drawBehind {
                                        // Draw active cursor & error line highlights directly on canvas
                                        val errIdx = errorLine?.let { it - 1 }
                                        if (errIdx != null && errIdx in lines.indices && syntaxError != null) {
                                            drawRect(
                                                color = errorLineBg,
                                                topLeft = Offset(0f, verticalPadPx + errIdx * lineHeightPx),
                                                size = Size(size.width, lineHeightPx)
                                            )
                                        }
                                        val curIdx = (cursorLine - 1).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
                                        if (curIdx in lines.indices && !(errIdx == curIdx && syntaxError != null)) {
                                            drawRect(
                                                color = activeLineBg,
                                                topLeft = Offset(0f, verticalPadPx + curIdx * lineHeightPx),
                                                size = Size(size.width, lineHeightPx)
                                            )
                                        }
                                        // Draw 4-space indent guide lines
                                        val guideStroke = 1.dp.toPx()
                                        lines.forEachIndexed { idx, lineText ->
                                            val leadingSpaces = lineText.takeWhile { it == ' ' }.length
                                            val levels = leadingSpaces / 4
                                            if (levels > 0) {
                                                val yTop = verticalPadPx + idx * lineHeightPx
                                                val yBot = yTop + lineHeightPx
                                                for (lvl in 1..levels) {
                                                    val x = horizontalPadPx + lvl * fourSpacePx
                                                    drawLine(
                                                        color = guideColor,
                                                        start = Offset(x, yTop),
                                                        end = Offset(x, yBot),
                                                        strokeWidth = guideStroke
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                BasicTextField(
                                    state = editorState,
                                    inputTransformation = pythonInputTransform,
                                    outputTransformation = outputTransform,
                                    textStyle = monoStyle,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.None,
                                        autoCorrectEnabled = false,
                                        keyboardType = KeyboardType.Ascii,
                                        imeAction = ImeAction.None
                                    ),
                                    lineLimits = TextFieldLineLimits.MultiLine(),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    onTextLayout = { getResult -> lastTextLayout = getResult() },
                                    modifier = Modifier
                                        .width(canvasWidthDp)
                                        .heightIn(min = (minEditorHeightDp - 16.dp).coerceAtLeast(lineHeightDp))
                                        .padding(horizontal = 8.dp)
                                        .focusRequester(focusRequester)
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            val isCtrlOrCmd = event.isCtrlPressed || event.isMetaPressed
                                            when {
                                                event.key == Key.Tab && !isCtrlOrCmd && !event.isAltPressed -> {
                                                    val delta = if (event.isShiftPressed) -4 else +4
                                                    commitProgrammaticEdit(PythonEditorUtils.indentSelection(currentSnapshot(), delta))
                                                    true
                                                }
                                                isCtrlOrCmd && !event.isAltPressed && event.key == Key.Slash -> {
                                                    commitProgrammaticEdit(PythonEditorUtils.toggleLineComments(currentSnapshot()))
                                                    true
                                                }
                                                isCtrlOrCmd && !event.isAltPressed && event.key == Key.Z && event.isShiftPressed -> {
                                                    triggerRedo()
                                                    true
                                                }
                                                isCtrlOrCmd && !event.isAltPressed && event.key == Key.Z && !event.isShiftPressed -> {
                                                    triggerUndo()
                                                    true
                                                }
                                                isCtrlOrCmd && !event.isAltPressed && event.key == Key.Y -> {
                                                    triggerRedo()
                                                    true
                                                }
                                                event.key == Key.DirectionUp ||
                                                    event.key == Key.DirectionDown ||
                                                    event.key == Key.DirectionLeft ||
                                                    event.key == Key.DirectionRight ||
                                                    event.key == Key.MoveHome ||
                                                    event.key == Key.MoveEnd ||
                                                    event.key == Key.PageUp ||
                                                    event.key == Key.PageDown -> {
                                                    scrollRequestSeq++
                                                    false
                                                }
                                                else -> false
                                            }
                                        }
                                        .testTag("script_token_code_input")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = borderCol.copy(alpha = 0.6f))

                // Status bar (Syntax OK / Warning / Error Line jump + A-/A+ Font Size + Ln/Col)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(gutterBg)
                        .clickable(enabled = errorLine != null) {
                            errorLine?.let { ln ->
                                val snap = currentSnapshot()
                                val off = PythonEditorUtils.lineStartOffset(snap.text, ln)
                                commitProgrammaticEdit(snap.copy(selection = TextRange(off)))
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    when {
                        syntaxError != null -> {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = "Syntax error",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = syntaxError,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        activeWarning != null -> {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = "Syntax warning",
                                modifier = Modifier.size(13.dp),
                                tint = warnColor
                            )
                            Text(
                                text = activeWarning,
                                fontSize = 10.sp,
                                color = warnColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        else -> {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = "Syntax OK",
                                modifier = Modifier.size(13.dp),
                                tint = if (isDark) Color(0xFF7EE787) else Color(0xFF2E7D32)
                            )
                            Text(
                                text = "Syntax OK",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isDark) Color(0xFF7EE787) else Color(0xFF2E7D32),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                // Font size A- / A+ customization
                Text(
                    text = "A-",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (fontSp > 10f) MaterialTheme.colorScheme.primary else gutterText.copy(alpha = 0.4f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = "Decrease editor font size" }
                        .clickable(enabled = fontSp > 10f) { onFontSpChange((fontSp - 1f).coerceAtLeast(10f)) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("py_font_dec")
                )
                Text(
                    text = "A+",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (fontSp < 16f) MaterialTheme.colorScheme.primary else gutterText.copy(alpha = 0.4f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .semantics { contentDescription = "Increase editor font size" }
                        .clickable(enabled = fontSp < 16f) { onFontSpChange((fontSp + 1f).coerceAtMost(16f)) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("py_font_inc")
                )

                Spacer(Modifier.width(2.dp))
                Text(
                    text = "Ln $cursorLine:$cursorCol · 4sp",
                    fontSize = 9.5.sp,
                    fontFamily = JetBrainsMonoFont,
                    color = gutterText
                )
            }
        }
    }
}

@Composable
private fun EditorIconKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = contentDesc }
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 5.dp)
                .size(14.dp)
        )
    }
}

@Composable
private fun EditorKeyChip(
    label: String,
    contentDesc: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .semantics { contentDescription = contentDesc }
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFont,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}
