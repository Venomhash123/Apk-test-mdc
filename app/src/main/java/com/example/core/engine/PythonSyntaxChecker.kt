package com.example.core.engine

/**
 * Offline Python syntax & semantic diagnostic checker for the Python Token Editor.
 *
 * Uses the real PyLexer + PyParser AST as primary validator (zero false positives) and
 * falls back to multi-diagnostic lexical/structural checks when parsing fails so every
 * syntax error is reported with exact line and column.
 */
object PythonSyntaxChecker {

    enum class Severity { ERROR, WARNING }

    data class Diagnostic(
        val line: Int,
        val column: Int,
        val severity: Severity,
        val message: String,
        val hint: String = ""
    )

    private val PYTHON_KEYWORDS = setOf(
        "False", "None", "True", "and", "as", "assert", "async", "await",
        "break", "class", "continue", "def", "del", "elif", "else", "except",
        "finally", "for", "from", "global", "if", "import", "in", "is",
        "lambda", "nonlocal", "not", "or", "pass", "raise", "return", "try",
        "while", "with", "yield"
    )

    private val BUILTIN_NAMES = setOf(
        "len", "str", "int", "float", "bool", "list", "dict", "set", "tuple",
        "sum", "min", "max", "abs", "round", "sorted", "reversed", "enumerate",
        "zip", "range", "any", "all", "map", "filter", "isinstance", "type",
        "print", "format", "repr", "ascii", "ord", "chr", "bin", "oct", "hex",
        "callable", "id", "pow", "divmod", "frozenset",
        "True", "False", "None",
        // Built-in Exception types
        "Exception", "BaseException", "ValueError", "TypeError", "KeyError",
        "IndexError", "ZeroDivisionError", "AssertionError", "RuntimeError",
        "NameError", "AttributeError", "RecursionError", "SyntaxError",
        // App helper builtins exposed in PythonMiniScriptEngine
        "re_find", "re_sub", "re_match", "hhmm_to_min", "min_to_hhmm", "time_diff",
        "hhmm", "minutes", "fmt_dur", "dot_fmt", "safe_int", "safe_float",
        "join_non_empty", "unique", "contains", "to_dict"
    )

    private val BLOCK_KEYWORDS = setOf(
        "if", "elif", "else", "for", "while", "def", "try", "except", "finally", "with", "class"
    )

    private data class OpenBracket(val char: Char, val line: Int, val col: Int)
    private data class BlockEntry(val keyword: String, val indent: Int, val line: Int)

    fun check(
        code: String,
        selectedSources: List<String> = emptyList(),
        params: List<String> = emptyList()
    ): List<Diagnostic> {
        if (code.isBlank()) {
            return listOf(
                Diagnostic(1, 1, Severity.ERROR, "Code empty hai — kam se kam ek expression ya `return ...` likhein.")
            )
        }

        val diags = ArrayList<Diagnostic>()
        val lines = code.replace("\r\n", "\n").replace("\r", "\n").replace('\u00A0', ' ').split("\n")

        // 1. Parse with the real PyLexer + PyParser AST (exact same engine that executes scripts!)
        var parsedAst: List<PyStmt>? = null
        var parserError: String? = null
        var parserErrLine = 0
        var parserErrCol = 1
        try {
            val tokens = PyLexer(code).tokenize()
            parsedAst = PyParser(tokens).parseProgram()
        } catch (e: ScriptError) {
            parserError = e.message ?: "Syntax error"
            parserErrLine = e.line
            parserErrCol = if (e.col > 0) e.col else 1
        } catch (e: Exception) {
            parserError = e.message ?: "Syntax error"
        }

        if (parsedAst != null) {
            checkAstSemantics(parsedAst, lines, selectedSources, params, diags)
            return diags.sortedWith(compareBy<Diagnostic>({ if (it.severity == Severity.ERROR) 0 else 1 }, { it.line }, { it.column }))
        }

        // 2. When parser fails, run multi-diagnostic lexical + structural checks so ALL errors surface together
        checkQuotesBracketsAndLiterals(lines, diags)
        val assignedNames = HashSet<String>()
        checkStructureAndRules(lines, diags, assignedNames)
        checkDuplicateDictKeys(lines, diags)

        if (parserError != null) {
            val (fallbackLine, pMsg) = extractLineAndMessage(parserError)
            val pLine = if (parserErrLine > 0) parserErrLine else fallbackLine
            val alreadyNear = diags.any { it.severity == Severity.ERROR && (it.line == pLine || pLine == 0) }
            if (!alreadyNear) {
                diags.add(
                    Diagnostic(
                        line = if (pLine > 0) pLine else 1,
                        column = parserErrCol,
                        severity = Severity.ERROR,
                        message = pMsg
                    )
                )
            }
        }

        return diags.sortedWith(compareBy<Diagnostic>({ if (it.severity == Severity.ERROR) 0 else 1 }, { it.line }, { it.column }))
    }

    fun firstErrorMessage(
        code: String,
        selectedSources: List<String> = emptyList(),
        params: List<String> = emptyList()
    ): String? {
        val err = check(code, selectedSources, params).firstOrNull { it.severity == Severity.ERROR }
        return err?.let { "Line ${it.line}: ${it.message}" }
    }

    private data class FCheckFrame(
        var inFormatSpec: Boolean = false,
        var bracketDepth: Int = 0,
        var dictBraceDepth: Int = 0
    )

