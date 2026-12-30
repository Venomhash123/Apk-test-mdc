package com.example.core.engine

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

internal class PyInterpreter(private val maxSteps: Int) {
    companion object {
        const val MAX_CALL_DEPTH = 64
    }

    private class ReturnSignal(val value: PyVal) : RuntimeException(null, null, false, false)
    private object BreakSignal : RuntimeException(null, null, false, false)
    private object ContinueSignal : RuntimeException(null, null, false, false)
    private class RaiseSignal(val exc: PyVal.ExceptionVal) : RuntimeException(exc.message, null, false, false)

    var stepsUsed: Int = 0
        private set
    private var callDepth: Int = 0
    private var lastException: PyVal.ExceptionVal? = null
    private val printBuffer = StringBuilder()
    private val globalScope = EnvScope()
    private val builtins = HashMap<String, PyVal>()

    init {
        registerBuiltins()
    }

    private fun tick(line: Int = 0) {
        stepsUsed++
        if (stepsUsed > maxSteps) {
            throw ScriptError(
                "Max steps limit ($maxSteps) cross ho gaya — infinite loop check karein.",
                line = line,
                errorType = "RuntimeError"
            )
        }
    }

    fun execute(
        stmts: List<PyStmt>,
        initialVars: Map<String, PyVal>
    ): Pair<String, PyVal?> {
        for ((k, v) in initialVars) globalScope.vars[k] = v
        var lastExprVal: PyVal? = null
        var hasExplicitReturn = false
        var explicitReturnVal: PyVal? = null

        try {
            for (s in stmts) {
                lastExprVal = if (s is PyStmt.ExprStmt) {
                    evalExpr(s.expr, globalScope, s.line)
                } else {
                    execStmt(s, globalScope)
                    null
                }
            }
        } catch (r: ReturnSignal) {
            hasExplicitReturn = true
            explicitReturnVal = r.value
        } catch (rs: RaiseSignal) {
            throw ScriptError("${rs.exc.excType}: ${rs.exc.message}", errorType = rs.exc.excType)
        } catch (_: BreakSignal) {
            throw ScriptError("'break' loop ke bahar use nahi ho sakta", errorType = "SyntaxError")
        } catch (_: ContinueSignal) {
            throw ScriptError("'continue' loop ke bahar use nahi ho sakta", errorType = "SyntaxError")
        }

        val finalVal = when {
            hasExplicitReturn -> explicitReturnVal
            lastExprVal != null && printBuffer.isEmpty() -> lastExprVal
            printBuffer.isNotEmpty() -> {
                val printed = if (printBuffer.endsWith("\n")) printBuffer.substring(0, printBuffer.length - 1) else printBuffer.toString()
                PyVal.StrVal(printed)
            }
            else -> null
        }
        val outStr = when {
            hasExplicitReturn -> finalVal?.toDisplayString() ?: ""
            lastExprVal != null && printBuffer.isEmpty() -> lastExprVal.toDisplayString()
            printBuffer.isNotEmpty() -> finalVal?.toDisplayString() ?: ""
            else -> ""
        }
        return outStr to (finalVal ?: PyVal.StrVal(""))
    }

    private fun execBlock(stmts: List<PyStmt>, env: EnvScope) {
        for (s in stmts) execStmt(s, env)
    }

    private fun execStmt(stmt: PyStmt, env: EnvScope) {
        tick(stmt.line)
        when (stmt) {
            is PyStmt.PassStmt -> Unit
            is PyStmt.BreakStmt -> throw BreakSignal
            is PyStmt.ContinueStmt -> throw ContinueSignal
            is PyStmt.GlobalStmt -> env.globals.addAll(stmt.names)
            is PyStmt.NonlocalStmt -> env.nonlocals.addAll(stmt.names)
            is PyStmt.ExprStmt -> { evalExpr(stmt.expr, env, stmt.line) }
            is PyStmt.ReturnStmt -> {
                val v = stmt.value?.let { evalExpr(it, env, stmt.line) } ?: PyVal.NoneVal
                throw ReturnSignal(v)
            }
            is PyStmt.RaiseStmt -> {
                val exc = when (val e = stmt.expr) {
                    null -> lastException ?: PyVal.ExceptionVal("RuntimeError", "No active exception to re-raise")
                    else -> {
                        val evaluated = evalExpr(e, env, stmt.line)
                        if (evaluated is PyVal.ExceptionVal) evaluated
                        else PyVal.ExceptionVal("RuntimeError", evaluated.toDisplayString())
                    }
                }
                throw RaiseSignal(exc)
            }
            is PyStmt.AssertStmt -> {
                if (!evalExpr(stmt.cond, env, stmt.line).isTruthy()) {
                    val msg = stmt.msg?.let { evalExpr(it, env, stmt.line).toDisplayString() } ?: "Assertion failed"
                    throw RaiseSignal(PyVal.ExceptionVal("AssertionError", msg))
                }
            }
            is PyStmt.Assign -> execAssign(stmt, env)
            is PyStmt.DelStmt -> stmt.targets.forEach { execDelete(it, env, stmt.line) }
            is PyStmt.IfStmt -> {
                for ((cond, body) in stmt.branches) {
                    if (evalExpr(cond, env, stmt.line).isTruthy()) {
                        execBlock(body, env)
                        return
                    }
                }
                if (stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, env)
            }
            is PyStmt.ForStmt -> execFor(stmt, env)
            is PyStmt.WhileStmt -> execWhile(stmt, env)
            is PyStmt.TryStmt -> execTry(stmt, env)
            is PyStmt.DefStmt -> {
                val defaults = HashMap<String, PyVal>()
                for (p in stmt.params) {
                    if (p.defaultExpr != null) defaults[p.name] = evalExpr(p.defaultExpr, env, stmt.line)
                }
                env.set(stmt.name, PyVal.FuncVal(stmt.name, stmt.params, stmt.body, null, env, defaults))
            }
        }
    }

    private fun execAssign(stmt: PyStmt.Assign, env: EnvScope) {
        val rhs = evalExpr(stmt.value, env, stmt.line)
        if (stmt.op == "=") {
            for (target in stmt.targets) assignTarget(target, rhs, env, stmt.line)
        } else {
            val target = stmt.targets.first()
            val cur = readTarget(target, env, stmt.line)
            val baseOp = stmt.op.removeSuffix("=")
            val next = applyAugOrBinary(cur, baseOp, rhs, stmt.line)
            assignTarget(target, next, env, stmt.line)
        }
    }

    private fun applyAugOrBinary(cur: PyVal, op: String, rhs: PyVal, line: Int): PyVal {
        if (op == "+" && cur is PyVal.ListVal && rhs is PyVal.ListVal) {
            cur.items.addAll(rhs.items)
            return cur
        }
        if (op == "|" && cur is PyVal.DictVal && rhs is PyVal.DictVal) {
            cur.entries.putAll(rhs.entries)
            return cur
        }
        return evalBinary(cur, op, rhs, line)
    }

    private fun readTarget(target: PyTarget, env: EnvScope, line: Int): PyVal = when (target) {
        is PyTarget.Var -> env.get(target.name) ?: builtins[target.name]
            ?: throw RaiseSignal(PyVal.ExceptionVal("NameError", "name '${target.name}' is not defined"))
        is PyTarget.Index -> evalIndex(evalExpr(target.obj, env, line), evalExpr(target.index, env, line), line)
        is PyTarget.Slice -> {
            val obj = evalExpr(target.obj, env, line)
            val st = target.start?.let { asLong(evalExpr(it, env, line)).toInt() }
            val sp = target.stop?.let { asLong(evalExpr(it, env, line)).toInt() }
            val step = target.step?.let { asLong(evalExpr(it, env, line)).toInt() } ?: 1
            evalSlice(obj, st, sp, step, line)
        }
        is PyTarget.TupleTarget -> throw ScriptError("Invalid augmented assignment target", line, errorType = "SyntaxError")
    }

    private fun assignTarget(target: PyTarget, value: PyVal, env: EnvScope, line: Int) {
        when (target) {
            is PyTarget.Var -> env.set(target.name, value)
            is PyTarget.Index -> {
                val obj = evalExpr(target.obj, env, line)
                val idx = evalExpr(target.index, env, line)
                when (obj) {
                    is PyVal.ListVal -> {
                        var i = asLong(idx).toInt()
                        if (i < 0) i += obj.items.size
                        if (i !in obj.items.indices) {
                            throw RaiseSignal(PyVal.ExceptionVal("IndexError", "list assignment index out of range"))
                        }
                        obj.items[i] = value
                    }
                    is PyVal.DictVal -> {
                        obj.entries[tryDictKey(idx, line)] = value
                    }
                    else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${obj.typeName}' object does not support item assignment"))
                }
            }
            is PyTarget.Slice -> {
                val obj = evalExpr(target.obj, env, line)
                if (obj !is PyVal.ListVal) {
                    throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${obj.typeName}' object does not support item assignment"))
                }
                val st = target.start?.let { asLong(evalExpr(it, env, line)).toInt() }
                val sp = target.stop?.let { asLong(evalExpr(it, env, line)).toInt() }
                val step = target.step?.let { asLong(evalExpr(it, env, line)).toInt() } ?: 1
                val repl = toPyIterable(value)
                if (step == 1) {
                    val (s, e, _) = normalizeSliceIndices(obj.items.size, st, sp, 1)
                    val endIdx = maxOf(s, e)
                    obj.items.subList(s, endIdx).clear()
                    obj.items.addAll(s, repl)
                } else {
                    val idxs = sliceIndices(obj.items.size, st, sp, step)
                    if (idxs.size != repl.size) {
                        throw RaiseSignal(PyVal.ExceptionVal("ValueError", "attempt to assign sequence of size ${repl.size} to extended slice of size ${idxs.size}"))
                    }
                    for (k in idxs.indices) obj.items[idxs[k]] = repl[k]
                }
            }
            is PyTarget.TupleTarget -> {
                val items = toPyIterable(value)
                val ts = target.targets
                val star = target.starredIndex
                if (star < 0) {
                    if (items.size != ts.size) {
                        throw RaiseSignal(PyVal.ExceptionVal("ValueError", "cannot unpack ${items.size} values into ${ts.size} targets"))
                    }
                    for (i in ts.indices) assignTarget(ts[i], items[i], env, line)
                } else {
                    val needed = ts.size - 1
                    if (items.size < needed) {
                        throw RaiseSignal(PyVal.ExceptionVal("ValueError", "not enough values to unpack (expected at least $needed, got ${items.size})"))
                    }
                    val before = star
                    val after = ts.size - star - 1
                    for (i in 0 until before) assignTarget(ts[i], items[i], env, line)
                    assignTarget(ts[star], PyVal.ListVal(items.subList(before, items.size - after).toMutableList()), env, line)
                    for (i in 0 until after) assignTarget(ts[star + 1 + i], items[items.size - after + i], env, line)
                }
            }
        }
    }

