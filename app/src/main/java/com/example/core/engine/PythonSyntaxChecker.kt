package com.example.core.engine

import com.example.core.engine.PythonSyntaxSpecs.BUILTIN_SIGNATURES
import com.example.core.engine.PythonSyntaxSpecs.DICT_STATIC_METHODS
import com.example.core.engine.PythonSyntaxSpecs.FIXED_SCHEMA_KEYS
import com.example.core.engine.PythonSyntaxSpecs.IMMUTABLE_SUBSCRIPT_TYPES
import com.example.core.engine.PythonSyntaxSpecs.KNOWN_BUILTINS
import com.example.core.engine.PythonSyntaxSpecs.KNOWN_SOURCES
import com.example.core.engine.PythonSyntaxSpecs.NON_ITERABLE_TYPES
import com.example.core.engine.PythonSyntaxSpecs.NON_SUBSCRIPTABLE_TYPES
import com.example.core.engine.PythonSyntaxSpecs.REGEX_HELPER_NAMES
import com.example.core.engine.PythonSyntaxSpecs.SET_VALID_METHODS
import com.example.core.engine.PythonSyntaxSpecs.inferType
import com.example.core.engine.PythonSyntaxSpecs.mergeTypeMaps
import com.example.core.engine.PythonSyntaxSpecs.methodTableFor