    private fun checkQuotesBracketsAndLiterals(lines: List<String>, diags: MutableList<Diagnostic>) {
        val stack = ArrayDeque<OpenBracket>()
        var inTriple: Char? = null
        var isTripleFString = false
        var isTripleRaw = false
        val tripleFStack = ArrayDeque<FCheckFrame>()
        var tripleInnerQuote: Char? = null
        var tripleInnerTriple = false
        var tripleInnerComment = false
        var tripleExprStartLine = 1
        var tripleExprStartCol = 1
        var tripleExprHasContent = false
        var tripleStartLine = 1
        var tripleStartCol = 1

        for ((idx, line) in lines.withIndex()) {
            val lineNo = idx + 1
            tripleInnerComment = false
            var i = 0
            val n = line.length
            var inSingleLineQuote: Char? = null
            var isFString = false
            var isRawString = false
            val singleFStack = ArrayDeque<FCheckFrame>()
            var fInnerQuote: Char? = null
            var fExprStartCol = 1
            var fExprHasContent = false
            var quoteStartCol = 1

            while (i < n) {
                val c = line[i]

                // Inside triple-quoted string (including multiline f"""...""" / f'''...''')
                if (inTriple != null) {
                    if (isTripleFString && tripleFStack.isNotEmpty()) {
                        val top = tripleFStack.last()
                        if (top.inFormatSpec) {
                            when (c) {
                                '{' -> tripleFStack.addLast(FCheckFrame())
                                '}' -> tripleFStack.removeLast()
                            }
                            i++; continue
                        }
                        if (tripleInnerComment) { i++; continue }
                        if (tripleInnerQuote != null) {
                            if (c == '\\' && i + 1 < n) { i += 2; continue }
                            if (tripleInnerTriple && i + 2 < n && c == tripleInnerQuote && line[i + 1] == tripleInnerQuote && line[i + 2] == tripleInnerQuote) {
                                tripleInnerQuote = null; tripleInnerTriple = false; i += 3; continue
                            }
                            if (!tripleInnerTriple && c == tripleInnerQuote) {
                                tripleInnerQuote = null; i++; continue
                            }
                            i++; continue
                        }
                        if (c == '#') {
                            tripleInnerComment = true
                            i++; continue
                        }
                        if (c == '\'' || c == '"') {
                            tripleExprHasContent = true
                            if (i + 2 < n && line[i + 1] == c && line[i + 2] == c) {
                                tripleInnerQuote = c; tripleInnerTriple = true; i += 3
                            } else {
                                tripleInnerQuote = c; tripleInnerTriple = false; i++
                            }
                            continue
                        }
                        when (c) {
                            '(', '[' -> { top.bracketDepth++; tripleExprHasContent = true }
                            ')', ']' -> { if (top.bracketDepth > 0) top.bracketDepth--; tripleExprHasContent = true }
                            '{' -> { top.dictBraceDepth++; tripleExprHasContent = true }
                            '}' -> {
                                if (top.dictBraceDepth > 0) {
                                    top.dictBraceDepth--
                                    tripleExprHasContent = true
                                } else {
                                    tripleFStack.removeLast()
                                    if (tripleFStack.isEmpty() && !tripleExprHasContent) {
                                        diags.add(
                                            Diagnostic(
                                                tripleExprStartLine, tripleExprStartCol, Severity.ERROR,
                                                "f-string me empty expression '{}' allowed nahi hai."
                                            )
                                        )
                                    }
                                }
                            }
                            ':' -> {
                                if (top.bracketDepth == 0 && top.dictBraceDepth == 0 &&
                                    !(i + 1 < n && line[i + 1] == '=')
                                ) {
                                    top.inFormatSpec = true
                                } else {
                                    tripleExprHasContent = true
                                }
                            }
                            else -> if (!c.isWhitespace()) tripleExprHasContent = true
                        }
                        i++; continue
                    }

                    if (!isTripleRaw && c == '\\' && i + 1 < n) {
                        i += 2
                        continue
                    }
                    if (isTripleRaw && c == '\\' && i + 1 < n && (line[i + 1] == inTriple || line[i + 1] == '\\')) {
                        i += 2
                        continue
                    }
                    if (c == inTriple && i + 2 < n && line[i + 1] == inTriple && line[i + 2] == inTriple) {
                        inTriple = null
                        isTripleFString = false
                        isTripleRaw = false
                        tripleFStack.clear()
                        i += 3
                        continue
                    }
                    if (isTripleFString) {
                        if (c == '{') {
                            if (i + 1 < n && line[i + 1] == '{') { i += 2; continue }
                            tripleFStack.addLast(FCheckFrame())
                            tripleExprStartLine = lineNo
                            tripleExprStartCol = i + 1
                            tripleExprHasContent = false
                            i++; continue
                        }
                        if (c == '}') {
                            if (i + 1 < n && line[i + 1] == '}') { i += 2; continue }
                            diags.add(
                                Diagnostic(
                                    lineNo, i + 1, Severity.ERROR,
                                    "f-string me single '}' allowed nahi hai (literal ke liye '}}' likhein)."
                                )
                            )
                            i++; continue
                        }
                    }
                    i++
                    continue
                }

                // Inside single-line string (including f"...", rf"...", fr"...")
                if (inSingleLineQuote != null) {
                    if (isFString && singleFStack.isNotEmpty()) {
                        val top = singleFStack.last()
                        if (top.inFormatSpec) {
                            when {
                                c == inSingleLineQuote -> break
                                c == '{' -> singleFStack.addLast(FCheckFrame())
                                c == '}' -> singleFStack.removeLast()
                            }
                            i++; continue
                        }
                        if (fInnerQuote != null) {
                            if (c == '\\' && i + 1 < n) { i += 2; continue }
                            if (c == fInnerQuote) { fInnerQuote = null }
                            i++; continue
                        }
                        if (c == '#') {
                            // Comment inside single-line f-string expr leaves string unclosed
                            break
                        }
                        if (c == '\'' || c == '"') {
                            fExprHasContent = true
                            fInnerQuote = c
                            i++; continue
                        }
                        when (c) {
                            '(', '[' -> { top.bracketDepth++; fExprHasContent = true }
                            ')', ']' -> { if (top.bracketDepth > 0) top.bracketDepth--; fExprHasContent = true }
                            '{' -> { top.dictBraceDepth++; fExprHasContent = true }
                            '}' -> {
                                if (top.dictBraceDepth > 0) {
                                    top.dictBraceDepth--
                                    fExprHasContent = true
                                } else {
                                    singleFStack.removeLast()
                                    if (singleFStack.isEmpty() && !fExprHasContent) {
                                        diags.add(
                                            Diagnostic(
                                                lineNo, fExprStartCol, Severity.ERROR,
                                                "f-string me empty expression '{}' allowed nahi hai."
                                            )
                                        )
                                    }
                                }
                            }
                            ':' -> {
                                if (top.bracketDepth == 0 && top.dictBraceDepth == 0 &&
                                    !(i + 1 < n && line[i + 1] == '=')
                                ) {
                                    top.inFormatSpec = true
                                } else {
                                    fExprHasContent = true
                                }
                            }
                            else -> if (!c.isWhitespace()) fExprHasContent = true
                        }
                        i++; continue
                    }

                    if (!isRawString && c == '\\' && i + 1 < n) {
                        i += 2
                        continue
                    }
                    if (isRawString && c == '\\' && i + 1 < n && (line[i + 1] == inSingleLineQuote || line[i + 1] == '\\')) {
                        i += 2
                        continue
                    }
                    if (isFString) {
                        if (c == '{') {
                            if (i + 1 < n && line[i + 1] == '{') { i += 2; continue }
                            singleFStack.addLast(FCheckFrame())
                            fExprStartCol = i + 1
                            fExprHasContent = false
                            i++; continue
                        }
                        if (c == '}') {
                            if (i + 1 < n && line[i + 1] == '}') { i += 2; continue }
                            diags.add(
                                Diagnostic(
                                    lineNo, i + 1, Severity.ERROR,
                                    "f-string me single '}' allowed nahi hai (literal ke liye '}}' likhein)."
                                )
                            )
                            i++; continue
                        }
                    }
                    if (c == inSingleLineQuote) {
                        inSingleLineQuote = null
                        isFString = false
                        isRawString = false
                    }
                    i++
                    continue
                }

                // Comment starts
                if (c == '#') break

                // Check string prefix (f, r, b, u, rf, fr, rb, br)
                var pendingF = false
                var pendingR = false
                var prefixAdvance = 0
                if (i == 0 || (!line[i - 1].isLetterOrDigit() && line[i - 1] != '_')) {
                    if (i + 2 < n && (line[i + 2] == '\'' || line[i + 2] == '"')) {
                        val p2 = "${c.lowercaseChar()}${line[i + 1].lowercaseChar()}"
                        if (p2 in setOf("rf", "fr", "rb", "br")) {
                            pendingF = p2.contains('f')
                            pendingR = p2.contains('r')
                            prefixAdvance = 2
                        }
                    }
                    if (prefixAdvance == 0 && c.lowercaseChar() in setOf('f', 'r', 'b', 'u') &&
                        i + 1 < n && (line[i + 1] == '\'' || line[i + 1] == '"')
                    ) {
                        pendingF = (c == 'f' || c == 'F')
                        pendingR = (c == 'r' || c == 'R')
                        prefixAdvance = 1
                    }
                }
                if (prefixAdvance > 0) {
                    isFString = pendingF
                    isRawString = pendingR
                    i += prefixAdvance
                    continue
                }

                // Start of triple or single-line string
                if (c == '\'' || c == '"') {
                    if (i + 2 < n && line[i + 1] == c && line[i + 2] == c) {
                        inTriple = c
                        isTripleFString = isFString
                        isTripleRaw = isRawString
                        tripleFStack.clear()
                        tripleInnerQuote = null
                        tripleInnerTriple = false
                        tripleStartLine = lineNo
                        tripleStartCol = i + 1
                        isFString = false
                        isRawString = false
                        i += 3
                        continue
                    } else {
                        inSingleLineQuote = c
                        singleFStack.clear()
                        fInnerQuote = null
                        quoteStartCol = i + 1
                        i++
                        continue
                    }
                }

                // Brackets
                when (c) {
                    '(', '[', '{' -> stack.addLast(OpenBracket(c, lineNo, i + 1))
                    ')', ']', '}' -> {
                        val expected = when (c) { ')' -> '('; ']' -> '['; else -> '{' }
                        if (stack.isEmpty()) {
                            diags.add(
                                Diagnostic(
                                    lineNo, i + 1, Severity.ERROR,
                                    "Extra closing '$c' — iska opening '$expected' nahi mila."
                                )
                            )
                        } else {
                            val top = stack.last()
                            if (top.char != expected) {
                                diags.add(
                                    Diagnostic(
                                        lineNo, i + 1, Severity.ERROR,
                                        "Bracket mismatch: '${top.char}' (line ${top.line}) ko '$c' se band nahi kar sakte."
                                    )
                                )
                            } else {
                                stack.removeLast()
                            }
                        }
                    }
                }

                // Numeric literal validation (1_000, .5, 1e-3, 0xFF, 0o77, 0b1010)
                if (c.isDigit() && (i == 0 || (!line[i - 1].isLetterOrDigit() && line[i - 1] != '_'))) {
                    val start = i
                    var dots = 0
                    while (i < n && (line[i].isLetterOrDigit() || line[i] == '.' || line[i] == '_')) {
                        if (line[i] == '.') dots++
                        i++
                    }
                    val token = line.substring(start, i)
                    val trimmedNum = token.trimEnd('.')
                    if (dots > 1) {
                        diags.add(
                            Diagnostic(
                                lineNo, start + 1, Severity.ERROR,
                                "Invalid number literal '$token' — ek se zyada decimal point '.' nahi ho sakta."
                            )
                        )
                    } else if (token.contains("__") || token.endsWith("_")) {
                        diags.add(
                            Diagnostic(
                                lineNo, start + 1, Severity.ERROR,
                                "Invalid underscore placement in number '$token'."
                            )
                        )
                    } else {
                        val afterDigits = trimmedNum.dropWhile { it.isDigit() || it == '.' || it == '_' }
                        val isHexBinOct = trimmedNum.startsWith("0x", true) ||
                            trimmedNum.startsWith("0b", true) ||
                            trimmedNum.startsWith("0o", true)
                        if (!isHexBinOct && afterDigits.isNotEmpty() && !afterDigits.startsWith("e", true) && !afterDigits.startsWith("j", true)) {
                            diags.add(
                                Diagnostic(
                                    lineNo, start + 1, Severity.ERROR,
                                    "Invalid number/identifier '$token' — variable name digit se start nahi ho sakta."
                                )
                            )
                        }
                    }
                    continue
                }

                i++
            }

            if (inSingleLineQuote != null) {
                val escapedEndLine = !isRawString && line.trimEnd().endsWith("\\") && singleFStack.isEmpty()
                if (!escapedEndLine) {
                    if (isFString && singleFStack.isNotEmpty()) {
                        diags.add(
                            Diagnostic(
                                lineNo, fExprStartCol, Severity.ERROR,
                                "f-string me '{' band nahi hua (missing '}').",
                                "Jaise: f\"{name}\""
                            )
                        )
                    }
                    diags.add(
                        Diagnostic(
                            lineNo, quoteStartCol, Severity.ERROR,
                            "Unclosed string literal ($inSingleLineQuote) line $lineNo par."
                        )
                    )
                }
            }
        }

        if (inTriple != null) {
            if (isTripleFString && tripleFStack.isNotEmpty()) {
                diags.add(
                    Diagnostic(
                        tripleExprStartLine, tripleExprStartCol, Severity.ERROR,
                        "f-string me '{' band nahi hua (missing '}').",
                        "Jaise: f\"\"\"{name}\"\"\""
                    )
                )
            }
            diags.add(
                Diagnostic(
                    tripleStartLine, tripleStartCol, Severity.ERROR,
                    "Triple-quoted string ($inTriple$inTriple$inTriple) band nahi hua."
                )
            )
        }

        for (open in stack) {
            val close = when (open.char) { '(' -> ')'; '[' -> ']'; else -> '}' }
            diags.add(
                Diagnostic(
                    open.line, open.col, Severity.ERROR,
                    "Opening '${open.char}' band nahi hua (missing '$close')."
                )
            )
        }
    }