    private fun execDelete(target: PyTarget, env: EnvScope, line: Int) {
        when (target) {
            is PyTarget.Var -> {
                if (!env.delete(target.name)) {
                    throw RaiseSignal(PyVal.ExceptionVal("NameError", "name '${target.name}' is not defined"))
                }
            }
            is PyTarget.Index -> {
                val obj = evalExpr(target.obj, env, line)
                val idx = evalExpr(target.index, env, line)
                when (obj) {
                    is PyVal.ListVal -> {
                        var i = asLong(idx).toInt()
                        if (i < 0) i += obj.items.size
                        if (i !in obj.items.indices) throw RaiseSignal(PyVal.ExceptionVal("IndexError", "list assignment index out of range"))
                        obj.items.removeAt(i)
                    }
                    is PyVal.DictVal -> {
                        val k = tryDictKey(idx, line)
                        if (obj.entries.remove(k) == null) {
                            throw RaiseSignal(PyVal.ExceptionVal("KeyError", idx.toRepr()))
                        }
                    }
                    else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${obj.typeName}' object doesn't support item deletion"))
                }
            }
            is PyTarget.Slice -> {
                val obj = evalExpr(target.obj, env, line)
                if (obj !is PyVal.ListVal) {
                    throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${obj.typeName}' object doesn't support item deletion"))
                }
                val st = target.start?.let { asLong(evalExpr(it, env, line)).toInt() }
                val sp = target.stop?.let { asLong(evalExpr(it, env, line)).toInt() }
                val step = target.step?.let { asLong(evalExpr(it, env, line)).toInt() } ?: 1
                val idxs = sliceIndices(obj.items.size, st, sp, step).sortedDescending()
                for (i in idxs) obj.items.removeAt(i)
            }
            is PyTarget.TupleTarget -> target.targets.forEach { execDelete(it, env, line) }
        }
    }

    private fun execFor(stmt: PyStmt.ForStmt, env: EnvScope) {
        val items = toPyIterable(evalExpr(stmt.iterable, env, stmt.line))
        var broke = false
        for (item in items) {
            tick(stmt.line)
            assignTarget(stmt.target, item, env, stmt.line)
            try {
                execBlock(stmt.body, env)
            } catch (_: BreakSignal) {
                broke = true
                break
            } catch (_: ContinueSignal) {
                continue
            }
        }
        if (!broke && stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, env)
    }

    private fun execWhile(stmt: PyStmt.WhileStmt, env: EnvScope) {
        var broke = false
        while (evalExpr(stmt.cond, env, stmt.line).isTruthy()) {
            tick(stmt.line)
            try {
                execBlock(stmt.body, env)
            } catch (_: BreakSignal) {
                broke = true
                break
            } catch (_: ContinueSignal) {
                continue
            }
        }
        if (!broke && stmt.elseBody.isNotEmpty()) execBlock(stmt.elseBody, env)
    }

    private fun execTry(stmt: PyStmt.TryStmt, env: EnvScope) {
        var thrown: Throwable? = null
        var handled = false
        var caughtExc: PyVal.ExceptionVal? = null
        try {
            execBlock(stmt.tryBody, env)
        } catch (rs: RaiseSignal) {
            caughtExc = rs.exc
        } catch (se: ScriptError) {
            if (se.message?.startsWith("Max steps limit") == true || se.message?.contains("Recursion limit") == true) {
                thrown = se
            } else {
                caughtExc = PyVal.ExceptionVal(se.errorType, se.message ?: se.errorType)
            }
        } catch (ctrl: Throwable) {
            thrown = ctrl
        }

        if (caughtExc != null) {
            val prevExc = lastException
            lastException = caughtExc
            try {
                for (h in stmt.handlers) {
                    val match = h.types.isEmpty() || h.types.any { excMatches(caughtExc.excType, it) }
                    if (match) {
                        handled = true
                        if (h.alias != null) env.set(h.alias, caughtExc)
                        try {
                            execBlock(h.body, env)
                        } catch (ctrl: Throwable) {
                            thrown = ctrl
                        }
                        break
                    }
                }
                if (!handled) thrown = RaiseSignal(caughtExc)
            } finally {
                lastException = prevExc
            }
        } else if (thrown == null && stmt.elseBody.isNotEmpty()) {
            try {
                execBlock(stmt.elseBody, env)
            } catch (ctrl: Throwable) {
                thrown = ctrl
            }
        }

        if (stmt.finallyBody.isNotEmpty()) {
            execBlock(stmt.finallyBody, env)
        }
        if (thrown != null) throw thrown
    }

    private fun excMatches(actual: String, expected: String): Boolean {
        if (actual == expected) return true
        if (expected == "BaseException" || expected == "Exception") return true
        return false
    }

    private fun evalExpr(expr: PyExpr, env: EnvScope, line: Int = 0): PyVal {
        tick(line)
        return when (expr) {
            is PyExpr.NumLit -> if (expr.isInt) PyVal.IntVal(expr.value.toLong()) else PyVal.FloatVal(expr.value)
            is PyExpr.StrLit -> PyVal.StrVal(expr.value)
            is PyExpr.BoolLit -> PyVal.BoolVal(expr.value)
            PyExpr.NoneLit -> PyVal.NoneVal
            is PyExpr.Var -> env.get(expr.name) ?: builtins[expr.name]
                ?: throw RaiseSignal(PyVal.ExceptionVal("NameError", "name '${expr.name}' is not defined"))
            is PyExpr.FStrLit -> evalFString(expr, env)
            is PyExpr.ListLit -> PyVal.ListVal(expandSeqElems(expr.elements, env, line).toMutableList())
            is PyExpr.TupleLit -> PyVal.TupleVal(expandSeqElems(expr.elements, env, line))
            is PyExpr.SetLit -> {
                val set = LinkedHashSet<PyDictKey>()
                for (v in expandSeqElems(expr.elements, env, line)) set.add(tryDictKey(v, line))
                PyVal.SetVal(set, frozen = false)
            }
            is PyExpr.DictLit -> {
                val map = LinkedHashMap<PyDictKey, PyVal>()
                for (entry in expr.entries) {
                    when (entry) {
                        is DictElem.Entry -> map[tryDictKey(evalExpr(entry.key, env, line), line)] = evalExpr(entry.value, env, line)
                        is DictElem.Unpack -> {
                            val d = evalExpr(entry.expr, env, line)
                            if (d !is PyVal.DictVal) throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${d.typeName}' is not a mapping"))
                            map.putAll(d.entries)
                        }
                    }
                }
                PyVal.DictVal(map)
            }
            is PyExpr.ListComp -> {
                val res = ArrayList<PyVal>()
                evalCompClauses(expr.clauses, 0, EnvScope(env), line) { scope ->
                    res.add(evalExpr(expr.expr, scope, line))
                }
                PyVal.ListVal(res)
            }
            is PyExpr.SetComp -> {
                val res = LinkedHashSet<PyDictKey>()
                evalCompClauses(expr.clauses, 0, EnvScope(env), line) { scope ->
                    res.add(tryDictKey(evalExpr(expr.expr, scope, line), line))
                }
                PyVal.SetVal(res, frozen = false)
            }
            is PyExpr.DictComp -> {
                val res = LinkedHashMap<PyDictKey, PyVal>()
                evalCompClauses(expr.clauses, 0, EnvScope(env), line) { scope ->
                    val k = tryDictKey(evalExpr(expr.keyExpr, scope, line), line)
                    res[k] = evalExpr(expr.valExpr, scope, line)
                }
                PyVal.DictVal(res)
            }
            is PyExpr.Lambda -> {
                val defaults = HashMap<String, PyVal>()
                for (p in expr.params) {
                    if (p.defaultExpr != null) defaults[p.name] = evalExpr(p.defaultExpr, env, line)
                }
                PyVal.FuncVal("<lambda>", expr.params, null, expr.body, env, defaults)
            }
            is PyExpr.Unary -> evalUnary(expr.op, evalExpr(expr.operand, env, line), line)
            is PyExpr.Binary -> evalBinaryExpr(expr, env, line)
            is PyExpr.CompareChain -> evalCompareChain(expr, env, line)
            is PyExpr.Ternary -> {
                if (evalExpr(expr.cond, env, line).isTruthy()) evalExpr(expr.thenExpr, env, line)
                else evalExpr(expr.elseExpr, env, line)
            }
            is PyExpr.Attr -> evalAttr(evalExpr(expr.obj, env, line), expr.name, line)
            is PyExpr.Index -> evalIndex(evalExpr(expr.obj, env, line), evalExpr(expr.index, env, line), line)
            is PyExpr.Slice -> {
                val obj = evalExpr(expr.obj, env, line)
                val st = expr.start?.let { asLong(evalExpr(it, env, line)).toInt() }
                val sp = expr.stop?.let { asLong(evalExpr(it, env, line)).toInt() }
                val step = expr.step?.let { asLong(evalExpr(it, env, line)).toInt() } ?: 1
                evalSlice(obj, st, sp, step, line)
            }
            is PyExpr.Call -> evalCall(expr, env, line)
        }
    }

    private fun evalFString(expr: PyExpr.FStrLit, env: EnvScope): PyVal.StrVal {
        val sb = StringBuilder()
        for (part in expr.parts) {
            when (part) {
                is FStrPart.Literal -> sb.append(part.text)
                is FStrPart.Expr -> {
                    val v = evalExpr(part.expr, env, part.line)
                    val convVal = when (part.conversion) {
                        'r' -> PyVal.StrVal(v.toRepr())
                        'a' -> PyVal.StrVal(v.toAsciiRepr())
                        's' -> PyVal.StrVal(v.toDisplayString())
                        else -> v
                    }
                    val spec = if (part.formatSpecExpr != null) {
                        evalExpr(part.formatSpecExpr, env, part.line).toDisplayString()
                    } else part.formatSpec
                    if (part.debugPrefix != null) sb.append(part.debugPrefix)
                    sb.append(formatPySpec(convVal, spec))
                }
            }
        }
        return PyVal.StrVal(sb.toString())
    }

    private fun expandSeqElems(elems: List<SeqElem>, env: EnvScope, line: Int): List<PyVal> {
        val out = ArrayList<PyVal>()
        for (el in elems) {
            when (el) {
                is SeqElem.Item -> out.add(evalExpr(el.expr, env, line))
                is SeqElem.Star -> out.addAll(toPyIterable(evalExpr(el.expr, env, line)))
            }
        }
        return out
    }

    private fun evalCompClauses(
        clauses: List<PyCompClause>,
        index: Int,
        env: EnvScope,
        line: Int,
        emit: (EnvScope) -> Unit
    ) {
        if (index >= clauses.size) {
            emit(env)
            return
        }
        val clause = clauses[index]
        val items = toPyIterable(evalExpr(clause.iterable, env, line))
        for (it in items) {
            tick(line)
            assignTarget(clause.target, it, env, line)
            var ok = true
            for (flt in clause.filters) {
                if (!evalExpr(flt, env, line).isTruthy()) { ok = false; break }
            }
            if (ok) evalCompClauses(clauses, index + 1, env, line, emit)
        }
    }

