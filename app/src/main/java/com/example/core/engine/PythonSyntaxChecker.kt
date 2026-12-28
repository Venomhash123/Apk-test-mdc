package com.example.core.engine

/**
 * Offline Python syntax & semantic diagnostic checker for the Python Token Editor.
 *
 * Checks every Python feature used in token scripts plus core Python syntax rules:
 * - Unclosed quotes (single, double, triple)
 * - Unmatched brackets `()`, `[]`, `{}`
 * - f-string `{...}` brace errors and empty `{}` expressions
 * - Mixed tabs/spaces, unexpected indentation, inconsistent dedents
 * - Missing `:` on compound statements (`if/elif/else/for/while/def/try/except/finally/with/class`)
 * - Empty block body after `:`
 * - Assignment `=` inside `if`/`elif`/`while` condition (suggest `==`)
 * - Invalid assignment targets (`1 = x`, `"a" = 2`)
 * - `def` parameter syntax (duplicate params, non-default after default, keyword params)
 * - `break`/`continue` outside loops, orphan `elif`/`else`/`except`/`finally`
 * - Invalid numeric literals (`1.2.3`, `12abc`)
 * - Unsupported `import` statements (warning — offline sandbox)
 * - Duplicate dict literal keys (warning)
 * - Undefined variable hints against selected sources + params + builtins (warning)
 * - Full `PyLexer` + `PyParser` fallback check so no syntax error is missed.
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
        "print", "format", "repr", "ord", "chr", "pow", "divmod", "frozenset",
        "True", "False", "None",
        // App helper builtins exposed in PythonMiniScriptEngine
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

        // 1. Lexical checks: quotes, triple quotes, brackets, f-strings, invalid numbers
        checkQuotesBracketsAndLiterals(lines, diags)

        // 2. Indentation, compound headers, colons, empty suites, control flow, def signatures
        val assignedNames = HashSet<String>()
        checkStructureAndRules(lines, diags, assignedNames)

        // 3. Duplicate dict keys warning
        checkDuplicateDictKeys(lines, diags)

        // 4. Undefined identifier hints (warnings only — never false-blocks valid scripts)
        if (selectedSources.isNotEmpty() || params.isNotEmpty()) {
            checkUndefinedNames(lines, selectedSources, params, assignedNames, diags)
        }

        // 5. Fallback to actual PyLexer + PyParser so runtime parser errors are always caught
        val parserError = runParserCheck(code)
        if (parserError != null) {
            val (pLine, pMsg) = extractLineAndMessage(parserError)
            val alreadyNear = diags.any { it.severity == Severity.ERROR && (it.line == pLine || pLine == 0) }
            if (!alreadyNear) {
                diags.add(
                    Diagnostic(
                        line = if (pLine > 0) pLine else 1,
                        column = 1,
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

    private fun checkQuotesBracketsAndLiterals(lines: List<String>, diags: MutableList<Diagnostic>) {
        val stack = ArrayDeque<OpenBracket>()
        var inTriple: Char? = null
        var tripleStartLine = 1
        var tripleStartCol = 1

        for ((idx, line) in lines.withIndex()) {
            val lineNo = idx + 1
            var i = 0
            val n = line.length
            var inSingleLineQuote: Char? = null
            var isFString = false
            var quoteStartCol = 1

            while (i < n) {
                val c = line[i]

                // Inside triple-quoted string
                if (inTriple != null) {
                    if (c == '\\' && i + 1 < n) {
                        i += 2
                        continue
                    }
                    if (c == inTriple && i + 2 < n && line[i + 1] == inTriple && line[i + 2] == inTriple) {
                        inTriple = null
                        i += 3
                        continue
                    }
                    i++
                    continue
                }

                // Inside single-line string
                if (inSingleLineQuote != null) {
                    if (c == '\\' && i + 1 < n) {
                        i += 2
                        continue
                    }
                    if (isFString && c == '{') {
                        if (i + 1 < n && line[i + 1] == '{') {
                            i += 2
                            continue
                        }
                        val closeIdx = line.indexOf('}', i + 1)
                        if (closeIdx == -1) {
                            diags.add(
                                Diagnostic(
                                    lineNo, i + 1, Severity.ERROR,
                                    "f-string me '{' band nahi hua (missing '}').",
                                    "Jaise: f\"{name}\""
                                )
                            )
                        } else if (line.substring(i + 1, closeIdx).isBlank()) {
                            diags.add(
                                Diagnostic(
                                    lineNo, i + 1, Severity.ERROR,
                                    "f-string me empty expression '{}' allowed nahi hai."
                                )
                            )
                        }
                    }
                    if (c == inSingleLineQuote) {
                        inSingleLineQuote = null
                        isFString = false
                    }
                    i++
                    continue
                }

                // Comment starts
                if (c == '#') break

                // Check string prefix (f, r, b, u)
                if ((c == 'f' || c == 'F' || c == 'r' || c == 'R' || c == 'b' || c == 'B') &&
                    i + 1 < n && (line[i + 1] == '\'' || line[i + 1] == '"') &&
                    (i == 0 || (!line[i - 1].isLetterOrDigit() && line[i - 1] != '_'))
                ) {
                    isFString = (c == 'f' || c == 'F')
                    i++
                    continue
                }

                // Start of triple or single-line string
                if (c == '\'' || c == '"') {
                    if (i + 2 < n && line[i + 1] == c && line[i + 2] == c) {
                        inTriple = c
                        tripleStartLine = lineNo
                        tripleStartCol = i + 1
                        i += 3
                        continue
                    } else {
                        inSingleLineQuote = c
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

                // Invalid numeric literal check (e.g. 12abc or 1.2.3)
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
                diags.add(
                    Diagnostic(
                        lineNo, quoteStartCol, Severity.ERROR,
                        "Unclosed string literal ($inSingleLineQuote) line $lineNo par."
                    )
                )
            }
        }

        if (inTriple != null) {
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

        for ((idx, rawLine) in lines.withIndex()) {
            val lineNo = idx + 1
            val strippedCode = stripInlineComment(rawLine)
            val trimmed = strippedCode.trim()

            if (trimmed.isEmpty()) continue

            val leadingWs = rawLine.takeWhile { it == ' ' || it == '\t' }
            if (leadingWs.contains('\t')) seenTabs = true
            if (leadingWs.contains(' ')) seenSpaces = true
            val indent = leadingWs.sumOf { if (it == '\t') 4 else 1 }

            // Only enforce indentation rules when not inside multi-line brackets
            if (parenDepth == 0) {
                if (leadingWs.contains('\t') && leadingWs.contains(' ')) {
                    diags.add(
                        Diagnostic(
                            lineNo, 1, Severity.ERROR,
                            "Tab aur Space mixed indentation allowed nahi hai.",
                            "Sirf 4 spaces use karein."
                        )
                    )
                }

                // Expected suite body check after previous ':'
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

                // Pop blocks strictly deeper than current indent (keep same-indent for elif/else/except/finally matching)
                while (blockStack.isNotEmpty() && blockStack.last().indent > indent) {
                    blockStack.removeLast()
                }
            }

            // First token / keyword checks (only at parenDepth == 0)
            if (parenDepth == 0) {
                val firstWord = trimmed.takeWhile { it.isLetterOrDigit() || it == '_' }

                // Import warning (offline sandbox)
                if (firstWord == "import" || firstWord == "from") {
                    diags.add(
                        Diagnostic(
                            lineNo, 1, Severity.WARNING,
                            "Offline Python Token runner me external `import` supported nahi hai.",
                            "Built-in functions (`sum`, `len`, `round`, `fmt_dur`, etc.) seedhe use karein."
                        )
                    )
                }

                // break / continue outside loop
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

                // Compound statement checks
                if (firstWord in BLOCK_KEYWORDS &&
                    (trimmed.length == firstWord.length || !trimmed[firstWord.length].isLetterOrDigit())
                ) {
                    // Check orphan elif / else / except / finally
                    if (firstWord == "elif" || firstWord == "else") {
                        val hasMatching = blockStack.any {
                            it.indent == indent && it.keyword in setOf("if", "elif", "for", "while", "try", "except")
                        }
                        if (!hasMatching) {
                            diags.add(
                                Diagnostic(
                                    lineNo, 1, Severity.ERROR,
                                    "'$firstWord' se pehle matching `if` block nahi mila."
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

                    // Check trailing colon ':' (ignore one-line suites like `if x: return 1`)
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

                        // Check '=' instead of '==' in if / elif / while conditions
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

                        // Check def signature
                        if (firstWord == "def") {
                            checkDefHeader(headerBeforeColon, lineNo, diags, assignedNames)
                        }

                        // Collect loop target variable(s)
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
                                    val clean = v.trim().trim('(', ')')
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
                    // Check simple assignment target validity & capture assigned variable names
                    checkAssignment(trimmed, lineNo, diags, assignedNames)
                }
            }

            parenDepth = (parenDepth + bracketDelta(strippedCode)).coerceAtLeast(0)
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
        for (p in paramsRaw.split(",")) {
            val part = p.trim()
            if (part.isEmpty()) continue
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
            if (hasDefault) {
                seenDefault = true
            } else if (seenDefault && !part.startsWith("*")) {
                diags.add(
                    Diagnostic(
                        lineNo, 1, Severity.ERROR,
                        "Non-default parameter '$name' default parameter ke baad nahi aa sakta."
                    )
                )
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
        for ((idx, line) in lines.withIndex()) {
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

    private fun checkUndefinedNames(
        lines: List<String>,
        selectedSources: List<String>,
        params: List<String>,
        assignedNames: Set<String>,
        diags: MutableList<Diagnostic>
    ) {
        val known = HashSet<String>()
        known.addAll(BUILTIN_NAMES)
        known.addAll(PYTHON_KEYWORDS)
        known.addAll(assignedNames)
        params.forEach { if (it.isNotBlank()) known.add(it.trim()) }
        selectedSources.forEach { s ->
            val clean = s.trim()
            if (clean.isNotEmpty()) {
                known.add(clean)
                known.add(clean.lowercase())
            }
        }
        // Always expose common loop comprehension targets inside expressions
        val compVarRegex = Regex("\\bfor\\s+([A-Za-z_][A-Za-z0-9_]*)\\s+in\\b")
        lines.forEach { line ->
            compVarRegex.findAll(line).forEach { known.add(it.groupValues[1]) }
        }

        val identRegex = Regex("(?<!\\.)\\b([A-Za-z_][A-Za-z0-9_]*)\\b")
        val reported = HashSet<String>()
        for ((idx, raw) in lines.withIndex()) {
            val noStrings = blankOutStrings(stripInlineComment(raw))
            val trimmed = noStrings.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("import ") || trimmed.startsWith("from ")) continue
            for (m in identRegex.findAll(noStrings)) {
                val name = m.groupValues[1]
                // Skip keyword-arg names (`foo(bar=1)`)
                val after = noStrings.substring(m.range.last + 1).trimStart()
                if (after.startsWith("=") && !after.startsWith("==")) continue
                if (name !in known && reported.add(name)) {
                    diags.add(
                        Diagnostic(
                            idx + 1, m.range.first + 1, Severity.WARNING,
                            "Name '$name' selected sources ya params me nahi mila.",
                            "Data Sources tab me check karein ya variable define karein."
                        )
                    )
                }
            }
        }
    }

    private fun runParserCheck(code: String): String? {
        return try {
            val tokens = PyLexer(code).tokenize()
            PyParser(tokens).parseProgram()
            null
        } catch (e: Exception) {
            e.message ?: "Syntax error"
        }
    }

    private fun extractLineAndMessage(raw: String): Pair<Int, String> {
        val m = Regex("[Ll]ine\\s+(\\d+)").find(raw)
        val line = m?.groupValues?.get(1)?.toIntOrNull() ?: 1
        return line to raw
    }

    private fun stripInlineComment(line: String): String {
        var inQ: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { i += 2; continue }
                if (c == inQ) inQ = null
            } else {
                if (c == '\'' || c == '"') inQ = c
                else if (c == '#') return line.substring(0, i)
            }
            i++
        }
        return line
    }

    private fun blankOutStrings(line: String): String {
        val sb = StringBuilder(line.length)
        var inQ: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { sb.append("  "); i += 2; continue }
                if (c == inQ) { inQ = null; sb.append(' ') } else sb.append(' ')
            } else {
                if (c == '\'' || c == '"') { inQ = c; sb.append(' ') } else sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    private fun findTopLevelColon(line: String): Int {
        var depth = 0
        var inQ: Char? = null
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { i += 2; continue }
                if (c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> inQ = c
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
        var depth = 0
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < expr.length) { i += 2; continue }
                if (c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> inQ = c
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
        var depth = 0
        var i = 0
        while (i < expr.length) {
            val c = expr[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < expr.length) { i += 2; continue }
                if (c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> inQ = c
                    '(', '[', '{' -> depth++
                    ')', ']', '}' -> if (depth > 0) depth--
                    '=' -> if (depth == 0) {
                        val prev = expr.getOrNull(i - 1)
                        val next = expr.getOrNull(i + 1)
                        if (prev != '=' && prev != '!' && prev != '<' && prev != '>' &&
                            prev != '+' && prev != '-' && prev != '*' && prev != '/' && prev != '%' &&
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
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQ != null) {
                if (c == '\\' && i + 1 < line.length) { i += 2; continue }
                if (c == inQ) inQ = null
            } else {
                when (c) {
                    '\'', '"' -> inQ = c
                    '(', '[', '{' -> delta++
                    ')', ']', '}' -> delta--
                }
            }
            i++
        }
        return delta
    }
}