    private fun checkStructureAndRules(
        lines: List<String>,
        diags: MutableList<Diagnostic>,
        assignedNames: MutableSet<String>
    ) {
        val indentStack = ArrayDeque<Int>()
        indentStack.addLast(0)
        val blockStack = ArrayDeque<BlockEntry>()
        val loopIndents = ArrayDeque<Int>()
        var expectIndentAfterLine: Pair<Int, String>? = null
        var seenTabs = false
        var seenSpaces = false
        var parenDepth = 0
        var inLineContinuation = false
        var inTriple: Char? = null

        for ((idx, rawLine) in lines.withIndex()) {
            val lineNo = idx + 1
            if (inTriple != null) {
                inTriple = advanceTripleState(rawLine, inTriple)
                continue
            }
            val nextTriple = advanceTripleState(rawLine, null)
            val strippedCode = stripInlineComment(rawLine)
            val trimmed = strippedCode.trim()
            val prevContinued = inLineContinuation
            inLineContinuation = strippedCode.trimEnd().endsWith("\\")

            if (trimmed.isEmpty()) {
                inTriple = nextTriple
                continue
            }

            val leadingWs = rawLine.takeWhile { it == ' ' || it == '\t' }
            if (leadingWs.contains('\t')) seenTabs = true
            if (leadingWs.contains(' ')) seenSpaces = true
            val indent = leadingWs.sumOf { if (it == '\t') 4 else 1 }

            if (parenDepth == 0 && !prevContinued) {
                if (leadingWs.contains('\t') && leadingWs.contains(' ')) {
                    diags.add(
                        Diagnostic(
                            lineNo, 1, Severity.ERROR,
                            "Tab aur Space mixed indentation allowed nahi hai.",
                            "Sirf 4 spaces use karein."
                        )
                    )
                }

                if (expectIndentAfterLine != null) {
                    val (hdrLine, hdrKw) = expectIndentAfterLine
                    if (indent <= indentStack.last()) {
                        diags.add(
                            Diagnostic(
                                hdrLine, 1, Severity.ERROR,
                                "'$hdrKw:' block ke baad indented body (kam se kam `pass` ya code) zaroori hai."
                            )
                        )
                    } else {
                        indentStack.addLast(indent)
                    }
                    expectIndentAfterLine = null
                } else {
                    val topIndent = indentStack.last()
                    if (indent > topIndent) {
                        diags.add(
                            Diagnostic(
                                lineNo, 1, Severity.ERROR,
                                if (lineNo == 1 || (indentStack.size == 1 && blockStack.isEmpty())) {
                                    "Shuru ki line me extra space/indent nahi hona chahiye."
                                } else {
                                    "Unexpected indentation (line $lineNo) — pichhli line ':' par khatam nahi hui thi."
                                }
                            )
                        )
                    } else if (indent < topIndent) {
                        while (indentStack.size > 1 && indentStack.last() > indent) {
                            indentStack.removeLast()
                        }
                        if (indentStack.last() != indent) {
                            diags.add(
                                Diagnostic(
                                    lineNo, 1, Severity.ERROR,
                                    "Dedent level mismatch — kisi outer block ke indentation se match nahi karta."
                                )
                            )
                        }
                        while (loopIndents.isNotEmpty() && loopIndents.last() >= indent) {
                            loopIndents.removeLast()
                        }
                    }
                }

                while (blockStack.isNotEmpty() && blockStack.last().indent > indent) {
                    blockStack.removeLast()
                }
            }

            if (parenDepth == 0 && !prevContinued) {
                val firstWord = trimmed.takeWhile { it.isLetterOrDigit() || it == '_' }

                if (firstWord == "import" || firstWord == "from") {
                    diags.add(
                        Diagnostic(
                            lineNo, 1, Severity.WARNING,
                            "Offline Python Token runner me external `import` supported nahi hai.",
                            "Built-in functions (`sum`, `len`, `round`, `fmt_dur`, etc.) seedhe use karein."
                        )
                    )
                }

                if (firstWord == "break" || firstWord == "continue") {
                    if (loopIndents.isEmpty()) {
                        diags.add(
                            Diagnostic(
                                lineNo, 1, Severity.ERROR,
                                "'$firstWord' sirf `for` ya `while` loop ke andar hi use ho sakta hai."
                            )
                        )
                    }
                }

                if (firstWord in BLOCK_KEYWORDS &&
                    (trimmed.length == firstWord.length || !trimmed[firstWord.length].isLetterOrDigit())
                ) {
                    if (firstWord == "elif" || firstWord == "else") {
                        val hasMatching = blockStack.any {
                            it.indent == indent && it.keyword in setOf("if", "elif", "for", "while", "try", "except")
                        }
                        if (!hasMatching) {
                            diags.add(
                                Diagnostic(
                                    lineNo, 1, Severity.ERROR,
                                    "'$firstWord' se pehle matching `if`/`for`/`while`/`try` block nahi mila."
                                )
                            )
                        }
                    }
                    if (firstWord == "except" || firstWord == "finally") {
                        val hasTry = blockStack.any {
                            it.indent == indent && it.keyword in setOf("try", "except")
                        }
                        if (!hasTry) {
                            diags.add(
                                Diagnostic(
                                    lineNo, 1, Severity.ERROR,
                                    "'$firstWord' se pehle matching `try` block nahi mila."
                                )
                            )
                        }
                    }

                    val colonPos = findTopLevelColon(trimmed)
                    if (colonPos == -1) {
                        diags.add(
                            Diagnostic(
                                lineNo, trimmed.length, Severity.ERROR,
                                "'$firstWord' statement ke end me colon ':' missing hai."
                            )
                        )
                    } else {
                        val headerBeforeColon = trimmed.substring(0, colonPos).trim()
                        val inlineSuite = trimmed.substring(colonPos + 1).trim()

                        if (firstWord in setOf("if", "elif", "while")) {
                            val cond = headerBeforeColon.removePrefix(firstWord).trim()
                            if (hasSingleEquals(cond)) {
                                diags.add(
                                    Diagnostic(
                                        lineNo, 1, Severity.ERROR,
                                        "'$firstWord' condition me '=' nahi '==' use karein.",
                                        "Jaise: if x == \"TR\":"
                                    )
                                )
                            }
                        }

                        if (firstWord == "def") {
                            checkDefHeader(headerBeforeColon, lineNo, diags, assignedNames)
                        }

                        if (firstWord == "for") {
                            val forMatch = Regex("^for\\s+(.+?)\\s+in\\s+").find(headerBeforeColon)
                            if (forMatch == null) {
                                diags.add(
                                    Diagnostic(
                                        lineNo, 1, Severity.ERROR,
                                        "`for` loop syntax galat hai — `for item in items:` format use karein."
                                    )
                                )
                            } else {
                                forMatch.groupValues[1].split(",").forEach { v ->
                                    val clean = v.trim().trim('(', ')', '[', ']').removePrefix("*")
                                    if (clean.isNotEmpty() && clean.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
                                        assignedNames.add(clean)
                                    }
                                }
                            }
                        }

                        if (inlineSuite.isEmpty()) {
                            expectIndentAfterLine = lineNo to firstWord
                            blockStack.addLast(BlockEntry(firstWord, indent, lineNo))
                            if (firstWord == "for" || firstWord == "while") {
                                loopIndents.addLast(indent)
                            }
                        }
                    }
                } else {
                    checkAssignment(trimmed, lineNo, diags, assignedNames)
                }
            }

            parenDepth = (parenDepth + bracketDelta(strippedCode)).coerceAtLeast(0)
            inTriple = nextTriple
        }

        if (expectIndentAfterLine != null) {
            diags.add(
                Diagnostic(
                    expectIndentAfterLine.first, 1, Severity.ERROR,
                    "'${expectIndentAfterLine.second}:' block ke end me body missing hai."
                )
            )
        }

        if (seenTabs && seenSpaces) {
            diags.add(
                Diagnostic(
                    1, 1, Severity.WARNING,
                    "Poore script me tabs aur spaces mix hain — uniform 4 spaces use karna best hai."
                )
            )
        }
    }