    private fun evalUnary(op: String, v: PyVal, line: Int): PyVal = when (op) {
        "not" -> PyVal.BoolVal(!v.isTruthy())
        "-" -> when (v) {
            is PyVal.IntVal -> PyVal.IntVal(-v.value)
            is PyVal.BoolVal -> PyVal.IntVal(if (v.value) -1L else 0L)
            is PyVal.FloatVal -> PyVal.FloatVal(-v.value)
            else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "bad operand type for unary -: '${v.typeName}'"))
        }
        "+" -> when (v) {
            is PyVal.IntVal -> v
            is PyVal.BoolVal -> PyVal.IntVal(if (v.value) 1L else 0L)
            is PyVal.FloatVal -> v
            else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "bad operand type for unary +: '${v.typeName}'"))
        }
        "~" -> PyVal.IntVal(asLong(v).inv())
        else -> throw ScriptError("Unknown unary operator '$op'", line)
    }

    private fun evalBinaryExpr(expr: PyExpr.Binary, env: EnvScope, line: Int): PyVal {
        if (expr.op == "or") {
            val l = evalExpr(expr.left, env, line)
            return if (l.isTruthy()) l else evalExpr(expr.right, env, line)
        }
        if (expr.op == "and") {
            val l = evalExpr(expr.left, env, line)
            return if (!l.isTruthy()) l else evalExpr(expr.right, env, line)
        }
        return evalBinary(evalExpr(expr.left, env, line), expr.op, evalExpr(expr.right, env, line), line)
    }

    private fun evalBinary(a: PyVal, op: String, b: PyVal, line: Int): PyVal {
        when (op) {
            "+" -> {
                if (a is PyVal.StrVal && b is PyVal.StrVal) return PyVal.StrVal(a.value + b.value)
                if (a is PyVal.ListVal && b is PyVal.ListVal) return PyVal.ListVal((a.items + b.items).toMutableList())
                if (a is PyVal.TupleVal && b is PyVal.TupleVal) return PyVal.TupleVal(a.items + b.items)
                if (isNumeric(a) && isNumeric(b)) {
                    return if (a is PyVal.FloatVal || b is PyVal.FloatVal) PyVal.FloatVal(asDouble(a) + asDouble(b))
                    else PyVal.IntVal(asLong(a) + asLong(b))
                }
            }
            "-" -> {
                if (a is PyVal.SetVal && b is PyVal.SetVal) {
                    val res = LinkedHashSet(a.items); res.removeAll(b.items); return PyVal.SetVal(res, a.frozen)
                }
                if (isNumeric(a) && isNumeric(b)) {
                    return if (a is PyVal.FloatVal || b is PyVal.FloatVal) PyVal.FloatVal(asDouble(a) - asDouble(b))
                    else PyVal.IntVal(asLong(a) - asLong(b))
                }
            }
            "*" -> {
                if (a is PyVal.StrVal && (b is PyVal.IntVal || b is PyVal.BoolVal)) {
                    val n = asLong(b).toInt().coerceAtLeast(0); return PyVal.StrVal(a.value.repeat(n))
                }
                if ((a is PyVal.IntVal || a is PyVal.BoolVal) && b is PyVal.StrVal) {
                    val n = asLong(a).toInt().coerceAtLeast(0); return PyVal.StrVal(b.value.repeat(n))
                }
                if (a is PyVal.ListVal && (b is PyVal.IntVal || b is PyVal.BoolVal)) {
                    val n = asLong(b).toInt().coerceAtLeast(0)
                    val out = ArrayList<PyVal>(a.items.size * n)
                    repeat(n) { out.addAll(a.items) }
                    return PyVal.ListVal(out)
                }
                if ((a is PyVal.IntVal || a is PyVal.BoolVal) && b is PyVal.ListVal) {
                    val n = asLong(a).toInt().coerceAtLeast(0)
                    val out = ArrayList<PyVal>(b.items.size * n)
                    repeat(n) { out.addAll(b.items) }
                    return PyVal.ListVal(out)
                }
                if (a is PyVal.TupleVal && (b is PyVal.IntVal || b is PyVal.BoolVal)) {
                    val n = asLong(b).toInt().coerceAtLeast(0)
                    val out = ArrayList<PyVal>(a.items.size * n)
                    repeat(n) { out.addAll(a.items) }
                    return PyVal.TupleVal(out)
                }
                if ((a is PyVal.IntVal || a is PyVal.BoolVal) && b is PyVal.TupleVal) {
                    val n = asLong(a).toInt().coerceAtLeast(0)
                    val out = ArrayList<PyVal>(b.items.size * n)
                    repeat(n) { out.addAll(b.items) }
                    return PyVal.TupleVal(out)
                }
                if (isNumeric(a) && isNumeric(b)) {
                    return if (a is PyVal.FloatVal || b is PyVal.FloatVal) PyVal.FloatVal(asDouble(a) * asDouble(b))
                    else PyVal.IntVal(asLong(a) * asLong(b))
                }
            }
            "/" -> {
                if (isNumeric(a) && isNumeric(b)) {
                    val db = asDouble(b)
                    if (db == 0.0) throw RaiseSignal(PyVal.ExceptionVal("ZeroDivisionError", "division by zero"))
                    return PyVal.FloatVal(asDouble(a) / db)
                }
            }
            "//" -> {
                if (isNumeric(a) && isNumeric(b)) {
                    return if (a is PyVal.FloatVal || b is PyVal.FloatVal) PyVal.FloatVal(pyFloorDivDouble(asDouble(a), asDouble(b)))
                    else PyVal.IntVal(pyFloorDivLong(asLong(a), asLong(b)))
                }
            }
            "%" -> {
                if (isNumeric(a) && isNumeric(b)) {
                    return if (a is PyVal.FloatVal || b is PyVal.FloatVal) PyVal.FloatVal(pyModDouble(asDouble(a), asDouble(b)))
                    else PyVal.IntVal(pyModLong(asLong(a), asLong(b)))
                }
            }
            "**" -> {
                if (isNumeric(a) && isNumeric(b)) {
                    val res = asDouble(a).pow(asDouble(b))
                    return if ((a is PyVal.IntVal || a is PyVal.BoolVal) && (b is PyVal.IntVal || b is PyVal.BoolVal) && asLong(b) >= 0) {
                        PyVal.IntVal(res.toLong())
                    } else PyVal.FloatVal(res)
                }
            }
            "|" -> {
                if (a is PyVal.SetVal && b is PyVal.SetVal) {
                    val res = LinkedHashSet(a.items); res.addAll(b.items); return PyVal.SetVal(res, a.frozen)
                }
                if (a is PyVal.DictVal && b is PyVal.DictVal) {
                    val res = LinkedHashMap(a.entries); res.putAll(b.entries); return PyVal.DictVal(res)
                }
                if (isNumeric(a) && isNumeric(b)) return PyVal.IntVal(asLong(a) or asLong(b))
            }
            "&" -> {
                if (a is PyVal.SetVal && b is PyVal.SetVal) {
                    val res = LinkedHashSet(a.items); res.retainAll(b.items); return PyVal.SetVal(res, a.frozen)
                }
                if (isNumeric(a) && isNumeric(b)) return PyVal.IntVal(asLong(a) and asLong(b))
            }
            "^" -> {
                if (a is PyVal.SetVal && b is PyVal.SetVal) {
                    val res = LinkedHashSet<PyDictKey>()
                    for (x in a.items) if (x !in b.items) res.add(x)
                    for (x in b.items) if (x !in a.items) res.add(x)
                    return PyVal.SetVal(res, a.frozen)
                }
                if (isNumeric(a) && isNumeric(b)) return PyVal.IntVal(asLong(a) xor asLong(b))
            }
            "<<" -> if (isNumeric(a) && isNumeric(b)) return PyVal.IntVal(asLong(a) shl asLong(b).toInt())
            ">>" -> if (isNumeric(a) && isNumeric(b)) return PyVal.IntVal(asLong(a) shr asLong(b).toInt())
        }
        throw RaiseSignal(PyVal.ExceptionVal("TypeError", "unsupported operand type(s) for $op: '${a.typeName}' and '${b.typeName}'"))
    }

    private fun evalCompareChain(expr: PyExpr.CompareChain, env: EnvScope, line: Int): PyVal.BoolVal {
        var left = evalExpr(expr.first, env, line)
        for ((op, rightExpr) in expr.comparisons) {
            val right = evalExpr(rightExpr, env, line)
            val ok = when (op) {
                "==" -> pyEquals(left, right)
                "!=" -> !pyEquals(left, right)
                "<" -> if (left is PyVal.SetVal && right is PyVal.SetVal) left.items.size < right.items.size && right.items.containsAll(left.items) else pyCompare(left, right) < 0
                "<=" -> if (left is PyVal.SetVal && right is PyVal.SetVal) right.items.containsAll(left.items) else pyCompare(left, right) <= 0
                ">" -> if (left is PyVal.SetVal && right is PyVal.SetVal) left.items.size > right.items.size && left.items.containsAll(right.items) else pyCompare(left, right) > 0
                ">=" -> if (left is PyVal.SetVal && right is PyVal.SetVal) left.items.containsAll(right.items) else pyCompare(left, right) >= 0
                "in" -> evalContains(left, right, line)
                "not in" -> !evalContains(left, right, line)
                "is" -> pyIs(left, right)
                "is not" -> !pyIs(left, right)
                else -> false
            }
            if (!ok) return PyVal.BoolVal(false)
            left = right
        }
        return PyVal.BoolVal(true)
    }

    private fun pyIs(a: PyVal, b: PyVal): Boolean = when {
        a is PyVal.NoneVal && b is PyVal.NoneVal -> true
        a is PyVal.BoolVal && b is PyVal.BoolVal -> a.value == b.value
        else -> a === b
    }

    private fun evalContains(item: PyVal, container: PyVal, line: Int): Boolean = when (container) {
        is PyVal.StrVal -> {
            if (item !is PyVal.StrVal) throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'in <string>' requires string as left operand"))
            container.value.contains(item.value)
        }
        is PyVal.ListVal -> container.items.any { pyEquals(it, item) }
        is PyVal.TupleVal -> container.items.any { pyEquals(it, item) }
        is PyVal.SetVal -> tryDictKey(item, line) in container.items
        is PyVal.DictVal -> tryDictKey(item, line) in container.entries
        else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "argument of type '${container.typeName}' is not iterable"))
    }

    private fun evalIndex(obj: PyVal, idx: PyVal, line: Int): PyVal = when (obj) {
        is PyVal.StrVal -> {
            var i = asLong(idx).toInt()
            if (i < 0) i += obj.value.length
            if (i !in obj.value.indices) throw RaiseSignal(PyVal.ExceptionVal("IndexError", "string index out of range"))
            PyVal.StrVal(obj.value[i].toString())
        }
        is PyVal.ListVal -> {
            var i = asLong(idx).toInt()
            if (i < 0) i += obj.items.size
            if (i !in obj.items.indices) throw RaiseSignal(PyVal.ExceptionVal("IndexError", "list index out of range"))
            obj.items[i]
        }
        is PyVal.TupleVal -> {
            var i = asLong(idx).toInt()
            if (i < 0) i += obj.items.size
            if (i !in obj.items.indices) throw RaiseSignal(PyVal.ExceptionVal("IndexError", "tuple index out of range"))
            obj.items[i]
        }
        is PyVal.DictVal -> {
            val k = tryDictKey(idx, line)
            obj.entries[k] ?: throw RaiseSignal(PyVal.ExceptionVal("KeyError", idx.toRepr()))
        }
        else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${obj.typeName}' object is not subscriptable"))
    }

    private fun evalSlice(obj: PyVal, start: Int?, stop: Int?, step: Int, line: Int): PyVal = when (obj) {
        is PyVal.StrVal -> {
            val idxs = sliceIndices(obj.value.length, start, stop, step)
            PyVal.StrVal(buildString(idxs.size) { idxs.forEach { append(obj.value[it]) } })
        }
        is PyVal.ListVal -> PyVal.ListVal(sliceIndices(obj.items.size, start, stop, step).mapTo(ArrayList()) { obj.items[it] })
        is PyVal.TupleVal -> PyVal.TupleVal(sliceIndices(obj.items.size, start, stop, step).map { obj.items[it] })
        else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${obj.typeName}' object is not subscriptable"))
    }

    private fun evalCall(expr: PyExpr.Call, env: EnvScope, line: Int): PyVal {
        val callee = evalExpr(expr.callee, env, line)
        val posArgs = ArrayList<PyVal>()
        val kwArgs = LinkedHashMap<String, PyVal>()
        for (a in expr.args) {
            when (a) {
                is PyCallArg.Positional -> posArgs.add(evalExpr(a.expr, env, line))
                is PyCallArg.Keyword -> {
                    if (kwArgs.containsKey(a.name)) throw ScriptError("duplicate keyword argument '${a.name}'", line, errorType = "SyntaxError")
                    kwArgs[a.name] = evalExpr(a.expr, env, line)
                }
                is PyCallArg.Star -> posArgs.addAll(toPyIterable(evalExpr(a.expr, env, line)))
                is PyCallArg.DoubleStar -> {
                    val m = evalExpr(a.expr, env, line)
                    if (m !is PyVal.DictVal) throw RaiseSignal(PyVal.ExceptionVal("TypeError", "argument after ** must be a mapping"))
                    for ((k, v) in m.entries) {
                        val ks = (k.value as? PyVal.StrVal)?.value
                            ?: throw RaiseSignal(PyVal.ExceptionVal("TypeError", "keywords must be strings"))
                        kwArgs[ks] = v
                    }
                }
            }
        }
        return invokeCallable(callee, posArgs, kwArgs, line)
    }

    private fun invokeCallable(callee: PyVal, posArgs: List<PyVal>, kwArgs: Map<String, PyVal>, line: Int): PyVal {
        callDepth++
        if (callDepth > MAX_CALL_DEPTH) {
            callDepth--
            throw ScriptError("Recursion limit ($MAX_CALL_DEPTH) cross ho gaya.", line, errorType = "RecursionError")
        }
        try {
            return when (callee) {
                is PyVal.BuiltinFunc -> callee.invoke(posArgs, kwArgs)
                is PyVal.BoundMethod -> callee.invoke(posArgs, kwArgs)
                is PyVal.TypeVal -> callee.ctor(posArgs, kwArgs)
                is PyVal.FuncVal -> {
                    val scope = EnvScope(callee.closure)
                    val remainingKw = HashMap(kwArgs)
                    var varargParam: PyParam? = null
                    var kwargParam: PyParam? = null
                    val posParams = ArrayList<PyParam>()
                    val kwOnlyParams = ArrayList<PyParam>()
                    for (p in callee.params) {
                        when (p.kind) {
                            ParamKind.POSITIONAL -> posParams.add(p)
                            ParamKind.VARARG -> varargParam = p
                            ParamKind.KWONLY -> kwOnlyParams.add(p)
                            ParamKind.KWARG -> kwargParam = p
                        }
                    }
                    for (i in posParams.indices) {
                        val p = posParams[i]
                        if (i < posArgs.size) {
                            if (remainingKw.containsKey(p.name)) {
                                throw RaiseSignal(PyVal.ExceptionVal("TypeError", "${callee.name}() got multiple values for argument '${p.name}'"))
                            }
                            scope.vars[p.name] = posArgs[i]
                        } else if (remainingKw.containsKey(p.name)) {
                            scope.vars[p.name] = remainingKw.remove(p.name)!!
                        } else if (callee.defaults.containsKey(p.name)) {
                            scope.vars[p.name] = callee.defaults[p.name]!!
                        } else {
                            throw RaiseSignal(PyVal.ExceptionVal("TypeError", "${callee.name}() missing required argument '${p.name}'"))
                        }
                    }
                    if (varargParam != null) {
                        val extra = if (posArgs.size > posParams.size) posArgs.subList(posParams.size, posArgs.size) else emptyList()
                        scope.vars[varargParam.name] = PyVal.TupleVal(extra)
                    } else if (posArgs.size > posParams.size) {
                        throw RaiseSignal(PyVal.ExceptionVal("TypeError", "${callee.name}() takes ${posParams.size} positional arguments but ${posArgs.size} were given"))
                    }
                    for (p in kwOnlyParams) {
                        if (remainingKw.containsKey(p.name)) {
                            scope.vars[p.name] = remainingKw.remove(p.name)!!
                        } else if (callee.defaults.containsKey(p.name)) {
                            scope.vars[p.name] = callee.defaults[p.name]!!
                        } else {
                            throw RaiseSignal(PyVal.ExceptionVal("TypeError", "${callee.name}() missing required keyword-only argument '${p.name}'"))
                        }
                    }
                    if (kwargParam != null) {
                        val map = LinkedHashMap<PyDictKey, PyVal>()
                        for ((k, v) in remainingKw) map[PyDictKey(PyVal.StrVal(k))] = v
                        scope.vars[kwargParam.name] = PyVal.DictVal(map)
                    } else if (remainingKw.isNotEmpty()) {
                        throw RaiseSignal(PyVal.ExceptionVal("TypeError", "${callee.name}() got unexpected keyword argument '${remainingKw.keys.first()}'"))
                    }
                    if (callee.exprBody != null) {
                        evalExpr(callee.exprBody, scope, line)
                    } else {
                        try {
                            execBlock(callee.body.orEmpty(), scope)
                            PyVal.NoneVal
                        } catch (r: ReturnSignal) {
                            r.value
                        }
                    }
                }
                else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "'${callee.typeName}' object is not callable"))
            }
        } finally {
            callDepth--
        }
    }

    private fun evalAttr(obj: PyVal, name: String, line: Int): PyVal {
        if (obj is PyVal.TypeVal) {
            if (name == "__name__") return PyVal.StrVal(obj.name)
            obj.staticAttrs[name]?.let { return it }
        }
        return when (obj) {
            is PyVal.StrVal -> strMethod(obj, name)
            is PyVal.ListVal -> listMethod(obj, name)
            is PyVal.TupleVal -> tupleMethod(obj, name)
            is PyVal.DictVal -> dictMethod(obj, name)
            is PyVal.SetVal -> setMethod(obj, name)
            else -> throw RaiseSignal(PyVal.ExceptionVal("AttributeError", "'${obj.typeName}' object has no attribute '$name'"))
        } ?: throw RaiseSignal(PyVal.ExceptionVal("AttributeError", "'${obj.typeName}' object has no attribute '$name'"))
    }

    private fun tryDictKey(v: PyVal, line: Int): PyDictKey = try {
        PyDictKey(v)
    } catch (se: ScriptError) {
        throw RaiseSignal(PyVal.ExceptionVal(se.errorType, se.message ?: "unhashable type"))
    }

    private fun strMethod(obj: PyVal.StrVal, name: String): PyVal? {
        val s = obj.value
        return PyVal.BoundMethod(name) { args, kw ->
            when (name) {
                "upper" -> PyVal.StrVal(s.uppercase(Locale.US))
                "lower" -> PyVal.StrVal(s.lowercase(Locale.US))
                "casefold" -> PyVal.StrVal(s.lowercase(Locale.ROOT).replace("ß", "ss"))
                "capitalize" -> PyVal.StrVal(if (s.isEmpty()) s else s[0].uppercaseChar() + s.substring(1).lowercase(Locale.US))
                "title" -> PyVal.StrVal(titleCase(s))
                "swapcase" -> PyVal.StrVal(s.map { if (it.isUpperCase()) it.lowercaseChar() else it.uppercaseChar() }.joinToString(""))
                "strip" -> PyVal.StrVal(stripChars(s, args.getOrNull(0), true, true))
                "lstrip" -> PyVal.StrVal(stripChars(s, args.getOrNull(0), true, false))
                "rstrip" -> PyVal.StrVal(stripChars(s, args.getOrNull(0), false, true))
                "removeprefix" -> PyVal.StrVal(s.removePrefix(args[0].toDisplayString()))
                "removesuffix" -> PyVal.StrVal(s.removeSuffix(args[0].toDisplayString()))
                "zfill" -> {
                    val w = asLong(args[0]).toInt()
                    if (s.length >= w) obj else if (s.startsWith("-") || s.startsWith("+")) {
                        PyVal.StrVal(s[0] + "0".repeat(w - s.length) + s.substring(1))
                    } else PyVal.StrVal("0".repeat(w - s.length) + s)
                }
                "replace" -> {
                    val old = args[0].toDisplayString()
                    val new = args[1].toDisplayString()
                    val count = args.getOrNull(2)?.let { asLong(it).toInt() } ?: -1
                    PyVal.StrVal(pyReplace(s, old, new, count))
                }
                "split" -> pySplit(s, args.getOrNull(0), args.getOrNull(1)?.let { asLong(it).toInt() } ?: -1, right = false)
                "rsplit" -> pySplit(s, args.getOrNull(0), args.getOrNull(1)?.let { asLong(it).toInt() } ?: -1, right = true)
                "splitlines" -> {
                    val keepEnds = args.getOrNull(0)?.isTruthy() ?: false
                    pySplitLines(s, keepEnds)
                }
                "join" -> {
                    val items = toPyIterable(args[0])
                    PyVal.StrVal(items.joinToString(s) {
                        if (it is PyVal.StrVal) it.value
                        else throw RaiseSignal(PyVal.ExceptionVal("TypeError", "sequence item expected str instance, ${it.typeName} found"))
                    })
                }
                "find", "rfind", "index", "rindex" -> {
                    val sub = args[0].toDisplayString()
                    val start = clampStrIdx(args.getOrNull(1)?.let { asLong(it).toInt() } ?: 0, s.length)
                    val end = clampStrIdx(args.getOrNull(2)?.let { asLong(it).toInt() } ?: s.length, s.length)
                    val slice = if (start <= end) s.substring(start, end) else ""
                    val pos = if (name.startsWith("r")) slice.lastIndexOf(sub) else slice.indexOf(sub)
                    if (pos < 0) {
                        if (name.contains("index")) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "substring not found"))
                        PyVal.IntVal(-1)
                    } else PyVal.IntVal((start + pos).toLong())
                }
                "count" -> {
                    val sub = args[0].toDisplayString()
                    val start = clampStrIdx(args.getOrNull(1)?.let { asLong(it).toInt() } ?: 0, s.length)
                    val end = clampStrIdx(args.getOrNull(2)?.let { asLong(it).toInt() } ?: s.length, s.length)
                    val slice = if (start <= end) s.substring(start, end) else ""
                    if (sub.isEmpty()) PyVal.IntVal((slice.length + 1).toLong())
                    else {
                        var c = 0L; var idx = 0
                        while (true) {
                            val f = slice.indexOf(sub, idx)
                            if (f < 0) break
                            c++; idx = f + sub.length
                        }
                        PyVal.IntVal(c)
                    }
                }
                "startswith", "endswith" -> {
                    val start = clampStrIdx(args.getOrNull(1)?.let { asLong(it).toInt() } ?: 0, s.length)
                    val end = clampStrIdx(args.getOrNull(2)?.let { asLong(it).toInt() } ?: s.length, s.length)
                    val slice = if (start <= end) s.substring(start, end) else ""
                    val target = args[0]
                    val prefs = if (target is PyVal.TupleVal) target.items.map { it.toDisplayString() } else listOf(target.toDisplayString())
                    PyVal.BoolVal(prefs.any { if (name == "startswith") slice.startsWith(it) else slice.endsWith(it) })
                }
                "isdigit", "isnumeric", "isdecimal" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isDigit() })
                "isalpha" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isLetter() })
                "isalnum" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isLetterOrDigit() })
                "isspace" -> PyVal.BoolVal(s.isNotEmpty() && s.all { it.isWhitespace() })
                "isupper" -> PyVal.BoolVal(s.any { it.isLetter() } && s.none { it.isLowerCase() })
                "islower" -> PyVal.BoolVal(s.any { it.isLetter() } && s.none { it.isUpperCase() })
                "istitle" -> PyVal.BoolVal(isTitleCase(s))
                "isascii" -> PyVal.BoolVal(s.all { it.code < 128 })
                "isidentifier" -> PyVal.BoolVal(s.isNotEmpty() && (s[0].isLetter() || s[0] == '_') && s.all { it.isLetterOrDigit() || it == '_' })
                "expandtabs" -> {
                    val tabSize = args.getOrNull(0)?.let { asLong(it).toInt() } ?: 8
                    pyExpandTabs(s, tabSize)
                }
                "partition" -> {
                    val sep = args[0].toDisplayString()
                    val idx = s.indexOf(sep)
                    if (idx < 0) PyVal.TupleVal(listOf(obj, PyVal.StrVal(""), PyVal.StrVal("")))
                    else PyVal.TupleVal(listOf(PyVal.StrVal(s.substring(0, idx)), PyVal.StrVal(sep), PyVal.StrVal(s.substring(idx + sep.length))))
                }
                "rpartition" -> {
                    val sep = args[0].toDisplayString()
                    val idx = s.lastIndexOf(sep)
                    if (idx < 0) PyVal.TupleVal(listOf(PyVal.StrVal(""), PyVal.StrVal(""), obj))
                    else PyVal.TupleVal(listOf(PyVal.StrVal(s.substring(0, idx)), PyVal.StrVal(sep), PyVal.StrVal(s.substring(idx + sep.length))))
                }
                "center" -> {
                    val w = asLong(args[0]).toInt()
                    val fill = args.getOrNull(1)?.toDisplayString()?.firstOrNull() ?: ' '
                    if (s.length >= w) obj else {
                        val p = w - s.length; val l = p / 2; val r = p - l
                        PyVal.StrVal(fill.toString().repeat(l) + s + fill.toString().repeat(r))
                    }
                }
                "ljust" -> {
                    val w = asLong(args[0]).toInt()
                    val fill = args.getOrNull(1)?.toDisplayString()?.firstOrNull() ?: ' '
                    if (s.length >= w) obj else PyVal.StrVal(s + fill.toString().repeat(w - s.length))
                }
                "rjust" -> {
                    val w = asLong(args[0]).toInt()
                    val fill = args.getOrNull(1)?.toDisplayString()?.firstOrNull() ?: ' '
                    if (s.length >= w) obj else PyVal.StrVal(fill.toString().repeat(w - s.length) + s)
                }
                "format" -> PyVal.StrVal(pyStrFormat(s, args, kw))
                else -> throw RaiseSignal(PyVal.ExceptionVal("AttributeError", "'str' object has no attribute '$name'"))
            }
        }.takeIf {
            name in STR_METHODS
        }
    }

    private fun listMethod(obj: PyVal.ListVal, name: String): PyVal? {
        if (name !in LIST_METHODS) return null
        return PyVal.BoundMethod(name) { args, kw ->
            when (name) {
                "append" -> { obj.items.add(args[0]); PyVal.NoneVal }
                "extend" -> { obj.items.addAll(toPyIterable(args[0])); PyVal.NoneVal }
                "insert" -> {
                    var i = asLong(args[0]).toInt()
                    if (i < 0) i = (i + obj.items.size).coerceAtLeast(0)
                    obj.items.add(i.coerceAtMost(obj.items.size), args[1])
                    PyVal.NoneVal
                }
                "pop" -> {
                    if (obj.items.isEmpty()) throw RaiseSignal(PyVal.ExceptionVal("IndexError", "pop from empty list"))
                    var i = args.getOrNull(0)?.let { asLong(it).toInt() } ?: (obj.items.size - 1)
                    if (i < 0) i += obj.items.size
                    if (i !in obj.items.indices) throw RaiseSignal(PyVal.ExceptionVal("IndexError", "pop index out of range"))
                    obj.items.removeAt(i)
                }
                "remove" -> {
                    val idx = obj.items.indexOfFirst { pyEquals(it, args[0]) }
                    if (idx < 0) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "list.remove(x): x not in list"))
                    obj.items.removeAt(idx)
                    PyVal.NoneVal
                }
                "clear" -> { obj.items.clear(); PyVal.NoneVal }
                "copy" -> PyVal.ListVal(obj.items.toMutableList())
                "reverse" -> { obj.items.reverse(); PyVal.NoneVal }
                "index" -> {
                    val idx = obj.items.indexOfFirst { pyEquals(it, args[0]) }
                    if (idx < 0) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "${args[0].toRepr()} is not in list"))
                    PyVal.IntVal(idx.toLong())
                }
                "count" -> PyVal.IntVal(obj.items.count { pyEquals(it, args[0]) }.toLong())
                "sort" -> {
                    val keyFn = kw["key"]?.takeUnless { it is PyVal.NoneVal }
                    val rev = kw["reverse"]?.isTruthy() ?: false
                    val sorted = pySortList(obj.items, keyFn, rev)
                    obj.items.clear()
                    obj.items.addAll(sorted)
                    PyVal.NoneVal
                }
                else -> PyVal.NoneVal
            }
        }
    }

    private fun tupleMethod(obj: PyVal.TupleVal, name: String): PyVal? {
        if (name != "count" && name != "index") return null
        return PyVal.BoundMethod(name) { args, _ ->
            when (name) {
                "count" -> PyVal.IntVal(obj.items.count { pyEquals(it, args[0]) }.toLong())
                else -> {
                    val idx = obj.items.indexOfFirst { pyEquals(it, args[0]) }
                    if (idx < 0) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "tuple.index(x): x not in tuple"))
                    PyVal.IntVal(idx.toLong())
                }
            }
        }
    }

    private fun dictMethod(obj: PyVal.DictVal, name: String): PyVal? {
        if (name !in DICT_METHODS) return null
        return PyVal.BoundMethod(name) { args, kw ->
            when (name) {
                "get" -> {
                    val k = tryDictKey(args[0], 0)
                    obj.entries[k] ?: args.getOrNull(1) ?: PyVal.NoneVal
                }
                "keys" -> PyVal.ListVal(obj.entries.keys.mapTo(ArrayList()) { it.value })
                "values" -> PyVal.ListVal(obj.entries.values.toMutableList())
                "items" -> PyVal.ListVal(obj.entries.entries.mapTo(ArrayList()) { PyVal.TupleVal(listOf(it.key.value, it.value)) })
                "setdefault" -> {
                    val k = tryDictKey(args[0], 0)
                    obj.entries.getOrPut(k) { args.getOrNull(1) ?: PyVal.NoneVal }
                }
                "update" -> {
                    if (args.isNotEmpty()) {
                        val other = args[0]
                        if (other is PyVal.DictVal) obj.entries.putAll(other.entries)
                        else toPyIterable(other).forEach { pair ->
                            val p = toPyIterable(pair)
                            if (p.size != 2) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "dictionary update sequence element has invalid length"))
                            obj.entries[tryDictKey(p[0], 0)] = p[1]
                        }
                    }
                    for ((k, v) in kw) obj.entries[PyDictKey(PyVal.StrVal(k))] = v
                    PyVal.NoneVal
                }
                "pop" -> {
                    val k = tryDictKey(args[0], 0)
                    if (obj.entries.containsKey(k)) obj.entries.remove(k)!!
                    else if (args.size >= 2) args[1]
                    else throw RaiseSignal(PyVal.ExceptionVal("KeyError", args[0].toRepr()))
                }
                "popitem" -> {
                    if (obj.entries.isEmpty()) throw RaiseSignal(PyVal.ExceptionVal("KeyError", "popitem(): dictionary is empty"))
                    val last = obj.entries.entries.last()
                    obj.entries.remove(last.key)
                    PyVal.TupleVal(listOf(last.key.value, last.value))
                }
                "clear" -> { obj.entries.clear(); PyVal.NoneVal }
                "copy" -> PyVal.DictVal(LinkedHashMap(obj.entries))
                else -> PyVal.NoneVal
            }
        }
    }

    private fun setMethod(obj: PyVal.SetVal, name: String): PyVal? {
        val mutAllowed = !obj.frozen
        val readMethods = setOf("copy", "union", "intersection", "difference", "symmetric_difference", "issubset", "issuperset", "isdisjoint")
        val mutMethods = setOf(
            "add", "remove", "discard", "pop", "clear", "update",
            "intersection_update", "difference_update", "symmetric_difference_update"
        )
        if (name !in readMethods && (!mutAllowed || name !in mutMethods)) return null
        return PyVal.BoundMethod(name) { args, _ ->
            when (name) {
                "add" -> { obj.items.add(tryDictKey(args[0], 0)); PyVal.NoneVal }
                "discard" -> { obj.items.remove(tryDictKey(args[0], 0)); PyVal.NoneVal }
                "remove" -> {
                    val k = tryDictKey(args[0], 0)
                    if (!obj.items.remove(k)) throw RaiseSignal(PyVal.ExceptionVal("KeyError", args[0].toRepr()))
                    PyVal.NoneVal
                }
                "pop" -> {
                    val first = obj.items.firstOrNull() ?: throw RaiseSignal(PyVal.ExceptionVal("KeyError", "pop from an empty set"))
                    obj.items.remove(first); first.value
                }
                "clear" -> { obj.items.clear(); PyVal.NoneVal }
                "update" -> {
                    for (a in args) toPyIterable(a).forEach { obj.items.add(tryDictKey(it, 0)) }
                    PyVal.NoneVal
                }
                "intersection_update" -> {
                    for (a in args) {
                        val other = toPyIterable(a).mapTo(HashSet()) { tryDictKey(it, 0) }
                        obj.items.retainAll(other)
                    }
                    PyVal.NoneVal
                }
                "difference_update" -> {
                    for (a in args) toPyIterable(a).forEach { obj.items.remove(tryDictKey(it, 0)) }
                    PyVal.NoneVal
                }
                "symmetric_difference_update" -> {
                    val other = toPyIterable(args[0]).mapTo(LinkedHashSet()) { tryDictKey(it, 0) }
                    val res = LinkedHashSet<PyDictKey>()
                    for (x in obj.items) if (x !in other) res.add(x)
                    for (x in other) if (x !in obj.items) res.add(x)
                    obj.items.clear(); obj.items.addAll(res)
                    PyVal.NoneVal
                }
                "copy" -> PyVal.SetVal(LinkedHashSet(obj.items), obj.frozen)
                "union" -> {
                    val res = LinkedHashSet(obj.items)
                    for (a in args) toPyIterable(a).forEach { res.add(tryDictKey(it, 0)) }
                    PyVal.SetVal(res, obj.frozen)
                }
                "intersection" -> {
                    val res = LinkedHashSet(obj.items)
                    for (a in args) {
                        val other = toPyIterable(a).mapTo(HashSet()) { tryDictKey(it, 0) }
                        res.retainAll(other)
                    }
                    PyVal.SetVal(res, obj.frozen)
                }
                "difference" -> {
                    val res = LinkedHashSet(obj.items)
                    for (a in args) toPyIterable(a).forEach { res.remove(tryDictKey(it, 0)) }
                    PyVal.SetVal(res, obj.frozen)
                }
                "symmetric_difference" -> {
                    val other = toPyIterable(args[0]).mapTo(LinkedHashSet()) { tryDictKey(it, 0) }
                    val res = LinkedHashSet<PyDictKey>()
                    for (x in obj.items) if (x !in other) res.add(x)
                    for (x in other) if (x !in obj.items) res.add(x)
                    PyVal.SetVal(res, obj.frozen)
                }
                "issubset" -> {
                    val other = toPyIterable(args[0]).mapTo(HashSet()) { tryDictKey(it, 0) }
                    PyVal.BoolVal(other.containsAll(obj.items))
                }
                "issuperset" -> {
                    val other = toPyIterable(args[0]).mapTo(HashSet()) { tryDictKey(it, 0) }
                    PyVal.BoolVal(obj.items.containsAll(other))
                }
                "isdisjoint" -> {
                    val other = toPyIterable(args[0]).mapTo(HashSet()) { tryDictKey(it, 0) }
                    PyVal.BoolVal(obj.items.none { it in other })
                }
                else -> PyVal.NoneVal
            }
        }
    }

    private fun pySortList(items: List<PyVal>, keyFn: PyVal?, reverse: Boolean): List<PyVal> {
        val keyed = items.map { item ->
            val k = if (keyFn != null) invokeCallable(keyFn, listOf(item), emptyMap(), 0) else item
            item to k
        }
        val sorted = keyed.sortedWith { a, b -> pyCompare(a.second, b.second) }.map { it.first }
        return if (reverse) sorted.reversed() else sorted
    }

    private fun pyStrFormat(template: String, args: List<PyVal>, kw: Map<String, PyVal>): String {
        val sb = StringBuilder()
        var i = 0
        var autoIdx = 0
        while (i < template.length) {
            val ch = template[i]
            if (ch == '{') {
                if (i + 1 < template.length && template[i + 1] == '{') { sb.append('{'); i += 2; continue }
                val close = template.indexOf('}', i + 1)
                if (close < 0) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "Single '{' encountered in format string"))
                val inside = template.substring(i + 1, close)
                i = close + 1
                val colon = inside.indexOf(':')
                val head = if (colon >= 0) inside.substring(0, colon) else inside
                val spec = if (colon >= 0) inside.substring(colon + 1) else ""
                val bang = head.indexOf('!')
                val field = if (bang >= 0) head.substring(0, bang) else head
                val conv = if (bang >= 0) head.substring(bang + 1).firstOrNull() else null
                var v = resolveFormatField(field, args, kw) { autoIdx++ }
                v = when (conv) {
                    'r' -> PyVal.StrVal(v.toRepr())
                    'a' -> PyVal.StrVal(v.toAsciiRepr())
                    's' -> PyVal.StrVal(v.toDisplayString())
                    else -> v
                }
                sb.append(formatPySpec(v, spec))
            } else if (ch == '}') {
                if (i + 1 < template.length && template[i + 1] == '}') { sb.append('}'); i += 2; continue }
                throw RaiseSignal(PyVal.ExceptionVal("ValueError", "Single '}' encountered in format string"))
            } else {
                sb.append(ch); i++
            }
        }
        return sb.toString()
    }

    private fun resolveFormatField(field: String, args: List<PyVal>, kw: Map<String, PyVal>, nextAuto: () -> Int): PyVal {
        val trimmed = field.trim()
        val brk = trimmed.indexOf('[')
        val base = if (brk >= 0) trimmed.substring(0, brk) else trimmed
        var v: PyVal = when {
            base.isEmpty() -> args.getOrElse(nextAuto()) { throw RaiseSignal(PyVal.ExceptionVal("IndexError", "Replacement index out of range")) }
            base.all { it.isDigit() } -> args.getOrElse(base.toInt()) { throw RaiseSignal(PyVal.ExceptionVal("IndexError", "Replacement index out of range")) }
            else -> kw[base] ?: throw RaiseSignal(PyVal.ExceptionVal("KeyError", base))
        }
        if (brk >= 0) {
            var pos = brk
            while (pos < trimmed.length && trimmed[pos] == '[') {
                val end = trimmed.indexOf(']', pos + 1)
                if (end < 0) break
                val key = trimmed.substring(pos + 1, end)
                v = if (key.all { it.isDigit() } && v !is PyVal.DictVal) {
                    evalIndex(v, PyVal.IntVal(key.toLong()), 0)
                } else {
                    evalIndex(v, PyVal.StrVal(key), 0)
                }
                pos = end + 1
            }
        }
        return v
    }

    private fun registerBuiltins() {
        val intType = PyVal.TypeVal("int", { args, _ ->
            if (args.isEmpty()) PyVal.IntVal(0)
            else if (args.size >= 2) {
                val base = asLong(args[1]).toInt()
                PyVal.IntVal(args[0].toDisplayString().trim().toLong(base))
            } else when (val v = args[0]) {
                is PyVal.IntVal -> v
                is PyVal.BoolVal -> PyVal.IntVal(if (v.value) 1L else 0L)
                is PyVal.FloatVal -> PyVal.IntVal(v.value.toLong())
                is PyVal.StrVal -> {
                    val s = v.value.trim()
                    val parsed = s.toLongOrNull() ?: s.toDoubleOrNull()?.toLong()
                        ?: throw RaiseSignal(PyVal.ExceptionVal("ValueError", "invalid literal for int(): '$s'"))
                    PyVal.IntVal(parsed)
                }
                else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "int() argument must be a string or number"))
            }
        })
        val floatType = PyVal.TypeVal("float", { args, _ ->
            if (args.isEmpty()) PyVal.FloatVal(0.0)
            else when (val v = args[0]) {
                is PyVal.FloatVal -> v
                is PyVal.IntVal -> PyVal.FloatVal(v.value.toDouble())
                is PyVal.BoolVal -> PyVal.FloatVal(if (v.value) 1.0 else 0.0)
                is PyVal.StrVal -> {
                    val s = v.value.trim().lowercase(Locale.US)
                    val d = when (s) {
                        "inf", "+inf", "infinity", "+infinity" -> Double.POSITIVE_INFINITY
                        "-inf", "-infinity" -> Double.NEGATIVE_INFINITY
                        "nan", "+nan", "-nan" -> Double.NaN
                        else -> s.toDoubleOrNull() ?: throw RaiseSignal(PyVal.ExceptionVal("ValueError", "could not convert string to float: '${v.value}'"))
                    }
                    PyVal.FloatVal(d)
                }
                else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "float() argument must be a string or number"))
            }
        })
        val strType = PyVal.TypeVal("str", { args, _ ->
            if (args.isEmpty()) PyVal.StrVal("") else PyVal.StrVal(args[0].toDisplayString())
        })
        val boolType = PyVal.TypeVal("bool", { args, _ ->
            PyVal.BoolVal(args.firstOrNull()?.isTruthy() ?: false)
        })
        val listType = PyVal.TypeVal("list", { args, _ ->
            PyVal.ListVal(if (args.isEmpty()) ArrayList() else toPyIterable(args[0]).toMutableList())
        })
        val tupleType = PyVal.TypeVal("tuple", { args, _ ->
            PyVal.TupleVal(if (args.isEmpty()) emptyList() else toPyIterable(args[0]))
        })
        val setType = PyVal.TypeVal("set", { args, _ ->
            val set = LinkedHashSet<PyDictKey>()
            if (args.isNotEmpty()) toPyIterable(args[0]).forEach { set.add(tryDictKey(it, 0)) }
            PyVal.SetVal(set, frozen = false)
        })
        val frozensetType = PyVal.TypeVal("frozenset", { args, _ ->
            val set = LinkedHashSet<PyDictKey>()
            if (args.isNotEmpty()) toPyIterable(args[0]).forEach { set.add(tryDictKey(it, 0)) }
            PyVal.SetVal(set, frozen = true)
        })
        val dictType = PyVal.TypeVal(
            name = "dict",
            ctor = { args, kw ->
                val map = LinkedHashMap<PyDictKey, PyVal>()
                if (args.isNotEmpty()) {
                    val src = args[0]
                    if (src is PyVal.DictVal) map.putAll(src.entries)
                    else toPyIterable(src).forEach { pair ->
                        val p = toPyIterable(pair)
                        if (p.size != 2) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "dictionary update sequence element must have length 2"))
                        map[tryDictKey(p[0], 0)] = p[1]
                    }
                }
                for ((k, v) in kw) map[PyDictKey(PyVal.StrVal(k))] = v
                PyVal.DictVal(map)
            },
            staticAttrs = mapOf(
                "fromkeys" to PyVal.BuiltinFunc("dict.fromkeys") { args, _ ->
                    val map = LinkedHashMap<PyDictKey, PyVal>()
                    val fill = args.getOrNull(1) ?: PyVal.NoneVal
                    for (k in toPyIterable(args[0])) map[tryDictKey(k, 0)] = fill
                    PyVal.DictVal(map)
                }
            )
        )

        val excNames = listOf(
            "BaseException", "Exception", "ValueError", "TypeError", "KeyError",
            "IndexError", "AttributeError", "ZeroDivisionError", "NameError",
            "AssertionError", "RuntimeError", "SyntaxError", "IndentationError", "RecursionError"
        )
        for (en in excNames) {
            builtins[en] = PyVal.TypeVal(en, { args, _ ->
                PyVal.ExceptionVal(en, args.firstOrNull()?.toDisplayString() ?: en)
            })
        }

        builtins["int"] = intType
        builtins["float"] = floatType
        builtins["str"] = strType
        builtins["bool"] = boolType
        builtins["list"] = listType
        builtins["tuple"] = tupleType
        builtins["set"] = setType
        builtins["frozenset"] = frozensetType
        builtins["dict"] = dictType

        builtins["len"] = PyVal.BuiltinFunc("len") { args, _ ->
            val v = args[0]
            PyVal.IntVal(
                when (v) {
                    is PyVal.StrVal -> v.value.length.toLong()
                    is PyVal.ListVal -> v.items.size.toLong()
                    is PyVal.TupleVal -> v.items.size.toLong()
                    is PyVal.SetVal -> v.items.size.toLong()
                    is PyVal.DictVal -> v.entries.size.toLong()
                    else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "object of type '${v.typeName}' has no len()"))
                }
            )
        }
        builtins["abs"] = PyVal.BuiltinFunc("abs") { args, _ ->
            when (val v = args[0]) {
                is PyVal.IntVal -> PyVal.IntVal(abs(v.value))
                is PyVal.BoolVal -> PyVal.IntVal(if (v.value) 1L else 0L)
                is PyVal.FloatVal -> PyVal.FloatVal(abs(v.value))
                else -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "bad operand type for abs()"))
            }
        }
        builtins["round"] = PyVal.BuiltinFunc("round") { args, _ ->
            pyRound(args[0], args.getOrNull(1)?.let { asLong(it).toInt() })
        }
        builtins["pow"] = PyVal.BuiltinFunc("pow") { args, _ ->
            val res = evalBinary(args[0], "**", args[1], 0)
            if (args.size >= 3) evalBinary(res, "%", args[2], 0) else res
        }
        builtins["divmod"] = PyVal.BuiltinFunc("divmod") { args, _ ->
            PyVal.TupleVal(listOf(evalBinary(args[0], "//", args[1], 0), evalBinary(args[0], "%", args[1], 0)))
        }
        builtins["sum"] = PyVal.BuiltinFunc("sum") { args, _ ->
            val items = toPyIterable(args[0])
            var acc: PyVal = args.getOrNull(1) ?: PyVal.IntVal(0)
            for (it in items) acc = evalBinary(acc, "+", it, 0)
            acc
        }
        builtins["min"] = PyVal.BuiltinFunc("min") { args, kw ->
            val items = if (args.size == 1) toPyIterable(args[0]) else args
            if (items.isEmpty()) {
                return@BuiltinFunc kw["default"] ?: throw RaiseSignal(PyVal.ExceptionVal("ValueError", "min() arg is an empty sequence"))
            }
            val keyFn = kw["key"]?.takeUnless { it is PyVal.NoneVal }
            var best = items[0]
            var bestKey = if (keyFn != null) invokeCallable(keyFn, listOf(best), emptyMap(), 0) else best
            for (i in 1 until items.size) {
                val cand = items[i]
                val ck = if (keyFn != null) invokeCallable(keyFn, listOf(cand), emptyMap(), 0) else cand
                if (pyCompare(ck, bestKey) < 0) { best = cand; bestKey = ck }
            }
            best
        }
        builtins["max"] = PyVal.BuiltinFunc("max") { args, kw ->
            val items = if (args.size == 1) toPyIterable(args[0]) else args
            if (items.isEmpty()) {
                return@BuiltinFunc kw["default"] ?: throw RaiseSignal(PyVal.ExceptionVal("ValueError", "max() arg is an empty sequence"))
            }
            val keyFn = kw["key"]?.takeUnless { it is PyVal.NoneVal }
            var best = items[0]
            var bestKey = if (keyFn != null) invokeCallable(keyFn, listOf(best), emptyMap(), 0) else best
            for (i in 1 until items.size) {
                val cand = items[i]
                val ck = if (keyFn != null) invokeCallable(keyFn, listOf(cand), emptyMap(), 0) else cand
                if (pyCompare(ck, bestKey) > 0) { best = cand; bestKey = ck }
            }
            best
        }
        builtins["sorted"] = PyVal.BuiltinFunc("sorted") { args, kw ->
            val items = toPyIterable(args[0])
            val keyFn = kw["key"]?.takeUnless { it is PyVal.NoneVal }
            val rev = kw["reverse"]?.isTruthy() ?: false
            PyVal.ListVal(pySortList(items, keyFn, rev).toMutableList())
        }
        builtins["reversed"] = PyVal.BuiltinFunc("reversed") { args, _ ->
            PyVal.ListVal(toPyIterable(args[0]).reversed().toMutableList())
        }
        builtins["enumerate"] = PyVal.BuiltinFunc("enumerate") { args, kw ->
            val items = toPyIterable(args[0])
            val start = (args.getOrNull(1) ?: kw["start"])?.let { asLong(it) } ?: 0L
            PyVal.ListVal(items.mapIndexedTo(ArrayList()) { idx, v -> PyVal.TupleVal(listOf(PyVal.IntVal(start + idx), v)) })
        }
        builtins["zip"] = PyVal.BuiltinFunc("zip") { args, _ ->
            if (args.isEmpty()) PyVal.ListVal(ArrayList())
            else {
                val lists = args.map { toPyIterable(it) }
                val minLen = lists.minOf { it.size }
                PyVal.ListVal((0 until minLen).mapTo(ArrayList()) { i -> PyVal.TupleVal(lists.map { it[i] }) })
            }
        }
        builtins["range"] = PyVal.BuiltinFunc("range") { args, _ ->
            val start: Long; val stop: Long; val step: Long
            when (args.size) {
                1 -> { start = 0; stop = asLong(args[0]); step = 1 }
                2 -> { start = asLong(args[0]); stop = asLong(args[1]); step = 1 }
                else -> { start = asLong(args[0]); stop = asLong(args[1]); step = asLong(args[2]) }
            }
            if (step == 0L) throw RaiseSignal(PyVal.ExceptionVal("ValueError", "range() arg 3 must not be zero"))
            val out = ArrayList<PyVal>()
            var cur = start
            while (if (step > 0) cur < stop else cur > stop) {
                tick()
                out.add(PyVal.IntVal(cur))
                cur += step
            }
            PyVal.ListVal(out)
        }
        builtins["any"] = PyVal.BuiltinFunc("any") { args, _ -> PyVal.BoolVal(toPyIterable(args[0]).any { it.isTruthy() }) }
        builtins["all"] = PyVal.BuiltinFunc("all") { args, _ -> PyVal.BoolVal(toPyIterable(args[0]).all { it.isTruthy() }) }
        builtins["map"] = PyVal.BuiltinFunc("map") { args, _ ->
            val fn = args[0]
            val iters = args.drop(1).map { toPyIterable(it) }
            val minLen = iters.minOf { it.size }
            PyVal.ListVal((0 until minLen).mapTo(ArrayList()) { i -> invokeCallable(fn, iters.map { it[i] }, emptyMap(), 0) })
        }
        builtins["filter"] = PyVal.BuiltinFunc("filter") { args, _ ->
            val fn = args[0]
            val items = toPyIterable(args[1])
            PyVal.ListVal(items.filterTo(ArrayList()) {
                if (fn is PyVal.NoneVal) it.isTruthy()
                else invokeCallable(fn, listOf(it), emptyMap(), 0).isTruthy()
            })
        }
        builtins["isinstance"] = PyVal.BuiltinFunc("isinstance") { args, _ ->
            val v = args[0]
            val spec = args[1]
            val types = if (spec is PyVal.TupleVal) spec.items else listOf(spec)
            PyVal.BoolVal(types.any { t ->
                val tName = (t as? PyVal.TypeVal)?.name ?: return@any false
                when {
                    v.typeName == tName -> true
                    tName == "int" && v is PyVal.BoolVal -> true
                    tName == "Exception" && v is PyVal.ExceptionVal -> true
                    else -> false
                }
            })
        }
        builtins["type"] = PyVal.BuiltinFunc("type") { args, _ ->
            val tn = args[0].typeName
            (builtins[tn] as? PyVal.TypeVal) ?: PyVal.TypeVal(tn, { _, _ -> throw RaiseSignal(PyVal.ExceptionVal("TypeError", "cannot instantiate '$tn'")) })
        }
        builtins["print"] = PyVal.BuiltinFunc("print") { args, kw ->
            val sep = kw["sep"]?.toDisplayString() ?: " "
            val end = kw["end"]?.toDisplayString() ?: "\n"
            printBuffer.append(args.joinToString(sep) { it.toDisplayString() }).append(end)
            PyVal.NoneVal
        }
        builtins["format"] = PyVal.BuiltinFunc("format") { args, _ ->
            PyVal.StrVal(formatPySpec(args[0], args.getOrNull(1)?.toDisplayString().orEmpty()))
        }
        builtins["repr"] = PyVal.BuiltinFunc("repr") { args, _ -> PyVal.StrVal(args[0].toRepr()) }
        builtins["ascii"] = PyVal.BuiltinFunc("ascii") { args, _ -> PyVal.StrVal(args[0].toAsciiRepr()) }
        builtins["ord"] = PyVal.BuiltinFunc("ord") { args, _ ->
            val s = args[0].toDisplayString()
            if (s.length != 1) throw RaiseSignal(PyVal.ExceptionVal("TypeError", "ord() expected a character"))
            PyVal.IntVal(s[0].code.toLong())
        }
        builtins["chr"] = PyVal.BuiltinFunc("chr") { args, _ -> PyVal.StrVal(asLong(args[0]).toInt().toChar().toString()) }
        builtins["bin"] = PyVal.BuiltinFunc("bin") { args, _ ->
            val n = asLong(args[0]); PyVal.StrVal(if (n < 0) "-0b${abs(n).toString(2)}" else "0b${n.toString(2)}")
        }
        builtins["oct"] = PyVal.BuiltinFunc("oct") { args, _ ->
            val n = asLong(args[0]); PyVal.StrVal(if (n < 0) "-0o${abs(n).toString(8)}" else "0o${n.toString(8)}")
        }
        builtins["hex"] = PyVal.BuiltinFunc("hex") { args, _ ->
            val n = asLong(args[0]); PyVal.StrVal(if (n < 0) "-0x${abs(n).toString(16)}" else "0x${n.toString(16)}")
        }
        builtins["callable"] = PyVal.BuiltinFunc("callable") { args, _ ->
            val v = args[0]
            PyVal.BoolVal(v is PyVal.FuncVal || v is PyVal.BuiltinFunc || v is PyVal.BoundMethod || v is PyVal.TypeVal)
        }
        builtins["id"] = PyVal.BuiltinFunc("id") { args, _ -> PyVal.IntVal(System.identityHashCode(args[0]).toLong()) }

        // Substation Toolkit domain helpers
        builtins["re_find"] = PyVal.BuiltinFunc("re_find") { args, _ ->
            val pat = Regex(args[0].toDisplayString())
            val text = args[1].toDisplayString()
            PyVal.ListVal(pat.findAll(text).mapTo(ArrayList()) { PyVal.StrVal(it.value) })
        }
        builtins["re_sub"] = PyVal.BuiltinFunc("re_sub") { args, _ ->
            val pat = Regex(args[0].toDisplayString())
            PyVal.StrVal(pat.replace(args[2].toDisplayString(), args[1].toDisplayString()))
        }
        builtins["re_match"] = PyVal.BuiltinFunc("re_match") { args, _ ->
            val pat = Regex(args[0].toDisplayString())
            PyVal.BoolVal(pat.containsMatchIn(args[1].toDisplayString()))
        }
        builtins["hhmm_to_min"] = PyVal.BuiltinFunc("hhmm_to_min") { args, _ ->
            PyVal.IntVal((parseHhmmMinutes(args[0].toDisplayString()) ?: 0).toLong())
        }
        builtins["minutes"] = builtins["hhmm_to_min"]!!
        builtins["min_to_hhmm"] = PyVal.BuiltinFunc("min_to_hhmm") { args, _ ->
            PyVal.StrVal(formatMinutesHhmm(asLong(args[0]).toInt()))
        }
        builtins["fmt_dur"] = builtins["min_to_hhmm"]!!
        builtins["hhmm"] = PyVal.BuiltinFunc("hhmm") { args, _ ->
            val s = args[0].toDisplayString().trim()
            val m = parseHhmmMinutes(s) ?: s.toIntOrNull()
            PyVal.StrVal(if (m != null) formatMinutesHhmm(m) else s)
        }
        builtins["time_diff"] = PyVal.BuiltinFunc("time_diff") { args, _ ->
            val se = parseHhmmMinutes(args[0].toDisplayString())
            val tak = parseHhmmMinutes(args[1].toDisplayString())
            if (se == null || tak == null) PyVal.StrVal("")
            else {
                var diff = tak - se
                if (diff < 0) diff += 1440
                PyVal.StrVal(formatMinutesHhmm(diff))
            }
        }
        builtins["dot_fmt"] = PyVal.BuiltinFunc("dot_fmt") { args, _ ->
            val s = args[0].toDisplayString().trim().replace(":", "")
            PyVal.StrVal(if (s.length == 4 && s.all { it.isDigit() }) "${s.substring(0, 2).toInt()}.${s.substring(2, 4)}" else s)
        }
        builtins["safe_int"] = PyVal.BuiltinFunc("safe_int") { args, _ ->
            val def = args.getOrNull(1)?.let { asLong(it) } ?: 0L
            val s = args[0].toDisplayString().trim()
            PyVal.IntVal(s.toLongOrNull() ?: s.toDoubleOrNull()?.toLong() ?: def)
        }
        builtins["safe_float"] = PyVal.BuiltinFunc("safe_float") { args, _ ->
            val def = args.getOrNull(1)?.let { asDouble(it) } ?: 0.0
            PyVal.FloatVal(args[0].toDisplayString().trim().toDoubleOrNull() ?: def)
        }
        builtins["join_non_empty"] = PyVal.BuiltinFunc("join_non_empty") { args, _ ->
            val sep = args[0].toDisplayString()
            val items = toPyIterable(args[1]).filter { it !is PyVal.NoneVal && it.toDisplayString().isNotEmpty() }
            PyVal.StrVal(items.joinToString(sep) { it.toDisplayString() })
        }
        builtins["unique"] = PyVal.BuiltinFunc("unique") { args, _ ->
            val seen = LinkedHashSet<PyDictKey>()
            val out = ArrayList<PyVal>()
            for (v in toPyIterable(args[0])) {
                if (seen.add(tryDictKey(v, 0))) out.add(v)
            }
            PyVal.ListVal(out)
        }
        builtins["contains"] = PyVal.BuiltinFunc("contains") { args, _ ->
            val container = args[0]
            val target = args[1]
            PyVal.BoolVal(
                if (container is PyVal.StrVal) container.value.contains(target.toDisplayString(), ignoreCase = true)
                else evalContains(target, container, 0)
            )
        }
        builtins["to_dict"] = PyVal.BuiltinFunc("to_dict") { args, _ ->
            val map = LinkedHashMap<PyDictKey, PyVal>()
            for (pair in toPyIterable(args[0])) {
                val p = toPyIterable(pair)
                if (p.size == 2) map[tryDictKey(p[0], 0)] = p[1]
            }
            PyVal.DictVal(map)
        }
    }
}