/**
 * Pure-Kotlin offline syntax & semantic diagnostic checker for the Python-Style Token Editor.
 *
 * Uses [PyLexer] and [PyParser] for exact AST syntax validation, then checks builtin/helper/method
 * arity & kwargs, user-defined function arity, static f-string format specs, regex literals,
 * type-aware iteration/indexing/mutability (suppressed inside `try:` blocks), scope rules
 * (`global`/`nonlocal`, `break`/`continue`), unreachable statements, duplicate dict keys
 * (including `bool`/`int` collisions), `meta`/`remarks` schema typos, conditional-only vars,
 * and unselected Data Sources.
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

    private class CheckCtx(
        val inLoop: Boolean,
        val inFunc: Boolean,
        val inTry: Boolean,
        val definitelyAssigned: MutableSet<String>,
        val condOnlyAssigned: MutableMap<String, Int>,
        val envTypes: MutableMap<String, PyStaticType>,
        val defSigs: MutableMap<String, UserDefSig>,
        val enclosingBindings: Set<String>,
        val globalDefs: Set<String>,
        val usedSources: MutableMap<String, Int>,
        val out: MutableList<Diagnostic>
    ) {
        fun copy(
            inLoop: Boolean = this.inLoop,
            inFunc: Boolean = this.inFunc,
            inTry: Boolean = this.inTry,
            definitelyAssigned: MutableSet<String> = HashSet(this.definitelyAssigned),
            condOnlyAssigned: MutableMap<String, Int> = HashMap(this.condOnlyAssigned),
            envTypes: MutableMap<String, PyStaticType> = HashMap(this.envTypes),
            defSigs: MutableMap<String, UserDefSig> = HashMap(this.defSigs),
            enclosingBindings: Set<String> = this.enclosingBindings
        ): CheckCtx = CheckCtx(
            inLoop, inFunc, inTry, definitelyAssigned, condOnlyAssigned,
            envTypes, defSigs, enclosingBindings, globalDefs, usedSources, out
        )
    }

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
        diagnostics.addAll(scanUnsupportedImports(code))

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
        val topDefs = HashMap<String, UserDefSig>()
        ast.forEach { stmt ->
            if (stmt is PyStmt.DefStmt) {
                declaredVars.add(stmt.name)
                topDefs[stmt.name] = UserDefSig.fromParams(stmt.params)
            }
            if (stmt is PyStmt.Assign) stmt.targets.forEach { collectAssignedNames(it, declaredVars) }
        }
        val rootCtx = CheckCtx(
            inLoop = false,
            inFunc = false,
            inTry = false,
            definitelyAssigned = HashSet(cleanParams),
            condOnlyAssigned = HashMap(),
            envTypes = HashMap(),
            defSigs = topDefs,
            enclosingBindings = emptySet(),
            globalDefs = declaredVars,
            usedSources = LinkedHashMap(),
            out = diagnostics
        )
        checkStmtList(ast, rootCtx)

        if (cleanSources.isNotEmpty()) {
            for ((src, ln) in rootCtx.usedSources) {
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
        var inTriple: String? = null
        code.replace("\r\n", "\n").split('\n').forEachIndexed { idx, rawLine ->
            val trimmed = rawLine.trim()
            val activeTriple = inTriple
            if (activeTriple != null) {
                if (rawLine.contains(activeTriple)) inTriple = null
                return@forEachIndexed
            }
            if (trimmed.startsWith("#")) return@forEachIndexed
            if (trimmed.startsWith("\"\"\"") && trimmed.indexOf("\"\"\"", 3) < 0) {
                inTriple = "\"\"\""; return@forEachIndexed
            }
            if (trimmed.startsWith("'''") && trimmed.indexOf("'''", 3) < 0) {
                inTriple = "'''"; return@forEachIndexed
            }
            val m = importRx.find(rawLine)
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
            // Track triple-quote toggle opened later on the same line
            var i = 0
            while (i + 2 < rawLine.length) {
                val tri = rawLine.substring(i, i + 3)
                if (tri == "\"\"\"" || tri == "'''") {
                    if (inTriple == null) inTriple = tri else if (inTriple == tri) inTriple = null
                    i += 3; continue
                }
                i++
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
            when {
                Regex("""^(?:if|elif|while)\s+[^:=]+=\s*[^=]""").containsMatchIn(stripped) &&
                    !stripped.contains("==") && !stripped.contains("!=") && !stripped.contains("<=") && !stripped.contains(">=") -> {
                    out.add(Diagnostic(lineNo, 1, Severity.ERROR, "Comparison ke liye single '=' nahi, '==' use karein.", "Example: if x == 1:"))
                }
                Regex("""^(?:if|elif|else|for|while|def|try|except|finally)\b""").containsMatchIn(stripped) &&
                    !stripped.endsWith(":") && !stripped.contains(":") -> {
                    out.add(Diagnostic(lineNo, stripped.length + 1, Severity.ERROR, "Line ke end me ':' missing hai.", "Block header ke baad ':' lagayein."))
                }
                stripped.contains("&&") || stripped.contains("||") -> {
                    out.add(Diagnostic(lineNo, 1, Severity.ERROR, "'&&'/'||' Python me invalid hai — 'and'/'or' use karein."))
                }
                stripped.contains("===") || stripped.contains("!==") -> {
                    out.add(Diagnostic(lineNo, 1, Severity.ERROR, "'==='/'!==' Python me invalid hai — '=='/'!=' use karein."))
                }
                Regex("""\+\+|--""").containsMatchIn(stripped) -> {
                    out.add(Diagnostic(lineNo, 1, Severity.ERROR, "'++'/'--' Python me invalid hai — '+= 1' ya '-= 1' use karein."))
                }
                rawLine.startsWith(stripped) && (stripped == "break" || stripped == "continue") -> {
                    out.add(Diagnostic(lineNo, 1, Severity.ERROR, "'$stripped' loop ke bahar use nahi ho sakta."))
                }
                rawLine.startsWith(stripped) && Regex("""^(?:elif\b|else\s*:|except\b|finally\s*:)""").containsMatchIn(stripped) -> {
                    out.add(Diagnostic(lineNo, 1, Severity.ERROR, "Matching 'if'/'try' block ke bina '${stripped.substringBefore(' ').substringBefore(':')}' valid nahi hai."))
                }
            }
        }
    }

    private fun checkStmtList(stmts: List<PyStmt>, ctx: CheckCtx) {
        val globalsHere = HashSet<String>()
        val nonlocalsHere = HashSet<String>()
        for (stmt in stmts) {
            if (stmt is PyStmt.GlobalStmt) {
                for (n in stmt.names) {
                    globalsHere.add(n)
                    if (n in nonlocalsHere) {
                        ctx.out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "'$n' ek hi scope me global aur nonlocal dono nahi ho sakta."))
                    }
                }
            } else if (stmt is PyStmt.NonlocalStmt) {
                for (n in stmt.names) {
                    nonlocalsHere.add(n)
                    if (n in globalsHere) {
                        ctx.out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "'$n' ek hi scope me nonlocal aur global dono nahi ho sakta."))
                    }
                }
            }
        }

        var terminatedAt = -1
        for ((idx, stmt) in stmts.withIndex()) {
            if (terminatedAt >= 0 && stmt !is PyStmt.PassStmt) {
                ctx.out.add(
                    Diagnostic(
                        stmt.line, 1, Severity.WARNING,
                        "Unreachable code — line $terminatedAt ke return/break/continue/raise ke baad ye line kabhi run nahi hogi.",
                        hint = "Dead line hata dein ya flow check karein."
                    )
                )
                terminatedAt = -1 // warn once per unreachable block
            }
            checkStmt(stmt, ctx)
            if (terminatedAt < 0 && idx < stmts.lastIndex && isTerminator(stmt)) {
                terminatedAt = stmt.line
            }
        }
    }

    private fun checkStmt(stmt: PyStmt, ctx: CheckCtx) {
        when (stmt) {
            is PyStmt.BreakStmt -> if (!ctx.inLoop) {
                ctx.out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "'break' sirf for/while loop ke andar use ho sakta hai."))
            }
            is PyStmt.ContinueStmt -> if (!ctx.inLoop) {
                ctx.out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "'continue' sirf for/while loop ke andar use ho sakta hai."))
            }
            is PyStmt.NonlocalStmt -> {
                if (!ctx.inFunc) {
                    ctx.out.add(Diagnostic(stmt.line, 1, Severity.ERROR, "Top-level par 'nonlocal' use nahi ho sakta — 'def' ke andar likhein."))
                } else {
                    for (n in stmt.names) {
                        if (n !in ctx.enclosingBindings) {
                            ctx.out.add(
                                Diagnostic(
                                    stmt.line, 1, Severity.ERROR,
                                    "Enclosing function me nonlocal variable '$n' nahi mila.",
                                    hint = "Bahar ke 'def' me '$n = ...' define karein ya 'global $n' use karein."
                                )
                            )
                        }
                        ctx.definitelyAssigned.add(n)
                    }
                }
            }
            is PyStmt.GlobalStmt -> stmt.names.forEach { ctx.definitelyAssigned.add(it) }
            is PyStmt.PassStmt -> Unit
            is PyStmt.ExprStmt -> checkExpr(stmt.expr, stmt.line, ctx)
            is PyStmt.ReturnStmt -> stmt.value?.let { checkExpr(it, stmt.line, ctx) }
            is PyStmt.RaiseStmt -> stmt.expr?.let { checkExpr(it, stmt.line, ctx) }
            is PyStmt.AssertStmt -> {
                checkExpr(stmt.cond, stmt.line, ctx)
                stmt.msg?.let { checkExpr(it, stmt.line, ctx) }
            }
            is PyStmt.DelStmt -> stmt.targets.forEach { checkTarget(it, stmt.line, ctx, isWrite = true) }
            is PyStmt.Assign -> {
                checkExpr(stmt.value, stmt.line, ctx)
                val valType = if (stmt.op == "=") inferType(stmt.value, ctx.envTypes) else PyStaticType.UNKNOWN
                for (t in stmt.targets) {
                    checkTarget(t, stmt.line, ctx, isWrite = true)
                    collectAssignedNames(t, ctx.definitelyAssigned)
                    if (t is PyTarget.Var) {
                        ctx.condOnlyAssigned.remove(t.name)
                        if (stmt.op == "=") {
                            ctx.envTypes[t.name] = valType
                            if (stmt.value !is PyExpr.Var || stmt.value.name !in ctx.defSigs) ctx.defSigs.remove(t.name)
                        } else {
                            ctx.envTypes[t.name] = PyStaticType.UNKNOWN
                        }
                    } else if (t is PyTarget.TupleTarget) {
                        val names = HashSet<String>()
                        collectAssignedNames(t, names)
                        names.forEach {
                            ctx.condOnlyAssigned.remove(it)
                            ctx.envTypes[it] = PyStaticType.UNKNOWN
                            ctx.defSigs.remove(it)
                        }
                    }
                }
            }
            is PyStmt.IfStmt -> checkIfStmt(stmt, ctx)
            is PyStmt.ForStmt -> {
                checkExpr(stmt.iterable, stmt.line, ctx)
                checkIterable(stmt.iterable, stmt.line, ctx, "for loop")
                val bCtx = ctx.copy(inLoop = true)
                collectAssignedNames(stmt.target, bCtx.definitelyAssigned)
                val targetNames = HashSet<String>()
                collectAssignedNames(stmt.target, targetNames)
                targetNames.forEach { bCtx.envTypes[it] = PyStaticType.UNKNOWN; bCtx.condOnlyAssigned.remove(it) }
                checkStmtList(stmt.body, bCtx)
                if (stmt.elseBody.isNotEmpty()) checkStmtList(stmt.elseBody, ctx.copy())
            }
            is PyStmt.WhileStmt -> {
                checkExpr(stmt.cond, stmt.line, ctx)
                checkStmtList(stmt.body, ctx.copy(inLoop = true))
                if (stmt.elseBody.isNotEmpty()) checkStmtList(stmt.elseBody, ctx.copy())
            }
            is PyStmt.TryStmt -> {
                val tCtx = ctx.copy(inTry = true)
                checkStmtList(stmt.tryBody, tCtx)
                val branchAssigned = ArrayList<Set<String>>()
                val branchTypes = ArrayList<Map<String, PyStaticType>>()
                if (!alwaysTerminates(stmt.tryBody)) {
                    branchAssigned.add(tCtx.definitelyAssigned)
                    branchTypes.add(tCtx.envTypes)
                }
                for (h in stmt.handlers) {
                    val hCtx = ctx.copy()
                    h.alias?.let { hCtx.definitelyAssigned.add(it); hCtx.envTypes[it] = PyStaticType.UNKNOWN }
                    checkStmtList(h.body, hCtx)
                    if (!alwaysTerminates(h.body)) {
                        branchAssigned.add(hCtx.definitelyAssigned)
                        branchTypes.add(hCtx.envTypes)
                    }
                }
                if (stmt.elseBody.isNotEmpty()) {
                    val eCtx = ctx.copy(definitelyAssigned = HashSet(tCtx.definitelyAssigned), envTypes = HashMap(tCtx.envTypes))
                    checkStmtList(stmt.elseBody, eCtx)
                    if (!alwaysTerminates(stmt.elseBody)) {
                        branchAssigned.add(eCtx.definitelyAssigned)
                        branchTypes.add(eCtx.envTypes)
                    }
                }
                if (branchAssigned.isNotEmpty()) {
                    val common = branchAssigned.reduce { a, b -> a.intersect(b) }
                    for (v in common) {
                        ctx.definitelyAssigned.add(v)
                        ctx.condOnlyAssigned.remove(v)
                    }
                    val merged = mergeTypeMaps(branchTypes)
                    for ((k, v) in merged) if (k in ctx.definitelyAssigned) ctx.envTypes[k] = v
                }
                if (stmt.finallyBody.isNotEmpty()) {
                    val finCtx = ctx.copy()
                    checkStmtList(stmt.finallyBody, finCtx)
                    for (v in finCtx.definitelyAssigned) {
                        ctx.definitelyAssigned.add(v)
                        ctx.condOnlyAssigned.remove(v)
                    }
                }
            }
            is PyStmt.DefStmt -> {
                val fEnclosing = HashSet(ctx.enclosingBindings)
                if (ctx.inFunc) fEnclosing.addAll(ctx.definitelyAssigned)
                val fDef = HashSet(ctx.definitelyAssigned)
                val fTypes = HashMap(ctx.envTypes)
                val fDefs = HashMap(ctx.defSigs)
                val sig = UserDefSig.fromParams(stmt.params)
                ctx.defSigs[stmt.name] = sig
                fDefs[stmt.name] = sig
                ctx.definitelyAssigned.add(stmt.name)
                fDef.add(stmt.name)
                stmt.params.forEach { p ->
                    p.defaultExpr?.let { checkExpr(it, stmt.line, ctx) }
                    fDef.add(p.name)
                    fTypes[p.name] = PyStaticType.UNKNOWN
                    fDefs.remove(p.name)
                }
                // Pre-scan nested defs inside function body for mutual/forward refs
                val localBound = HashSet<String>()
                stmt.body.forEach { s ->
                    if (s is PyStmt.DefStmt) { fDef.add(s.name); fDefs[s.name] = UserDefSig.fromParams(s.params); localBound.add(s.name) }
                    if (s is PyStmt.Assign) s.targets.forEach { collectAssignedNames(it, localBound) }
                }
                val fCtx = CheckCtx(
                    inLoop = false, inFunc = true, inTry = false,
                    definitelyAssigned = fDef, condOnlyAssigned = HashMap(),
                    envTypes = fTypes, defSigs = fDefs,
                    enclosingBindings = fEnclosing,
                    globalDefs = ctx.globalDefs, usedSources = ctx.usedSources, out = ctx.out
                )
                checkStmtList(stmt.body, fCtx)
            }
        }
    }

    private fun checkIfStmt(stmt: PyStmt.IfStmt, ctx: CheckCtx) {
        val branchAssigned = ArrayList<Set<String>>()
        val branchTypes = ArrayList<Map<String, PyStaticType>>()
        val branchTerminates = ArrayList<Boolean>()
        for ((cond, body) in stmt.branches) {
            checkExpr(cond, stmt.line, ctx)
            val bCtx = ctx.copy()
            checkStmtList(body, bCtx)
            branchAssigned.add(bCtx.definitelyAssigned)
            branchTypes.add(bCtx.envTypes)
            branchTerminates.add(alwaysTerminates(body))
            for (v in bCtx.definitelyAssigned) {
                if (v !in ctx.definitelyAssigned && v !in ctx.condOnlyAssigned) {
                    ctx.condOnlyAssigned[v] = stmt.line
                }
            }
        }
        if (stmt.elseBody.isNotEmpty()) {
            val eCtx = ctx.copy()
            checkStmtList(stmt.elseBody, eCtx)
            branchAssigned.add(eCtx.definitelyAssigned)
            branchTypes.add(eCtx.envTypes)
            branchTerminates.add(alwaysTerminates(stmt.elseBody))
            for (v in eCtx.definitelyAssigned) {
                if (v !in ctx.definitelyAssigned && v !in ctx.condOnlyAssigned) {
                    ctx.condOnlyAssigned[v] = stmt.line
                }
            }
            val liveIdx = branchTerminates.indices.filter { !branchTerminates[it] }
            if (liveIdx.isNotEmpty()) {
                val common = liveIdx.map { branchAssigned[it] }.reduce { a, b -> a.intersect(b) }
                for (v in common) {
                    ctx.definitelyAssigned.add(v)
                    ctx.condOnlyAssigned.remove(v)
                }
                val merged = mergeTypeMaps(liveIdx.map { branchTypes[it] })
                for ((k, v) in merged) if (k in ctx.definitelyAssigned) ctx.envTypes[k] = v
            }
        } else {
            // Conditional branch may or may not run -> widen modified vars to UNKNOWN
            for (bt in branchTypes) {
                for ((k, v) in bt) {
                    if (ctx.envTypes[k] != v) ctx.envTypes[k] = PyStaticType.UNKNOWN
                }
            }
        }
    }

    private fun isTerminator(stmt: PyStmt): Boolean =
        stmt is PyStmt.ReturnStmt || stmt is PyStmt.RaiseStmt || stmt is PyStmt.BreakStmt || stmt is PyStmt.ContinueStmt

    private fun alwaysTerminates(stmts: List<PyStmt>): Boolean {
        val last = stmts.lastOrNull() ?: return false
        return isTerminator(last)
    }

    private fun collectAssignedNames(target: PyTarget, out: MutableSet<String>) {
        when (target) {
            is PyTarget.Var -> out.add(target.name)
            is PyTarget.TupleTarget -> target.targets.forEach { collectAssignedNames(it, out) }
            else -> Unit
        }
    }

    private fun checkTarget(target: PyTarget, line: Int, ctx: CheckCtx, isWrite: Boolean) {
        when (target) {
            is PyTarget.Var -> Unit
            is PyTarget.Index -> {
                checkExpr(target.obj, line, ctx)
                checkExpr(target.index, line, ctx)
                if (isWrite && !ctx.inTry) {
                    val objType = inferType(target.obj, ctx.envTypes)
                    if (objType in IMMUTABLE_SUBSCRIPT_TYPES) {
                        ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'${objType.displayName}' immutable hai — item assign/delete nahi ho sakta (TypeError)."))
                    }
                }
            }
            is PyTarget.Slice -> {
                checkExpr(target.obj, line, ctx)
                target.start?.let { checkExpr(it, line, ctx) }
                target.stop?.let { checkExpr(it, line, ctx) }
                target.step?.let { checkExpr(it, line, ctx) }
                if (isWrite && !ctx.inTry) {
                    val objType = inferType(target.obj, ctx.envTypes)
                    if (objType in IMMUTABLE_SUBSCRIPT_TYPES) {
                        ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'${objType.displayName}' immutable hai — slice assign/delete nahi ho sakta (TypeError)."))
                    }
                }
            }
            is PyTarget.TupleTarget -> target.targets.forEach { checkTarget(it, line, ctx, isWrite) }
        }
    }

    private fun checkIterable(expr: PyExpr, line: Int, ctx: CheckCtx, contextName: String) {
        if (ctx.inTry) return
        val t = inferType(expr, ctx.envTypes)
        if (t in NON_ITERABLE_TYPES) {
            ctx.out.add(
                Diagnostic(
                    line, 1, Severity.ERROR,
                    "'${t.displayName}' iterable nahi hai ($contextName me loop nahi chal sakta).",
                    hint = "list, tuple, str, dict, set ya range(...) use karein."
                )
            )
        }
    }

    private fun checkUnhashableKey(expr: PyExpr, line: Int, ctx: CheckCtx, where: String) {
        if (ctx.inTry) return
        val bad = when (expr) {
            is PyExpr.ListLit, is PyExpr.ListComp -> "list"
            is PyExpr.DictLit, is PyExpr.DictComp -> "dict"
            is PyExpr.SetLit, is PyExpr.SetComp -> "set"
            is PyExpr.TupleLit -> if (expr.elements.any { it is SeqElem.Item && isUnhashableLiteral(it.expr) }) "tuple containing unhashable" else null
            else -> null
        }
        if (bad != null) {
            ctx.out.add(
                Diagnostic(
                    line, 1, Severity.ERROR,
                    "Unhashable type '$bad' $where me key/element nahi ban sakta (TypeError).",
                    hint = "tuple, str, int ya frozenset use karein."
                )
            )
        }
    }

    private fun isUnhashableLiteral(expr: PyExpr): Boolean = when (expr) {
        is PyExpr.ListLit, is PyExpr.ListComp, is PyExpr.DictLit, is PyExpr.DictComp, is PyExpr.SetLit, is PyExpr.SetComp -> true
        is PyExpr.TupleLit -> expr.elements.any { it is SeqElem.Item && isUnhashableLiteral(it.expr) }
        else -> false
    }

    private fun dictKeyToken(k: PyExpr): Pair<String, String>? = when (k) {
        is PyExpr.StrLit -> "s:${k.value}" to k.value
        is PyExpr.BoolLit -> "n:${if (k.value) "1" else "0"}" to if (k.value) "True" else "False"
        is PyExpr.NumLit -> {
            val norm = if (k.value.isFinite() && k.value == kotlin.math.floor(k.value) && kotlin.math.abs(k.value) <= Long.MAX_VALUE.toDouble()) {
                k.value.toLong().toString()
            } else k.value.toString()
            "n:$norm" to norm
        }
        PyExpr.NoneLit -> "none" to "None"
        else -> null
    }

    private fun checkExpr(expr: PyExpr, line: Int, ctx: CheckCtx) {
        when (expr) {
            is PyExpr.NumLit, is PyExpr.StrLit, is PyExpr.BoolLit, PyExpr.NoneLit -> Unit
            is PyExpr.Var -> checkVarRef(expr.name, line, ctx)
            is PyExpr.FStrLit -> expr.parts.forEach { p ->
                if (p is FStrPart.Expr) {
                    val pLine = p.line.takeIf { it > 0 } ?: line
                    if (p.formatSpecExpr == null && p.formatSpec.isNotEmpty() && !isValidPyFormatSpec(p.formatSpec)) {
                        ctx.out.add(
                            Diagnostic(
                                pLine, 1, Severity.ERROR,
                                "Invalid f-string format specifier ':${p.formatSpec}'.",
                                hint = "Examples: :.2f, :04d, :>10s, :,d"
                            )
                        )
                    }
                    checkExpr(p.expr, pLine, ctx)
                    p.formatSpecExpr?.let { checkExpr(it, pLine, ctx) }
                }
            }
            is PyExpr.ListLit -> expr.elements.forEach { checkSeqElem(it, line, ctx) }
            is PyExpr.TupleLit -> expr.elements.forEach { checkSeqElem(it, line, ctx) }
            is PyExpr.SetLit -> expr.elements.forEach { el ->
                checkSeqElem(el, line, ctx)
                if (el is SeqElem.Item) checkUnhashableKey(el.expr, line, ctx, "set")
            }
            is PyExpr.DictLit -> {
                val seenKeys = HashSet<String>()
                for (entry in expr.entries) {
                    when (entry) {
                        is DictElem.Entry -> {
                            checkUnhashableKey(entry.key, line, ctx, "dict")
                            val tok = dictKeyToken(entry.key)
                            if (tok != null && !seenKeys.add(tok.first)) {
                                ctx.out.add(
                                    Diagnostic(
                                        line, 1, Severity.WARNING,
                                        "Dict me duplicate key '${tok.second}' hai (True==1, False==0 bhi collision hai).",
                                        hint = "Duplicate key se pehli value overwrite ho jati hai."
                                    )
                                )
                            }
                            checkExpr(entry.key, line, ctx)
                            checkExpr(entry.value, line, ctx)
                        }
                        is DictElem.Unpack -> checkExpr(entry.expr, line, ctx)
                    }
                }
            }
            is PyExpr.ListComp -> checkComp(expr.clauses, listOf(expr.expr), line, ctx)
            is PyExpr.SetComp -> {
                checkComp(expr.clauses, listOf(expr.expr), line, ctx)
                checkUnhashableKey(expr.expr, line, ctx, "set comprehension")
            }
            is PyExpr.DictComp -> {
                checkComp(expr.clauses, listOf(expr.keyExpr, expr.valExpr), line, ctx)
                checkUnhashableKey(expr.keyExpr, line, ctx, "dict comprehension")
            }
            is PyExpr.Lambda -> {
                val lCtx = ctx.copy()
                expr.params.forEach { p ->
                    p.defaultExpr?.let { checkExpr(it, line, ctx) }
                    lCtx.definitelyAssigned.add(p.name)
                    lCtx.envTypes[p.name] = PyStaticType.UNKNOWN
                    lCtx.defSigs.remove(p.name)
                }
                checkExpr(expr.body, line, lCtx)
            }
            is PyExpr.Unary -> checkExpr(expr.operand, line, ctx)
            is PyExpr.Binary -> {
                checkExpr(expr.left, line, ctx)
                checkExpr(expr.right, line, ctx)
                if (expr.op in setOf("/", "//", "%") && expr.right is PyExpr.NumLit && expr.right.value == 0.0) {
                    ctx.out.add(
                        Diagnostic(line, 1, Severity.WARNING, "0 se division/modulo (ZeroDivisionError) ho sakta hai.", "Denominator ko 0 se pehle check karein.")
                    )
                }
            }
            is PyExpr.CompareChain -> {
                checkExpr(expr.first, line, ctx)
                expr.comparisons.forEach { checkExpr(it.second, line, ctx) }
            }
            is PyExpr.Ternary -> {
                checkExpr(expr.cond, line, ctx)
                checkExpr(expr.thenExpr, line, ctx)
                checkExpr(expr.elseExpr, line, ctx)
            }
            is PyExpr.Attr -> checkExpr(expr.obj, line, ctx)
            is PyExpr.Index -> {
                checkExpr(expr.obj, line, ctx)
                checkExpr(expr.index, line, ctx)
                if (!ctx.inTry) {
                    val objType = inferType(expr.obj, ctx.envTypes)
                    if (objType in NON_SUBSCRIPTABLE_TYPES) {
                        ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'${objType.displayName}' par indexing [i] nahi ho sakta (TypeError)."))
                    }
                }
                checkFixedSchemaKey(expr.obj, expr.index, line, ctx)
            }
            is PyExpr.Slice -> {
                checkExpr(expr.obj, line, ctx)
                expr.start?.let { checkExpr(it, line, ctx) }
                expr.stop?.let { checkExpr(it, line, ctx) }
                expr.step?.let { checkExpr(it, line, ctx) }
                if (!ctx.inTry) {
                    val objType = inferType(expr.obj, ctx.envTypes)
                    if (objType in NON_SUBSCRIPTABLE_TYPES) {
                        ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'${objType.displayName}' par slicing [a:b] nahi ho sakta (TypeError)."))
                    }
                }
            }
            is PyExpr.Call -> checkCall(expr, line, ctx)
        }
    }

    private fun checkVarRef(name: String, line: Int, ctx: CheckCtx) {
        if (name in ctx.condOnlyAssigned && name !in ctx.definitelyAssigned) {
            ctx.out.add(
                Diagnostic(
                    line, 1, Severity.WARNING,
                    "'$name' sirf 'if' block ke andar assign hua hai — shart False hone par NameError aa sakta hai.",
                    hint = "Pehle '$name = \"\"' ya else branch me default value dein."
                )
            )
        } else if (name in KNOWN_SOURCES && name !in ctx.definitelyAssigned) {
            ctx.usedSources.putIfAbsent(name, line)
        } else if (name !in ctx.definitelyAssigned && name !in KNOWN_BUILTINS && name !in KNOWN_SOURCES && name !in ctx.globalDefs) {
            ctx.out.add(
                Diagnostic(
                    line, 1, Severity.WARNING,
                    "Unknown variable '$name' — pehle define nahi kiya gaya (NameError aa sakta hai).",
                    hint = "Spelling check karein ya pehle '$name = ...' assign karein."
                )
            )
        }
    }

    private fun checkComp(clauses: List<PyCompClause>, bodyExprs: List<PyExpr>, line: Int, ctx: CheckCtx) {
        val cCtx = ctx.copy()
        clauses.forEach { cl ->
            checkExpr(cl.iterable, line, cCtx)
            checkIterable(cl.iterable, line, cCtx, "comprehension")
            val targetNames = HashSet<String>()
            collectAssignedNames(cl.target, targetNames)
            targetNames.forEach {
                cCtx.definitelyAssigned.add(it)
                cCtx.envTypes[it] = PyStaticType.UNKNOWN
                cCtx.defSigs.remove(it)
            }
            cl.filters.forEach { checkExpr(it, line, cCtx) }
        }
        bodyExprs.forEach { checkExpr(it, line, cCtx) }
    }

    private fun checkCall(expr: PyExpr.Call, line: Int, ctx: CheckCtx) {
        val callee = expr.callee
        val hasStar = expr.args.any { it is PyCallArg.Star || it is PyCallArg.DoubleStar }
        val posCount = expr.args.count { it is PyCallArg.Positional }
        val kwNames = expr.args.mapNotNull { (it as? PyCallArg.Keyword)?.name }

        if (callee is PyExpr.Attr && callee.obj is PyExpr.SetLit && callee.name !in SET_VALID_METHODS) {
            ctx.out.add(
                Diagnostic(
                    line, 1, Severity.ERROR,
                    "Set literal {...} par '.${callee.name}()' method nahi hota.",
                    hint = "Shayad aapne Python code me galti se {tokens['...']} likh diya — curly braces { } hata kar tokens['...'] likhein."
                )
            )
        } else if (callee is PyExpr.Attr) {
            if (callee.obj is PyExpr.Var && callee.obj.name == "dict" && callee.obj.name !in ctx.definitelyAssigned) {
                val sig = DICT_STATIC_METHODS[callee.name]
                if (sig != null) {
                    if (!hasStar) checkCallSig("dict.${callee.name}", sig, posCount, kwNames, line, ctx)
                } else if (!ctx.inTry) {
                    ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'dict' par '.${callee.name}()' static method nahi hota."))
                }
            } else {
                val objType = inferType(callee.obj, ctx.envTypes)
                val table = methodTableFor(objType)
                if (table != null && !ctx.inTry) {
                    val sig = table[callee.name]
                    if (sig == null) {
                        val hint = if (objType == PyStaticType.FROZENSET) "frozenset immutable hai — set() use karein." else ""
                        ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'${objType.displayName}' par '.${callee.name}()' method nahi hota (AttributeError).", hint))
                    } else if (!hasStar) {
                        checkCallSig("${objType.displayName}.${callee.name}", sig, posCount, kwNames, line, ctx)
                    }
                }
                if (callee.name == "get" && expr.args.isNotEmpty()) {
                    val keyExpr = (expr.args[0] as? PyCallArg.Positional)?.expr
                    if (keyExpr != null) checkFixedSchemaKey(callee.obj, keyExpr, line, ctx)
                }
            }
        } else if (callee is PyExpr.Var) {
            val name = callee.name
            if (name == "isinstance" && expr.args.isNotEmpty()) {
                val firstArg = (expr.args[0] as? PyCallArg.Positional)?.expr
                if (firstArg is PyExpr.SetLit) {
                    ctx.out.add(
                        Diagnostic(
                            line, 1, Severity.WARNING,
                            "isinstance({...}, ...) galat hai — curly braces ek set banate hain, token value nahi.",
                            hint = "Curly braces { } hata dein: isinstance(tokens['key'], str)."
                        )
                    )
                }
            }
            if (name in REGEX_HELPER_NAMES) {
                val patExpr = (expr.args.firstOrNull() as? PyCallArg.Positional)?.expr
                if (patExpr is PyExpr.StrLit) {
                    val err = runCatching { Regex(patExpr.value) }.exceptionOrNull()
                    if (err != null) {
                        ctx.out.add(
                            Diagnostic(
                                line, 1, Severity.ERROR,
                                "Invalid regex pattern in '$name(...)': ${err.message?.substringBefore('\n') ?: "bad syntax"}.",
                                hint = "Backslash/brackets ko escape ya close karein."
                            )
                        )
                    }
                }
            }
            if (!hasStar) {
                val userSig = ctx.defSigs[name]
                val builtinSig = BUILTIN_SIGNATURES[name]
                if (userSig != null) {
                    checkUserDefCall(name, userSig, posCount, kwNames, line, ctx)
                } else if (builtinSig != null && name !in ctx.definitelyAssigned) {
                    checkCallSig(name, builtinSig, posCount, kwNames, line, ctx)
                }
            }
        }

        checkExpr(callee, line, ctx)
        expr.args.forEach { arg ->
            when (arg) {
                is PyCallArg.Positional -> checkExpr(arg.expr, line, ctx)
                is PyCallArg.Keyword -> checkExpr(arg.expr, line, ctx)
                is PyCallArg.Star -> checkExpr(arg.expr, line, ctx)
                is PyCallArg.DoubleStar -> checkExpr(arg.expr, line, ctx)
            }
        }
    }

    private fun checkCallSig(
        label: String,
        sig: CallSig,
        posCount: Int,
        kwNames: List<String>,
        line: Int,
        ctx: CheckCtx
    ) {
        if (posCount < sig.minArgs) {
            ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$label()' me kam se kam ${sig.minArgs} argument chahiye (mile: $posCount)."))
        } else if (posCount > sig.maxArgs) {
            ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$label()' me maximum ${sig.maxArgs} argument allowed hain (mile: $posCount)."))
        }
        if (!sig.anyKwargs) {
            for (kw in kwNames) {
                if (kw !in sig.allowedKwargs) {
                    val hint = if (sig.allowedKwargs.isEmpty()) "Positional argument pass karein." else "Allowed: ${sig.allowedKwargs.joinToString(", ")}"
                    ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$label()' me unexpected keyword argument '$kw='.", hint))
                }
            }
        }
    }

    private fun checkUserDefCall(
        name: String,
        sig: UserDefSig,
        posCount: Int,
        kwNames: List<String>,
        line: Int,
        ctx: CheckCtx
    ) {
        if (!sig.hasVarArg && posCount > sig.maxPosArgs) {
            ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$name()' me maximum ${sig.maxPosArgs} positional argument allowed hain (mile: $posCount)."))
        }
        val kwSet = kwNames.toSet()
        if (!sig.hasKwArg) {
            for (kw in kwSet) {
                if (kw !in sig.paramNames) {
                    ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$name()' me unexpected keyword argument '$kw='."))
                }
            }
        }
        val missingPos = sig.minPosArgs - (posCount + kwNames.count { it in sig.paramNames && it !in sig.kwOnlyNames })
        if (!sig.hasVarArg && missingPos > 0) {
            ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$name()' me $missingPos required argument missing hai."))
        }
        for (req in sig.requiredKwOnly) {
            if (req !in kwSet) {
                ctx.out.add(Diagnostic(line, 1, Severity.ERROR, "'$name()' me required keyword-only argument '$req=' missing hai."))
            }
        }
    }

    private fun checkFixedSchemaKey(obj: PyExpr, keyExpr: PyExpr, line: Int, ctx: CheckCtx) {
        if (obj !is PyExpr.Var || keyExpr !is PyExpr.StrLit) return
        val allowed = FIXED_SCHEMA_KEYS[obj.name] ?: return
        if (keyExpr.value !in allowed) {
            ctx.out.add(
                Diagnostic(
                    line, 1, Severity.WARNING,
                    "'${obj.name}' me '${keyExpr.value}' key nahi hoti (typo ho sakta hai).",
                    hint = "Valid keys: ${allowed.sorted().joinToString(", ")}"
                )
            )
        }
    }

    private fun checkSeqElem(el: SeqElem, line: Int, ctx: CheckCtx) {
        when (el) {
            is SeqElem.Item -> checkExpr(el.expr, line, ctx)
            is SeqElem.Star -> checkExpr(el.expr, line, ctx)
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
        msg.contains("band nahi hua", ignoreCase = true) ->
            "Opening bracket ki line par missing closing bracket ')', ']', ya '}' lagayein."
        msg.contains("leading zero", ignoreCase = true) ->
            "0105 jaise time/code ko quotes me \"0105\" likhein."
        else -> ""
    }
}