    private fun checkDefHeader(
        header: String,
        lineNo: Int,
        diags: MutableList<Diagnostic>,
        assignedNames: MutableSet<String>
    ) {
        val m = Regex("^def\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\((.*)\\)\\s*$").find(header)
        if (m == null) {
            diags.add(
                Diagnostic(
                    lineNo, 1, Severity.ERROR,
                    "`def` function syntax galat hai — `def name(arg1, arg2):` format use karein."
                )
            )
            return
        }
        val fnName = m.groupValues[1]
        if (fnName in PYTHON_KEYWORDS) {
            diags.add(Diagnostic(lineNo, 5, Severity.ERROR, "'$fnName' Python keyword hai, function name nahi ho sakta."))
        } else {
            assignedNames.add(fnName)
        }
        val paramsRaw = m.groupValues[2].trim()
        if (paramsRaw.isEmpty()) return
        val seen = HashSet<String>()
        var seenDefault = false
        var kwOnly = false
        for (p in paramsRaw.split(",")) {
            val part = p.trim()
            if (part.isEmpty()) continue
            if (part == "*") { kwOnly = true; continue }
            val hasDefault = part.contains("=")
            val name = part.substringBefore("=").trim().removePrefix("*").removePrefix("*")
            if (!name.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
                diags.add(Diagnostic(lineNo, 1, Severity.ERROR, "Invalid parameter name '$name' in `def $fnName`."))
                continue
            }
            if (name in PYTHON_KEYWORDS) {
                diags.add(Diagnostic(lineNo, 1, Severity.ERROR, "Keyword '$name' parameter name nahi ho sakta."))
            }
            if (!seen.add(name)) {
                diags.add(Diagnostic(lineNo, 1, Severity.ERROR, "Duplicate parameter '$name' in `def $fnName`."))
            } else {
                assignedNames.add(name)
            }
            if (part.startsWith("*")) {
                kwOnly = true
            } else if (!kwOnly) {
                if (hasDefault) seenDefault = true
                else if (seenDefault) {
                    diags.add(
                        Diagnostic(
                            lineNo, 1, Severity.ERROR,
                            "Non-default parameter '$name' default parameter ke baad nahi aa sakta."
                        )
                    )
                }
            }
        }
    }