private val STR_METHODS = setOf(
    "upper", "lower", "casefold", "capitalize", "title", "swapcase",
    "strip", "lstrip", "rstrip", "removeprefix", "removesuffix", "zfill",
    "replace", "split", "rsplit", "splitlines", "join",
    "find", "rfind", "index", "rindex", "count",
    "startswith", "endswith",
    "isdigit", "isnumeric", "isdecimal", "isalpha", "isalnum", "isspace",
    "isupper", "islower", "istitle", "isascii", "isidentifier",
    "expandtabs", "partition", "rpartition", "center", "ljust", "rjust", "format"
)
private val LIST_METHODS = setOf("append", "extend", "insert", "pop", "remove", "clear", "copy", "reverse", "index", "count", "sort")
private val DICT_METHODS = setOf("get", "keys", "values", "items", "setdefault", "update", "pop", "popitem", "clear", "copy")

private fun clampStrIdx(raw: Int, len: Int): Int {
    val i = if (raw < 0) raw + len else raw
    return i.coerceIn(0, len)
}

private fun stripChars(s: String, charsArg: PyVal?, left: Boolean, right: Boolean): String {
    val predicate: (Char) -> Boolean = if (charsArg == null || charsArg is PyVal.NoneVal) {
        { it.isWhitespace() }
    } else {
        val set = charsArg.toDisplayString().toSet()
        ({ ch: Char -> ch in set })
    }
    var a = 0
    var b = s.length
    if (left) while (a < b && predicate(s[a])) a++
    if (right) while (b > a && predicate(s[b - 1])) b--
    return s.substring(a, b)
}

