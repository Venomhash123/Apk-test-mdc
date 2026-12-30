package com.example.core.engine

/**
 * Pure-Kotlin offline syntax & semantic diagnostic checker for the Python-Style Token Editor.
 *
 * Uses [PyLexer] and [PyParser] for exact AST syntax validation, runs semantic checks
 * (division by zero, nonlocal/break/continue scope, set-literal `.method()` mistake,
 * `isinstance({...}, ...)`, conditional-only variable assignment, duplicate dict keys,
 * unselected Data Sources), and provides line-level diagnostics on parse failures.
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

    private val SET_VALID_METHODS = setOf(
        "add", "remove", "discard", "pop", "clear", "copy", "update",
        "union", "intersection", "difference", "symmetric_difference",
        "issubset", "issuperset", "isdisjoint"
    )
    private val KNOWN_SOURCES = PythonMiniScriptEngine.SOURCE_NAMES.map { it.first }.toSet()
    private val KNOWN_BUILTINS = setOf(
        "len", "str", "int", "float", "bool", "list", "dict", "set", "frozenset", "tuple",
        "sum", "min", "max", "abs", "round", "sorted", "reversed", "enumerate", "zip", "range",
        "any", "all", "map", "filter", "isinstance", "type", "print", "format", "repr", "ascii",
        "ord", "chr", "bin", "oct", "hex", "callable", "id", "pow", "divmod",
        "re_find", "re_sub", "re_match", "hhmm_to_min", "min_to_hhmm", "time_diff",
        "hhmm", "minutes", "fmt_dur", "dot_fmt", "safe_int", "safe_float",
        "join_non_empty", "unique", "contains", "to_dict",
        "BaseException", "Exception", "ValueError", "TypeError", "KeyError",
        "IndexError", "AttributeError", "ZeroDivisionError", "NameError",
        "AssertionError", "RuntimeError", "SyntaxError", "IndentationError", "RecursionError"
    )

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
        val diagnostics = ArrayList<Diagnostic>()
        val importDiags = scanUnsupportedImports(code)
        diagnostics.addAll(importDiags)

        val ast = try {
            val tokens = PyLexer(code).tokenize()
            PyParser(tokens).parseProgram()
        } catch (se: ScriptError) {
            val primaryLine = se.line.coerceAtLeast(1)
            val primaryCol = se.col.coerceAtLeast(1)
            diagnostics.add(
                Diagnostic(
                    line = primaryLine,
                    column = primaryCol,
                    severity = Severity.ERROR,
                    message = se.message ?: se.errorType,
                    hint = syntaxHintFor(se.message.orEmpty())
                )
            )
            addFallbackDiagnostics(code, primaryLine, diagnostics)
            return diagnostics.sortedWith(compareBy({ it.line }, { if (it.severity == Severity.ERROR) 0 else 1 }))
        }

        val cleanSources = selectedSources.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val cleanParams = params.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val declaredVars = HashSet<String>(cleanParams)
        // Pre-seed top-level def names and globals so forward references inside functions are clean
        ast.forEach { stmt ->
            if (stmt is PyStmt.DefStmt) declaredVars.add(stmt.name)
            if (stmt is PyStmt.Assign) stmt.targets.forEach { collectAssignedNames(it, declaredVars) }
        }
        val initialCheckVars = HashSet<String>(cleanParams)
        val condAssignedLines = HashMap<String, Int>()
        val usedSources = LinkedHashMap<String, Int>()

        checkStmtList(
            stmts = ast,
            inLoop = false,
            inFunc = false,
            definitelyAssigned = initialCheckVars,
            condOnlyAssigned = condAssignedLines,
            usedSources = usedSources,
            out = diagnostics,
            globalDefs = declaredVars
        )

        if (cleanSources.isNotEmpty()) {
            for ((src, ln) in usedSources) {
                if (src !in cleanSources) {
                    diagnostics.add(
                        Diagnostic(
                            line = ln,
                            column = 1,
                            severity = Severity.WARNING,
                            message = "'$src' Data Source selected nahi hai.",
                            hint = "Data Sources tab me '$src' chip select karein."
                        )
                    )
                }
            }
        }

        return diagnostics.sortedWith(compareBy({ it.line }, { if (it.severity == Severity.ERROR) 0 else 1 }))
    }

    fun firstErrorMessage(
        code: String,
        selectedSources: List<String> = emptyList(),
        params: List<String> = emptyList()
    ): String? {
        val err = check(code, selectedSources, params).firstOrNull { it.severity == Severity.ERROR }
        return err?.let { "Line ${it.line}: ${it.message}" }
    }

    private fun scanUnsupportedImports(code: String): List<Diagnostic> {
        val out = ArrayList<Diagnostic>()
        val importRx = Regex("""^\s*(?:import|from)\s+([A-Za-z_]\w*)""")
        code.replace("\r\n", "\n").split('\n').forEachIndexed { idx, line ->
            val m = importRx.find(line)
            if (m != null) {
                out.add(
                    Diagnostic(
                        line = idx + 1,
                        column = 1,
                        severity = Severity.WARNING,
                        message = "'import ${m.groupValues[1]}' pure-Kotlin sandbox me supported nahi hai.",
                        hint = "Built-in functions aur substation helpers (time_diff, re_find, safe_int, etc.) directly use karein."
                    )
                )
            }
        }
        return out
    }

    private fun addFallbackDiagnostics(code: String, primaryLine: Int, out: MutableList<Diagnostic>) {
        val lines = code.replace("\r\n", "\n").split('\n')
        lines.forEachIndexed { idx, rawLine ->
            val lineNo = idx + 1
            if (lineNo == primaryLine) return@forEachIndexed
            val stripped = stripInlineComment(rawLine).trim()
            if (stripped.isEmpty()) return@forEachIndexed
            if (Regex("""^(?:if|elif|while)\s+[^:=]+=\s*[^=]""").containsMatchIn(stripped) &&
                !stripped.contains("==") && !stripped.contains("!=") && !stripped.contains("<=") && !stripped.contains(">=")
            ) {
                out.add(
                    Diagnostic(
                        lineNo, 1, Severity.ERROR,
                        "Comparison ke liye single '=' nahi, '==' use karein.",
                        hint = "Example: if x == 1:"
                    )
                )
            } else if (Regex("""^(?:if|elif|else|for|while|def|try|except|finally)\b""").containsMatchIn(stripped) &&
                !stripped.endsWith(":") && !stripped.contains(":")
            ) {
                out.add(
                    Diagnostic(
                        lineNo, stripped.length + 1, Severity.ERROR,
                        "Line ke end me ':' missing hai.",
                        hint = "Block header ke baad ':' lagayein."
                    )
                )
            } else if (rawLine.startsWith(stripped) && (stripped == "break" || stripped == "continue")) {
                out.add(
                    Diagnostic(
                        lineNo, 1, Severity.ERROR,
                        "'$stripped' loop ke bahar use nahi ho sakta."
                    )
                )
            }
        }
    }

    private fun checkStmtList(
        stmts: List<PyStmt>,
        inLoop: Boolean,
        inFunc: Boolean,
        definitelyAssigned: MutableSet<String>,
        condOnlyAssigned: MutableMap<String, Int>,
        usedSources: MutableMap<String, Int>,
        out: MutableList<Diagnostic>,
        globalDefs: Set<String>
    ) {
        for (stmt in stmts) {
            when (stmt) {
                is PyStmt.BreakStmt -> if (!inLoop) {
                    out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "'break' sirf for/while loop ke andar use ho sakta hai."))
                }
                is PyStmt.ContinueStmt -> if (!inLoop) {
                    out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "'continue' sirf for/while loop ke andar use ho sakta hai."))
                }
                is PyStmt.NonlocalStmt -> if (!inFunc) {
                    out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "Top-level par 'nonlocal' use nahi ho sakta — 'def' ke andar likhein."))
                }
                is PyStmt.GlobalStmt, is PyStmt.PassStmt -> Unit
                is PyStmt.ExprStmt -> checkExpr(stmt.expr, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                is PyStmt.ReturnStmt -> stmt.value?.let { checkExpr(it, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                is PyStmt.RaiseStmt -> stmt.expr?.let { checkExpr(it, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                is PyStmt.AssertStmt -> {
                    checkExpr(stmt.cond, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    stmt.msg?.let { checkExpr(it, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                }
                is PyStmt.DelStmt -> stmt.targets.forEach { checkTargetExprs(it, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                is PyStmt.Assign -> {
                    checkExpr(stmt.value, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    for (t in stmt.targets) {
                        checkTargetExprs(t, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                        collectAssignedNames(t, definitelyAssigned)
                        if (t is PyTarget.Var) condOnlyAssigned.remove(t.name)
                    }
                }
                is PyStmt.IfStmt -> {
                    val branchAssignedList = ArrayList<Set<String>>()
                    val branchTerminatesList = ArrayList<Boolean>()
                    for ((cond, body) in stmt.branches) {
                        checkExpr(cond, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                        val bDef = HashSet(definitelyAssigned)
                        val bCond = HashMap(condOnlyAssigned)
                        checkStmtList(body, inLoop, inFunc, bDef, bCond, usedSources, out, globalDefs)
                        branchAssignedList.add(bDef)
                        branchTerminatesList.add(alwaysTerminates(body))
                        for (v in bDef) {
                            if (v !in definitelyAssigned && v !in condOnlyAssigned) {
                                condOnlyAssigned[v] = stmt.line
                            }
                        }
                    }
                    val hasElse = stmt.elseBody.isNotEmpty()
                    if (hasElse) {
                        val eDef = HashSet(definitelyAssigned)
                        val eCond = HashMap(condOnlyAssigned)
                        checkStmtList(stmt.elseBody, inLoop, inFunc, eDef, eCond, usedSources, out, globalDefs)
                        branchAssignedList.add(eDef)
                        branchTerminatesList.add(alwaysTerminates(stmt.elseBody))
                        for (v in eDef) {
                            if (v !in definitelyAssigned && v !in condOnlyAssigned) {
                                condOnlyAssigned[v] = stmt.line
                            }
                        }
                        val liveBranches = branchAssignedList.filterIndexed { idx, _ -> !branchTerminatesList[idx] }
                        if (liveBranches.isNotEmpty()) {
                            val common = liveBranches.reduce { acc, s -> acc.intersect(s) }
                            for (v in common) {
                                definitelyAssigned.add(v)
                                condOnlyAssigned.remove(v)
                            }
                        }
                    }
                }
                is PyStmt.ForStmt -> {
                    checkExpr(stmt.iterable, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    val bDef = HashSet(definitelyAssigned)
                    collectAssignedNames(stmt.target, bDef)
                    checkStmtList(stmt.body, true, inFunc, bDef, HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    if (stmt.elseBody.isNotEmpty()) {
                        checkStmtList(stmt.elseBody, inLoop, inFunc, HashSet(definitelyAssigned), HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    }
                }
                is PyStmt.WhileStmt -> {
                    checkExpr(stmt.cond, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    checkStmtList(stmt.body, true, inFunc, HashSet(definitelyAssigned), HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    if (stmt.elseBody.isNotEmpty()) {
                        checkStmtList(stmt.elseBody, inLoop, inFunc, HashSet(definitelyAssigned), HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    }
                }
                is PyStmt.TryStmt -> {
                    checkStmtList(stmt.tryBody, inLoop, inFunc, HashSet(definitelyAssigned), HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    for (h in stmt.handlers) {
                        val hDef = HashSet(definitelyAssigned)
                        if (h.alias != null) hDef.add(h.alias)
                        checkStmtList(h.body, inLoop, inFunc, hDef, HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    }
                    if (stmt.elseBody.isNotEmpty()) {
                        checkStmtList(stmt.elseBody, inLoop, inFunc, HashSet(definitelyAssigned), HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    }
                    if (stmt.finallyBody.isNotEmpty()) {
                        checkStmtList(stmt.finallyBody, inLoop, inFunc, HashSet(definitelyAssigned), HashMap(condOnlyAssigned), usedSources, out, globalDefs)
                    }
                }
                is PyStmt.DefStmt -> {
                    val fDef = HashSet(definitelyAssigned)
                    stmt.params.forEach { p ->
                        p.defaultExpr?.let { checkExpr(it, stmt.line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                        fDef.add(p.name)
                    }
                    definitelyAssigned.add(stmt.name)
                    checkStmtList(stmt.body, false, true, fDef, HashMap(), usedSources, out, globalDefs)
                }
            }
        }
    }

    private fun alwaysTerminates(stmts: List<PyStmt>): Boolean {
        val last = stmts.lastOrNull() ?: return false
        return last is PyStmt.ReturnStmt || last is PyStmt.RaiseStmt || last is PyStmt.BreakStmt || last is PyStmt.ContinueStmt
    }

    private fun collectAssignedNames(target: PyTarget, out: MutableSet<String>) {
        when (target) {
            is PyTarget.Var -> out.add(target.name)
            is PyTarget.TupleTarget -> target.targets.forEach { collectAssignedNames(it, out) }
            else -> Unit
        }
    }

    private fun checkTargetExprs(
        target: PyTarget,
        line: Int,
        definitelyAssigned: Set<String>,
        condOnlyAssigned: Map<String, Int>,
        usedSources: MutableMap<String, Int>,
        out: MutableList<Diagnostic>,
        globalDefs: Set<String>
    ) {
        when (target) {
            is PyTarget.Var -> Unit
            is PyTarget.Index -> {
                checkExpr(target.obj, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                checkExpr(target.index, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
            }
            is PyTarget.Slice -> {
                checkExpr(target.obj, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                target.start?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                target.stop?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                target.step?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
            }
            is PyTarget.TupleTarget -> target.targets.forEach { checkTargetExprs(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
        }
    }

    private fun checkExpr(
        expr: PyExpr,
        line: Int,
        definitelyAssigned: Set<String>,
        condOnlyAssigned: Map<String, Int>,
        usedSources: MutableMap<String, Int>,
        out: MutableList<Diagnostic>,
        globalDefs: Set<String>
    ) {
        when (expr) {
            is PyExpr.NumLit, is PyExpr.StrLit, is PyExpr.BoolLit, PyExpr.NoneLit -> Unit
            is PyExpr.Var -> {
                if (expr.name in condOnlyAssigned && expr.name !in definitelyAssigned) {
                    out.add(
                        Diagnostic(
                            line = line,
                            column = 1,
                            severity = Severity.WARNING,
                            message = "'${expr.name}' sirf 'if' block ke andar assign hua hai — shart False hone par NameError aa sakta hai.",
                            hint = "Pehle '${expr.name} = \"\"' ya else branch me default value dein."
                        )
                    )
                } else if (expr.name in KNOWN_SOURCES && expr.name !in definitelyAssigned) {
                    usedSources.putIfAbsent(expr.name, line)
                } else if (expr.name !in definitelyAssigned &&
                    expr.name !in KNOWN_BUILTINS &&
                    expr.name !in KNOWN_SOURCES &&
                    expr.name !in globalDefs
                ) {
                    out.add(
                        Diagnostic(
                            line = line,
                            column = 1,
                            severity = Severity.WARNING,
                            message = "Unknown variable '${expr.name}' — pehle define nahi kiya gaya (NameError aa sakta hai).",
                            hint = "Spelling check karein ya pehle '${expr.name} = ...' assign karein."
                        )
                    )
                }
            }
            is PyExpr.FStrLit -> expr.parts.forEach { p ->
                if (p is FStrPart.Expr) {
                    checkExpr(p.expr, p.line.takeIf { it > 0 } ?: line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    p.formatSpecExpr?.let { checkExpr(it, p.line.takeIf { it > 0 } ?: line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                }
            }
            is PyExpr.ListLit -> expr.elements.forEach { checkSeqElem(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
            is PyExpr.TupleLit -> expr.elements.forEach { checkSeqElem(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
            is PyExpr.SetLit -> expr.elements.forEach { checkSeqElem(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
            is PyExpr.DictLit -> {
                val seenKeys = HashSet<String>()
                for (entry in expr.entries) {
                    when (entry) {
                        is DictElem.Entry -> {
                            val litKey = when (val k = entry.key) {
                                is PyExpr.StrLit -> "s:${k.value}"
                                is PyExpr.NumLit -> "n:${k.value}"
                                else -> null
                            }
                            if (litKey != null && !seenKeys.add(litKey)) {
                                out.add(
                                    Diagnostic(
                                        line, 1, Severity.WARNING,
                                        "Dict me duplicate key '${litKey.substring(2)}' hai.",
                                        hint = "Duplicate key se pehli value overwrite ho jati hai."
                                    )
                                )
                            }
                            checkExpr(entry.key, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                            checkExpr(entry.value, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                        }
                        is DictElem.Unpack -> checkExpr(entry.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    }
                }
            }
            is PyExpr.ListComp -> {
                val cDef = HashSet(definitelyAssigned)
                expr.clauses.forEach { cl ->
                    checkExpr(cl.iterable, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
                    collectAssignedNames(cl.target, cDef)
                    cl.filters.forEach { checkExpr(it, line, cDef, condOnlyAssigned, usedSources, out, globalDefs) }
                }
                checkExpr(expr.expr, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
            }
            is PyExpr.SetComp -> {
                val cDef = HashSet(definitelyAssigned)
                expr.clauses.forEach { cl ->
                    checkExpr(cl.iterable, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
                    collectAssignedNames(cl.target, cDef)
                    cl.filters.forEach { checkExpr(it, line, cDef, condOnlyAssigned, usedSources, out, globalDefs) }
                }
                checkExpr(expr.expr, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
            }
            is PyExpr.DictComp -> {
                val cDef = HashSet(definitelyAssigned)
                expr.clauses.forEach { cl ->
                    checkExpr(cl.iterable, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
                    collectAssignedNames(cl.target, cDef)
                    cl.filters.forEach { checkExpr(it, line, cDef, condOnlyAssigned, usedSources, out, globalDefs) }
                }
                checkExpr(expr.keyExpr, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
                checkExpr(expr.valExpr, line, cDef, condOnlyAssigned, usedSources, out, globalDefs)
            }
            is PyExpr.Lambda -> {
                val lDef = HashSet(definitelyAssigned)
                expr.params.forEach { p ->
                    p.defaultExpr?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                    lDef.add(p.name)
                }
                checkExpr(expr.body, line, lDef, HashMap(), usedSources, out, globalDefs)
            }
            is PyExpr.Unary -> checkExpr(expr.operand, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
            is PyExpr.Binary -> {
                checkExpr(expr.left, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                checkExpr(expr.right, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                if (expr.op in setOf("/", "//", "%") && expr.right is PyExpr.NumLit && expr.right.value == 0.0) {
                    out.add(
                        Diagnostic(
                            line, 1, Severity.WARNING,
                            "0 se division/modulo (ZeroDivisionError) ho sakta hai.",
                            hint = "Denominator ko 0 se pehle check karein."
                        )
                    )
                }
            }
            is PyExpr.CompareChain -> {
                checkExpr(expr.first, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                expr.comparisons.forEach { checkExpr(it.second, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
            }
            is PyExpr.Ternary -> {
                checkExpr(expr.cond, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                checkExpr(expr.thenExpr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                checkExpr(expr.elseExpr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
            }
            is PyExpr.Attr -> checkExpr(expr.obj, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
            is PyExpr.Index -> {
                checkExpr(expr.obj, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                checkExpr(expr.index, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
            }
            is PyExpr.Slice -> {
                checkExpr(expr.obj, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                expr.start?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                expr.stop?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
                expr.step?.let { checkExpr(it, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs) }
            }
            is PyExpr.Call -> {
                val callee = expr.callee
                if (callee is PyExpr.Attr && callee.obj is PyExpr.SetLit && callee.name !in SET_VALID_METHODS) {
                    out.add(
                        Diagnostic(
                            line, 1, Severity.ERROR,
                            "Set literal {...} par '.${callee.name}()' method nahi hota.",
                            hint = "Shayad aapne Python code me galti se {tokens['...']} likh diya — curly braces { } hata kar tokens['...'] likhein."
                        )
                    )
                }
                if (callee is PyExpr.Var && callee.name == "isinstance" && expr.args.isNotEmpty()) {
                    val firstArg = (expr.args[0] as? PyCallArg.Positional)?.expr
                    if (firstArg is PyExpr.SetLit) {
                        out.add(
                            Diagnostic(
                                line, 1, Severity.WARNING,
                                "isinstance({...}, ...) galat hai — curly braces ek set banate hain, token value nahi.",
                                hint = "Curly braces { } hata dein: isinstance(tokens['key'], str)."
                            )
                        )
                    }
                }
                checkExpr(callee, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                expr.args.forEach { arg ->
                    when (arg) {
                        is PyCallArg.Positional -> checkExpr(arg.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                        is PyCallArg.Keyword -> checkExpr(arg.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                        is PyCallArg.Star -> checkExpr(arg.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                        is PyCallArg.DoubleStar -> checkExpr(arg.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
                    }
                }
            }
        }
    }

    private fun checkSeqElem(
        el: SeqElem,
        line: Int,
        definitelyAssigned: Set<String>,
        condOnlyAssigned: Map<String, Int>,
        usedSources: MutableMap<String, Int>,
        out: MutableList<Diagnostic>,
        globalDefs: Set<String>
    ) {
        when (el) {
            is SeqElem.Item -> checkExpr(el.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
            is SeqElem.Star -> checkExpr(el.expr, line, definitelyAssigned, condOnlyAssigned, usedSources, out, globalDefs)
        }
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

    private fun syntaxHintFor(msg: String): String = when {
        msg.contains("operator", ignoreCase = true) || msg.contains("missing", ignoreCase = true) ->
            "Do values ya strings ko jodne ke liye beech me '+' lagayein (jaise '\\n' + fdre)."
        msg.contains("Shuru ki line", ignoreCase = true) ->
            "Pehli line ke aage se extra space hata dein."
        msg.contains("':' expected", ignoreCase = true) ->
            "if / elif / else / for / while / def line ke end me ':' lagayein."
        msg.contains("f-string {} khali", ignoreCase = true) ->
            "f-string ke {} ke andar variable ya expression likhein."
        msg.contains("single '}'", ignoreCase = true) ->
            "Literal '}' dikhane ke liye '}}' likhein."
        else -> ""
    }
}