    private fun checkAssignment(
        trimmed: String,
        lineNo: Int,
        diags: MutableList<Diagnostic>,
        assignedNames: MutableSet<String>
    ) {
        val eqIdx = findTopLevelSingleEquals(trimmed)
        if (eqIdx <= 0) return
        val lhs = trimmed.substring(0, eqIdx).trim()
        if (lhs.isEmpty()) return
        if (lhs.startsWith("\"") || lhs.startsWith("'") || lhs.all { it.isDigit() || it == '.' }) {
            diags.add(
                Diagnostic(
                    lineNo, 1, Severity.ERROR,
                    "Literal '$lhs' ko value assign nahi kar sakte."
                )
            )
            return
        }
        if (lhs in PYTHON_KEYWORDS) {
            diags.add(
                Diagnostic(
                    lineNo, 1, Severity.ERROR,
                    "Python keyword '$lhs' ko variable ke roop me assign nahi kar sakte."
                )
            )
            return
        }
        if (lhs.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
            assignedNames.add(lhs)
        }
    }

    private fun checkDuplicateDictKeys(lines: List<String>, diags: MutableList<Diagnostic>) {
        val keyRegex = Regex("(['\"])([^'\"]+)\\1\\s*:")
        var inTriple: Char? = null
        for ((idx, line) in lines.withIndex()) {
            if (inTriple != null) {
                inTriple = advanceTripleState(line, inTriple)
                continue
            }
            val nextTriple = advanceTripleState(line, null)
            if (nextTriple != null) {
                inTriple = nextTriple
                continue
            }
            val code = stripInlineComment(line)
            if (!code.contains("{") || !code.contains(":")) continue
            val seen = HashSet<String>()
            for (m in keyRegex.findAll(code)) {
                val key = m.groupValues[2]
                if (!seen.add(key)) {
                    diags.add(
                        Diagnostic(
                            idx + 1, m.range.first + 1, Severity.WARNING,
                            "Dictionary me duplicate key '$key' mila."
                        )
                    )
                }
            }
        }
    }

    private fun advanceTripleState(line: String, currentTriple: Char?): Char? {
        var triple = currentTriple
        var singleQ: Char? = null
        var i = 0
        val n = line.length
        while (i < n) {
            val c = line[i]
            if (triple != null) {
                if (c == '\\' && i + 1 < n) { i += 2; continue }
                if (i + 2 < n && c == triple && line[i + 1] == triple && line[i + 2] == triple) {
                    triple = null
                    i += 3
                    continue
                }
                i++; continue
            }
            if (singleQ != null) {
                if (c == '\\' && i + 1 < n) { i += 2; continue }
                if (c == singleQ) singleQ = null
                i++; continue
            }
            if (c == '#') return null
            if (c == '\'' || c == '"') {
                if (i + 2 < n && line[i + 1] == c && line[i + 2] == c) {
                    triple = c
                    i += 3
                } else {
                    singleQ = c
                    i++
                }
                continue
            }
            i++
        }
        return triple
    }