private fun pyReplace(s: String, old: String, new: String, count: Int): String {
    if (count == 0) return s
    if (count < 0) return s.replace(old, new)
    if (old.isEmpty()) return s
    val sb = StringBuilder()
    var idx = 0; var done = 0
    while (done < count) {
        val f = s.indexOf(old, idx)
        if (f < 0) break
        sb.append(s, idx, f).append(new)
        idx = f + old.length
        done++
    }
    sb.append(s, idx, s.length)
    return sb.toString()
}

private fun pySplit(s: String, sepArg: PyVal?, maxSplit: Int, right: Boolean): PyVal.ListVal {
    if (sepArg == null || sepArg is PyVal.NoneVal) {
        val words = s.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return PyVal.ListVal(ArrayList())
        if (maxSplit < 0 || words.size <= maxSplit + 1) return PyVal.ListVal(words.mapTo(ArrayList()) { PyVal.StrVal(it) })
        return PyVal.ListVal(
            if (!right) (words.take(maxSplit) + words.drop(maxSplit).joinToString(" ")).mapTo(ArrayList()) { PyVal.StrVal(it) }
            else (listOf(words.dropLast(maxSplit).joinToString(" ")) + words.takeLast(maxSplit)).mapTo(ArrayList()) { PyVal.StrVal(it) }
        )
    }
    val sep = sepArg.toDisplayString()
    if (sep.isEmpty()) throw ScriptError("empty separator", errorType = "ValueError")
    val parts = s.split(sep)
    if (maxSplit < 0 || parts.size <= maxSplit + 1) return PyVal.ListVal(parts.mapTo(ArrayList()) { PyVal.StrVal(it) })
    return PyVal.ListVal(
        if (!right) (parts.take(maxSplit) + parts.drop(maxSplit).joinToString(sep)).mapTo(ArrayList()) { PyVal.StrVal(it) }
        else (listOf(parts.dropLast(maxSplit).joinToString(sep)) + parts.takeLast(maxSplit)).mapTo(ArrayList()) { PyVal.StrVal(it) }
    )
}