    private fun checkAstSemantics(
        stmts: List<PyStmt>,
        lines: List<String>,
        selectedSources: List<String>,
        params: List<String>,
        diags: MutableList<Diagnostic>
    ) {
        val rootScope = HashSet<String>()
        rootScope.addAll(BUILTIN_NAMES)
        rootScope.addAll(PYTHON_KEYWORDS)
        params.forEach { if (it.isNotBlank()) rootScope.add(it.trim()) }
        val hasSourceFilter = selectedSources.isNotEmpty() || params.isNotEmpty()
        selectedSources.forEach { s ->
            val clean = s.trim()
            if (clean.isNotEmpty()) {
                rootScope.add(clean)
                rootScope.add(clean.lowercase())
            }
        }

        stmts.forEach { st ->
            if (st is PyStmt.DefStmt) rootScope.add(st.name)
        }

        val reportedUndefined = HashSet<String>()
        val reportedConditional = HashSet<String>()
        val conditionalAssigned = HashMap<String, Int>()
        val sourceNames = setOf("register", "report33", "events", "feeders", "tabs", "tokens", "remarks", "meta")

        val nonSetMethods = setOf(
            "replace", "strip", "lstrip", "rstrip", "split", "rsplit", "splitlines",
            "upper", "lower", "casefold", "title", "capitalize", "swapcase",
            "find", "rfind", "index", "rindex", "startswith", "endswith",
            "removeprefix", "removesuffix", "zfill", "join", "format",
            "partition", "rpartition", "count",
            "isdigit", "isdecimal", "isalpha", "isalnum", "isspace", "islower", "isupper", "isnumeric", "istitle",
            "append", "extend", "insert", "reverse", "sort",
            "get", "setdefault", "keys", "values", "items", "popitem", "fromkeys"
        )

        fun findColumnOnLine(lineNo: Int, token: String): Int {
            val raw = lines.getOrNull(lineNo - 1) ?: return 1
            val idx = Regex("(?<!\\.)\\b${Regex.escape(token)}\\b").find(stripInlineComment(raw))?.range?.first
            return if (idx != null) idx + 1 else 1
        }

        fun findBraceColumnOnLine(lineNo: Int): Int {
            val raw = lines.getOrNull(lineNo - 1) ?: return 1
            val idx = stripInlineComment(raw).indexOf('{')
            return if (idx >= 0) idx + 1 else 1
        }

        fun warnUndefined(name: String, lineNo: Int) {
            val condLine = conditionalAssigned[name]
            if (condLine != null) {
                if (reportedConditional.add(name)) {
                    diags.add(
                        Diagnostic(
                            line = lineNo,
                            column = findColumnOnLine(lineNo, name),
                            severity = Severity.WARNING,
                            message = "Variable '$name' sirf 'if' block (line $condLine) me define hua hai — condition false hone par 'defined nahi hai' error aayega.",
                            hint = "Pehle default value set karein (jaise: $name = \"\") ya 'else:' branch me '$name' define karein."
                        )
                    )
                }
                return
            }
            if (hasSourceFilter && reportedUndefined.add(name)) {
                val col = findColumnOnLine(lineNo, name)
                val hint = if (name.lowercase() in sourceNames) {
                    "Data Sources tab me '$name' select karein."
                } else {
                    "Data Sources tab me check karein ya variable define karein."
                }
                diags.add(
                    Diagnostic(
                        line = lineNo,
                        column = col,
                        severity = Severity.WARNING,
                        message = "Name '$name' selected sources ya params me nahi mila.",
                        hint = hint
                    )
                )
            }
        }

        fun collectTargetNames(t: PyTarget, out: MutableSet<String>) {
            when (t) {
                is PyTarget.Var -> out.add(t.name)
                is PyTarget.TupleTarget -> t.targets.forEach { collectTargetNames(it, out) }
                is PyTarget.Index, is PyTarget.Slice -> Unit
            }
        }

        fun walkTargetSubExprs(t: PyTarget, scope: Set<String>, lineNo: Int, walkExprFn: (PyExpr, Set<String>, Int) -> Unit) {
            when (t) {
                is PyTarget.Var -> Unit
                is PyTarget.Index -> {
                    walkExprFn(t.obj, scope, lineNo)
                    walkExprFn(t.index, scope, lineNo)
                }
                is PyTarget.Slice -> {
                    walkExprFn(t.obj, scope, lineNo)
                    t.start?.let { walkExprFn(it, scope, lineNo) }
                    t.stop?.let { walkExprFn(it, scope, lineNo) }
                    t.step?.let { walkExprFn(it, scope, lineNo) }
                }
                is PyTarget.TupleTarget -> t.targets.forEach { walkTargetSubExprs(it, scope, lineNo, walkExprFn) }
            }
        }

        fun walkExpr(expr: PyExpr, scope: Set<String>, lineNo: Int) {
            when (expr) {
                is PyExpr.Var -> {
                    if (expr.name !in scope) warnUndefined(expr.name, lineNo)
                }
                is PyExpr.FStrLit -> expr.parts.forEach { p ->
                    if (p is FStrPart.Expr) {
                        val pLine = if (p.line > 0) p.line else lineNo
                        walkExpr(p.expr, scope, pLine)
                        p.formatSpecExpr?.let { walkExpr(it, scope, pLine) }
                    }
                }
                is PyExpr.ListLit -> expr.elements.forEach { el ->
                    when (el) {
                        is SeqElem.Item -> walkExpr(el.expr, scope, lineNo)
                        is SeqElem.Star -> walkExpr(el.expr, scope, lineNo)
                    }
                }
                is PyExpr.TupleLit -> expr.elements.forEach { el ->
                    when (el) {
                        is SeqElem.Item -> walkExpr(el.expr, scope, lineNo)
                        is SeqElem.Star -> walkExpr(el.expr, scope, lineNo)
                    }
                }
                is PyExpr.SetLit -> {
                    if (expr.elements.size == 1) {
                        val only = (expr.elements[0] as? SeqElem.Item)?.expr
                        if (only is PyExpr.Index || only is PyExpr.Call || only is PyExpr.Attr) {
                            diags.add(
                                Diagnostic(
                                    line = lineNo,
                                    column = findBraceColumnOnLine(lineNo),
                                    severity = Severity.WARNING,
                                    message = "Code me '{...}' sirf f\"...\" string ke andar value nikalne ke liye hota hai — bahar '{...}' likhne se Python 'set' ban jata hai.",
                                    hint = "'{ }' hata kar seedha expression likhein (jaise: tokens['key'])."
                                )
                            )
                        }
                    }
                    expr.elements.forEach { el ->
                        when (el) {
                            is SeqElem.Item -> walkExpr(el.expr, scope, lineNo)
                            is SeqElem.Star -> walkExpr(el.expr, scope, lineNo)
                        }
                    }
                }
                is PyExpr.DictLit -> {
                    val seenKeys = HashSet<String>()
                    expr.entries.forEach { entry ->
                        when (entry) {
                            is DictElem.Entry -> {
                                val keyLit = when (val k = entry.key) {
                                    is PyExpr.StrLit -> "s:${k.value}"
                                    is PyExpr.NumLit -> "n:${k.value}"
                                    is PyExpr.BoolLit -> "b:${k.value}"
                                    else -> null
                                }
                                if (keyLit != null && !seenKeys.add(keyLit)) {
                                    diags.add(
                                        Diagnostic(
                                            line = lineNo,
                                            column = 1,
                                            severity = Severity.WARNING,
                                            message = "Dict me duplicate key mila (${keyLit.substringAfter(':')}).",
                                            hint = "Baad wali value purani ko overwrite kar degi."
                                        )
                                    )
                                }
                                walkExpr(entry.key, scope, lineNo)
                                walkExpr(entry.value, scope, lineNo)
                            }
                            is DictElem.Unpack -> walkExpr(entry.expr, scope, lineNo)
                        }
                    }
                }
                is PyExpr.ListComp -> {
                    val inner = scope.toMutableSet()
                    for (clause in expr.clauses) {
                        walkExpr(clause.iterable, inner, lineNo)
                        collectTargetNames(clause.target, inner)
                        walkTargetSubExprs(clause.target, inner, lineNo, ::walkExpr)
                        clause.filters.forEach { walkExpr(it, inner, lineNo) }
                    }
                    walkExpr(expr.expr, inner, lineNo)
                }
                is PyExpr.SetComp -> {
                    val inner = scope.toMutableSet()
                    for (clause in expr.clauses) {
                        walkExpr(clause.iterable, inner, lineNo)
                        collectTargetNames(clause.target, inner)
                        walkTargetSubExprs(clause.target, inner, lineNo, ::walkExpr)
                        clause.filters.forEach { walkExpr(it, inner, lineNo) }
                    }
                    walkExpr(expr.expr, inner, lineNo)
                }
                is PyExpr.DictComp -> {
                    val inner = scope.toMutableSet()
                    for (clause in expr.clauses) {
                        walkExpr(clause.iterable, inner, lineNo)
                        collectTargetNames(clause.target, inner)
                        walkTargetSubExprs(clause.target, inner, lineNo, ::walkExpr)
                        clause.filters.forEach { walkExpr(it, inner, lineNo) }
                    }
                    walkExpr(expr.keyExpr, inner, lineNo)
                    walkExpr(expr.valExpr, inner, lineNo)
                }
                is PyExpr.Lambda -> {
                    val inner = scope.toMutableSet()
                    expr.params.forEach { p ->
                        p.defaultExpr?.let { walkExpr(it, scope, lineNo) }
                        inner.add(p.name)
                    }
                    walkExpr(expr.body, inner, lineNo)
                }
                is PyExpr.Unary -> walkExpr(expr.operand, scope, lineNo)
                is PyExpr.Binary -> {
                    walkExpr(expr.left, scope, lineNo)
                    walkExpr(expr.right, scope, lineNo)
                    if (expr.op in listOf("/", "//", "%") && expr.right is PyExpr.NumLit && expr.right.value == 0.0) {
                        diags.add(
                            Diagnostic(
                                line = lineNo,
                                column = 1,
                                severity = Severity.WARNING,
                                message = "Zero se '${expr.op}' division/modulo runtime error dega (ZeroDivisionError)."
                            )
                        )
                    }
                }
                is PyExpr.CompareChain -> {
                    walkExpr(expr.first, scope, lineNo)
                    expr.comparisons.forEach { (_, rhs) -> walkExpr(rhs, scope, lineNo) }
                }
                is PyExpr.Ternary -> {
                    walkExpr(expr.cond, scope, lineNo)
                    walkExpr(expr.thenExpr, scope, lineNo)
                    walkExpr(expr.elseExpr, scope, lineNo)
                }
                is PyExpr.Call -> {
                    if (expr.callee is PyExpr.Attr && expr.callee.obj is PyExpr.SetLit && expr.callee.name in nonSetMethods) {
                        diags.add(
                            Diagnostic(
                                line = lineNo,
                                column = findColumnOnLine(lineNo, expr.callee.name),
                                severity = Severity.ERROR,
                                message = "Set literal '{...}' par '.${expr.callee.name}()' method nahi chalta (AttributeError).",
                                hint = "Agar string/dict/list value chahiye to '{ }' hata kar seedha variable ya tokens['key'] likhein."
                            )
                        )
                    }
                    if (expr.callee is PyExpr.Var && expr.callee.name == "isinstance" && expr.args.size >= 2) {
                        val firstArg = (expr.args[0] as? PyCallArg.Positional)?.expr
                        if (firstArg is PyExpr.SetLit) {
                            val typeArg = (expr.args[1] as? PyCallArg.Positional)?.expr
                            val targetTypeName = (typeArg as? PyExpr.Var)?.name
                            if (targetTypeName != null && targetTypeName != "set" && targetTypeName != "frozenset") {
                                diags.add(
                                    Diagnostic(
                                        line = lineNo,
                                        column = findBraceColumnOnLine(lineNo),
                                        severity = Severity.WARNING,
                                        message = "isinstance({...}, $targetTypeName) hamesha False hoga kyunki '{...}' ek Python 'set' hai, '$targetTypeName' nahi.",
                                        hint = "Condition me '{ }' hata kar seedha tokens['key'] ya variable likhein."
                                    )
                                )
                            }
                        }
                    }
                    walkExpr(expr.callee, scope, lineNo)
                    val seenKw = HashSet<String>()
                    expr.args.forEach { arg ->
                        when (arg) {
                            is PyCallArg.Positional -> walkExpr(arg.expr, scope, lineNo)
                            is PyCallArg.Star -> walkExpr(arg.expr, scope, lineNo)
                            is PyCallArg.DoubleStar -> walkExpr(arg.expr, scope, lineNo)
                            is PyCallArg.Keyword -> {
                                if (!seenKw.add(arg.name)) {
                                    diags.add(
                                        Diagnostic(
                                            line = lineNo,
                                            column = findColumnOnLine(lineNo, arg.name),
                                            severity = Severity.ERROR,
                                            message = "Keyword argument '${arg.name}' do baar pass kiya gaya hai."
                                        )
                                    )
                                }
                                walkExpr(arg.expr, scope, lineNo)
                            }
                        }
                    }
                }
                is PyExpr.Attr -> walkExpr(expr.obj, scope, lineNo)
                is PyExpr.Index -> {
                    walkExpr(expr.obj, scope, lineNo)
                    walkExpr(expr.index, scope, lineNo)
                }
                is PyExpr.Slice -> {
                    walkExpr(expr.obj, scope, lineNo)
                    expr.start?.let { walkExpr(it, scope, lineNo) }
                    expr.stop?.let { walkExpr(it, scope, lineNo) }
                    expr.step?.let { walkExpr(it, scope, lineNo) }
                }
                is PyExpr.NumLit, is PyExpr.StrLit, is PyExpr.BoolLit, PyExpr.NoneLit -> Unit
            }
        }

        fun checkTargetVarsDefinedForRead(t: PyTarget, scope: Set<String>, lineNo: Int) {
            when (t) {
                is PyTarget.Var -> if (t.name !in scope) warnUndefined(t.name, lineNo)
                is PyTarget.Index -> { walkExpr(t.obj, scope, lineNo); walkExpr(t.index, scope, lineNo) }
                is PyTarget.Slice -> walkTargetSubExprs(t, scope, lineNo, ::walkExpr)
                is PyTarget.TupleTarget -> t.targets.forEach { checkTargetVarsDefinedForRead(it, scope, lineNo) }
            }
        }

        fun blockAlwaysTerminates(body: List<PyStmt>): Boolean {
            val last = body.lastOrNull() ?: return false
            return when (last) {
                is PyStmt.ReturnStmt, is PyStmt.RaiseStmt, is PyStmt.BreakStmt, is PyStmt.ContinueStmt -> true
                is PyStmt.IfStmt -> last.elseBody.isNotEmpty() &&
                    last.branches.all { blockAlwaysTerminates(it.second) } &&
                    blockAlwaysTerminates(last.elseBody)
                else -> false
            }
        }

        fun walkBlock(body: List<PyStmt>, scope: MutableSet<String>, inLoop: Boolean, inFunc: Boolean) {
            for (st in body) {
                when (st) {
                    is PyStmt.ExprStmt -> walkExpr(st.expr, scope, st.line)
                    is PyStmt.Assign -> {
                        walkExpr(st.value, scope, st.line)
                        if (st.op != "=") {
                            st.targets.forEach { checkTargetVarsDefinedForRead(it, scope, st.line) }
                        }
                        st.targets.forEach { tgt ->
                            walkTargetSubExprs(tgt, scope, st.line, ::walkExpr)
                            collectTargetNames(tgt, scope)
                        }
                    }
                    is PyStmt.IfStmt -> {
                        val fallingBranchDefs = ArrayList<Set<String>>()
                        val allNewDefs = HashSet<String>()
                        st.branches.forEach { (cond, branchBody) ->
                            walkExpr(cond, scope, st.line)
                            val branchScope = scope.toMutableSet()
                            walkBlock(branchBody, branchScope, inLoop, inFunc)
                            val added = branchScope - scope
                            allNewDefs.addAll(added)
                            if (!blockAlwaysTerminates(branchBody)) {
                                fallingBranchDefs.add(added)
                            }
                        }
                        val hasElse = st.elseBody.isNotEmpty()
                        if (hasElse) {
                            val elseScope = scope.toMutableSet()
                            walkBlock(st.elseBody, elseScope, inLoop, inFunc)
                            val added = elseScope - scope
                            allNewDefs.addAll(added)
                            if (!blockAlwaysTerminates(st.elseBody)) {
                                fallingBranchDefs.add(added)
                            }
                        }
                        if (hasElse && fallingBranchDefs.isNotEmpty()) {
                            val definite = fallingBranchDefs.reduce { acc, next -> acc intersect next }
                            scope.addAll(definite)
                            (allNewDefs - definite).forEach { nm ->
                                if (nm !in scope) conditionalAssigned.putIfAbsent(nm, st.line)
                            }
                        } else if (!hasElse) {
                            allNewDefs.forEach { nm ->
                                if (nm !in scope) conditionalAssigned.putIfAbsent(nm, st.line)
                            }
                        }
                    }
                    is PyStmt.ForStmt -> {
                        walkExpr(st.iterable, scope, st.line)
                        walkTargetSubExprs(st.target, scope, st.line, ::walkExpr)
                        collectTargetNames(st.target, scope)
                        walkBlock(st.body, scope, inLoop = true, inFunc = inFunc)
                        if (st.elseBody.isNotEmpty()) walkBlock(st.elseBody, scope, inLoop = false, inFunc = inFunc)
                    }
                    is PyStmt.WhileStmt -> {
                        walkExpr(st.cond, scope, st.line)
                        walkBlock(st.body, scope, inLoop = true, inFunc = inFunc)
                        if (st.elseBody.isNotEmpty()) walkBlock(st.elseBody, scope, inLoop = false, inFunc = inFunc)
                    }
                    is PyStmt.TryStmt -> {
                        walkBlock(st.tryBody, scope, inLoop, inFunc)
                        st.handlers.forEach { h ->
                            h.types.forEach { tp ->
                                if (tp !in BUILTIN_NAMES && tp !in scope) {
                                    warnUndefined(tp, h.line)
                                }
                            }
                            if (h.alias != null) scope.add(h.alias)
                            walkBlock(h.body, scope, inLoop, inFunc)
                        }
                        if (st.elseBody.isNotEmpty()) walkBlock(st.elseBody, scope, inLoop, inFunc)
                        if (st.finallyBody.isNotEmpty()) walkBlock(st.finallyBody, scope, inLoop, inFunc)
                    }
                    is PyStmt.DefStmt -> {
                        scope.add(st.name)
                        val fnScope = scope.toMutableSet()
                        st.params.forEach { p ->
                            p.defaultExpr?.let { walkExpr(it, scope, st.line) }
                            fnScope.add(p.name)
                        }
                        st.body.forEach { innerStmt ->
                            when (innerStmt) {
                                is PyStmt.DefStmt -> fnScope.add(innerStmt.name)
                                is PyStmt.GlobalStmt -> fnScope.addAll(innerStmt.names)
                                is PyStmt.NonlocalStmt -> fnScope.addAll(innerStmt.names)
                                else -> Unit
                            }
                        }
                        walkBlock(st.body, fnScope, inLoop = false, inFunc = true)
                    }
                    is PyStmt.ReturnStmt -> st.value?.let { walkExpr(it, scope, st.line) }
                    is PyStmt.RaiseStmt -> st.expr?.let { walkExpr(it, scope, st.line) }
                    is PyStmt.AssertStmt -> {
                        walkExpr(st.cond, scope, st.line)
                        st.msg?.let { walkExpr(it, scope, st.line) }
                    }
                    is PyStmt.DelStmt -> {
                        st.targets.forEach { t ->
                            checkTargetVarsDefinedForRead(t, scope, st.line)
                        }
                    }
                    is PyStmt.GlobalStmt -> scope.addAll(st.names)
                    is PyStmt.NonlocalStmt -> {
                        if (!inFunc) {
                            diags.add(
                                Diagnostic(
                                    st.line, 1, Severity.ERROR,
                                    "'nonlocal' sirf function ('def') ke andar hi use ho sakta hai."
                                )
                            )
                        }
                        scope.addAll(st.names)
                    }
                    is PyStmt.BreakStmt -> if (!inLoop) {
                        diags.add(Diagnostic(st.line, 1, Severity.ERROR, "'break' sirf 'for' ya 'while' loop ke andar use ho sakta hai."))
                    }
                    is PyStmt.ContinueStmt -> if (!inLoop) {
                        diags.add(Diagnostic(st.line, 1, Severity.ERROR, "'continue' sirf 'for' ya 'while' loop ke andar use ho sakta hai."))
                    }
                    is PyStmt.PassStmt -> Unit
                }
            }
        }

        walkBlock(stmts, rootScope, inLoop = false, inFunc = false)
    }

    private fun extractLineAndMessage(raw: String): Pair<Int, String> {
        val m = Regex("[Ll]ine\\s+(\\d+)").find(raw)
        val line = m?.groupValues?.get(1)?.toIntOrNull() ?: 1
        return line to raw
    }

    private fun stripInlineComment(line: String): String {
        var inQ: Char? = null
        var inTriple = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { i += 2; continue }
                if (inTriple && i + 2 < line.length && c == inQ && line[i + 1] == inQ && line[i + 2] == inQ) {
                    inQ = null; inTriple = false; i += 3; continue
                }
                if (!inTriple && c == inQ) inQ = null
            } else {
                if (c == '\'' || c == '"') {
                    if (i + 2 < line.length && line[i + 1] == c && line[i + 2] == c) {
                        inQ = c; inTriple = true; i += 3; continue
                    }
                    inQ = c
                } else if (c == '#') return line.substring(0, i)
            }
            i++
        }
        return line
    }

    private fun findTopLevelColon(line: String): Int {
        var depth = 0
        var inQ: Char? = null
        var inTriple = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { i += 2; continue }
                if (inTriple && i + 2 < line.length && c == inQ && line[i + 1] == inQ && line[i + 2] == inQ) {
                    inQ = null; inTriple = false; i += 3; continue
                }
                if (!inTriple && c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> {
                        if (i + 2 < line.length && line[i + 1] == c && line[i + 2] == c) {
                            inQ = c; inTriple = true; i += 3; continue
                        }
                        inQ = c
                    }
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (depth > 0) depth--
                    ':' -> if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun hasSingleEquals(expr: String): Boolean {
        var inQ: Char? = null
        var inTriple = false
        var depth = 0
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < expr.length) { i += 2; continue }
                if (inTriple && i + 2 < expr.length && c == inQ && expr[i + 1] == inQ && expr[i + 2] == inQ) {
                    inQ = null; inTriple = false; i += 3; continue
                }
                if (!inTriple && c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> {
                        if (i + 2 < expr.length && expr[i + 1] == c && expr[i + 2] == c) {
                            inQ = c; inTriple = true; i += 3; continue
                        }
                        inQ = c
                    }
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (depth > 0) depth--
                    '=' -> if (depth == 0) {
                        val prev = expr.getOrNull(i - 1)
                        val next = expr.getOrNull(i + 1)
                        if (prev != '=' && prev != '!' && prev != '<' && prev != '>' && next != '=') {
                            return true
                        }
                    }
                }
            }
            i++
        }
        return false
    }

    private fun findTopLevelSingleEquals(expr: String): Int {
        var inQ: Char? = null
        var inTriple = false
        var depth = 0
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < expr.length) { i += 2; continue }
                if (inTriple && i + 2 < expr.length && c == inQ && expr[i + 1] == inQ && expr[i + 2] == inQ) {
                    inQ = null; inTriple = false; i += 3; continue
                }
                if (!inTriple && c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> {
                        if (i + 2 < expr.length && expr[i + 1] == c && expr[i + 2] == c) {
                            inQ = c; inTriple = true; i += 3; continue
                        }
                        inQ = c
                    }
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (depth > 0) depth--
                    '=' -> if (depth == 0) {
                        val prev = expr.getOrNull(i - 1)
                        val next = expr.getOrNull(i + 1)
                        if (prev != '=' && prev != '!' && prev != '<' && prev != '>' &&
                            prev != '+' && prev != '-' && prev != '*' && prev != '/' && prev != '%' &&
                            prev != '&' && prev != '|' && prev != '^' &&
                            next != '='
                        ) {
                            return i
                        }
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun bracketDelta(line: String): Int {
        var delta = 0
        var inQ: Char? = null
        var inTriple = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { i += 2; continue }
                if (inTriple && i + 2 < line.length && c == inQ && line[i + 1] == inQ && line[i + 2] == inQ) {
                    inQ = null; inTriple = false; i += 3; continue
                }
                if (!inTriple && c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> {
                        if (i + 2 < line.length && line[i + 1] == c && line[i + 2] == c) {
                            inQ = c; inTriple = true; i += 3; continue
                        }
                        inQ = c
                    }
                    '(', '[', '{' -> delta++
                    ')', ']', '}' -> delta--
                }
            }
            i++
        }
        return delta
    }
}