private fun pySplitLines(s: String, keepEnds: Boolean): PyVal.ListVal {
    val out = ArrayList<PyVal>()
    var i = 0; var start = 0
    while (i < s.length) {
        val ch = s[i]
        if (ch == '\r' || ch == '\n') {
            val endLen = if (ch == '\r' && i + 1 < s.length && s[i + 1] == '\n') 2 else 1
            out.add(PyVal.StrVal(s.substring(start, if (keepEnds) i + endLen else i)))
            i += endLen; start = i
        } else i++
    }
    if (start < s.length) out.add(PyVal.StrVal(s.substring(start)))
    return PyVal.ListVal(out)
}

private fun titleCase(s: String): String {
    val sb = StringBuilder(s.length)
    var prevCased = false
    for (ch in s) {
        if (ch.isLetter()) {
            sb.append(if (prevCased) ch.lowercaseChar() else ch.uppercaseChar())
            prevCased = true
        } else {
            sb.append(ch)
            prevCased = false
        }
    }
    return sb.toString()
}

private fun isTitleCase(s: String): Boolean {
    var prevCased = false; var sawCased = false
    for (ch in s) {
        if (ch.isUpperCase()) {
            if (prevCased) return false
            prevCased = true; sawCased = true
        } else if (ch.isLowerCase()) {
            if (!prevCased) return false
            sawCased = true
        } else prevCased = false
    }
    return sawCased
}

private fun pyExpandTabs(s: String, tabSize: Int): PyVal.StrVal {
    val sb = StringBuilder(); var col = 0
    for (ch in s) {
        when (ch) {
            '\t' -> {
                val spaces = if (tabSize > 0) tabSize - (col % tabSize) else 0
                repeat(spaces) { sb.append(' ') }; col += spaces
            }
            '\n', '\r' -> { sb.append(ch); col = 0 }
            else -> { sb.append(ch); col++ }
        }
    }
    return PyVal.StrVal(sb.toString())
}

private fun parseHhmmMinutes(raw: String): Int? {
    val clean = raw.trim().replace(":", "").replace(".", "")
    if (clean.length !in 3..4 || !clean.all { it.isDigit() }) return null
    val padded = clean.padStart(4, '0')
    val h = padded.substring(0, 2).toIntOrNull() ?: return null
    val m = padded.substring(2, 4).toIntOrNull() ?: return null
    return h * 60 + m
}

private fun formatMinutesHhmm(totalMin: Int): String {
    val safe = totalMin.coerceAtLeast(0)
    return String.format(Locale.US, "%02d%02d", safe / 60, safe % 60)
}
