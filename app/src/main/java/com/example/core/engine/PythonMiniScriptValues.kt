package com.example.core.engine

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

internal sealed class PyVal {
    abstract val typeName: String
    abstract fun isTruthy(): Boolean
    abstract fun toDisplayString(): String
    abstract fun toRepr(): String
    open fun toAsciiRepr(): String = escapeNonAscii(toRepr())

    data object NoneVal : PyVal() {
        override val typeName: String = "NoneType"
        override fun isTruthy(): Boolean = false
        override fun toDisplayString(): String = "None"
        override fun toRepr(): String = "None"
    }

    data class BoolVal(val value: Boolean) : PyVal() {
        override val typeName: String = "bool"
        override fun isTruthy(): Boolean = value
        override fun toDisplayString(): String = if (value) "True" else "False"
        override fun toRepr(): String = toDisplayString()
    }

    data class IntVal(val value: Long) : PyVal() {
        override val typeName: String = "int"
        override fun isTruthy(): Boolean = value != 0L
        override fun toDisplayString(): String = value.toString()
        override fun toRepr(): String = value.toString()
    }

    data class FloatVal(val value: Double) : PyVal() {
        override val typeName: String = "float"
        override fun isTruthy(): Boolean = value != 0.0 && !value.isNaN()
        override fun toDisplayString(): String = formatPyFloat(value)
        override fun toRepr(): String = formatPyFloat(value)
    }

    data class StrVal(val value: String) : PyVal() {
        override val typeName: String = "str"
        override fun isTruthy(): Boolean = value.isNotEmpty()
        override fun toDisplayString(): String = value
        override fun toRepr(): String = pyReprString(value)
    }

    data class ListVal(val items: MutableList<PyVal>) : PyVal() {
        override val typeName: String = "list"
        override fun isTruthy(): Boolean = items.isNotEmpty()
        override fun toDisplayString(): String = toRepr()
        override fun toRepr(): String = items.joinToString(", ", "[", "]") { it.toRepr() }
    }

    data class TupleVal(val items: List<PyVal>) : PyVal() {
        override val typeName: String = "tuple"
        override fun isTruthy(): Boolean = items.isNotEmpty()
        override fun toDisplayString(): String = toRepr()
        override fun toRepr(): String = when (items.size) {
            0 -> "()"
            1 -> "(${items[0].toRepr()},)"
            else -> items.joinToString(", ", "(", ")") { it.toRepr() }
        }
    }

    data class SetVal(val items: LinkedHashSet<PyDictKey>, val frozen: Boolean = false) : PyVal() {
        override val typeName: String = if (frozen) "frozenset" else "set"
        override fun isTruthy(): Boolean = items.isNotEmpty()
        override fun toDisplayString(): String = toRepr()
        override fun toRepr(): String {
            if (items.isEmpty()) return if (frozen) "frozenset()" else "set()"
            val inner = items.joinToString(", ") { it.value.toRepr() }
            return if (frozen) "frozenset({$inner})" else "{$inner}"
        }
    }

    data class DictVal(val entries: LinkedHashMap<PyDictKey, PyVal>) : PyVal() {
        override val typeName: String = "dict"
        override fun isTruthy(): Boolean = entries.isNotEmpty()
        override fun toDisplayString(): String = toRepr()
        override fun toRepr(): String = entries.entries.joinToString(", ", "{", "}") { (k, v) ->
            "${k.value.toRepr()}: ${v.toRepr()}"
        }
    }

    data class FuncVal(
        val name: String,
        val params: List<PyParam>,
        val body: List<PyStmt>?,
        val exprBody: PyExpr?,
        val closure: EnvScope,
        val defaults: Map<String, PyVal>
    ) : PyVal() {
        override val typeName: String = "function"
        override fun isTruthy(): Boolean = true
        override fun toDisplayString(): String = "<function $name>"
        override fun toRepr(): String = "<function $name>"
    }

    data class BuiltinFunc(
        val name: String,
        val invoke: (List<PyVal>, Map<String, PyVal>) -> PyVal
    ) : PyVal() {
        override val typeName: String = "builtin_function_or_method"
        override fun isTruthy(): Boolean = true
        override fun toDisplayString(): String = "<built-in function $name>"
        override fun toRepr(): String = "<built-in function $name>"
    }

    data class BoundMethod(
        val name: String,
        val invoke: (List<PyVal>, Map<String, PyVal>) -> PyVal
    ) : PyVal() {
        override val typeName: String = "builtin_function_or_method"
        override fun isTruthy(): Boolean = true
        override fun toDisplayString(): String = "<built-in method $name>"
        override fun toRepr(): String = "<built-in method $name>"
    }

    data class TypeVal(
        val name: String,
        val ctor: (List<PyVal>, Map<String, PyVal>) -> PyVal,
        val staticAttrs: Map<String, PyVal> = emptyMap()
    ) : PyVal() {
        override val typeName: String = "type"
        override fun isTruthy(): Boolean = true
        override fun toDisplayString(): String = "<class '$name'>"
        override fun toRepr(): String = "<class '$name'>"
    }

    data class ExceptionVal(val excType: String, val message: String) : PyVal() {
        override val typeName: String = excType
        override fun isTruthy(): Boolean = true
        override fun toDisplayString(): String = message
        override fun toRepr(): String = "$excType(${pyReprString(message)})"
    }
}

internal class PyDictKey(val value: PyVal) {
    init {
        when (value) {
            is PyVal.NoneVal, is PyVal.BoolVal, is PyVal.IntVal, is PyVal.FloatVal, is PyVal.StrVal -> Unit
            is PyVal.TupleVal -> value.items.forEach { PyDictKey(it) }
            is PyVal.SetVal -> {
                if (!value.frozen) {
                    throw ScriptError("unhashable type: 'set'", errorType = "TypeError")
                }
            }
            else -> throw ScriptError("unhashable type: '${value.typeName}'", errorType = "TypeError")
        }
    }

    override fun hashCode(): Int = when (value) {
        is PyVal.NoneVal -> 0
        is PyVal.BoolVal -> if (value.value) 1 else 0
        is PyVal.IntVal -> value.value.hashCode()
        is PyVal.FloatVal -> {
            val d = value.value
            if (d.isFinite() && d == floor(d) && abs(d) <= Long.MAX_VALUE.toDouble()) {
                d.toLong().hashCode()
            } else if (d == 0.0) {
                0L.hashCode()
            } else {
                d.hashCode()
            }
        }
        is PyVal.StrVal -> value.value.hashCode()
        is PyVal.TupleVal -> {
            var h = 17
            for (it in value.items) h = 31 * h + PyDictKey(it).hashCode()
            h
        }
        is PyVal.SetVal -> value.items.sumOf { it.hashCode() }
        else -> 0
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PyDictKey) return false
        return pyEquals(this.value, other.value)
    }
}

internal class EnvScope(val parent: EnvScope? = null) {
    val vars = HashMap<String, PyVal>()
    val globals = HashSet<String>()
    val nonlocals = HashSet<String>()

    fun root(): EnvScope {
        var cur = this
        while (true) {
            val p = cur.parent ?: return cur
            cur = p
        }
    }

    fun get(name: String): PyVal? {
        if (name in globals) return root().vars[name]
        var cur: EnvScope? = this
        while (cur != null) {
            if (cur.vars.containsKey(name)) return cur.vars[name]
            cur = cur.parent
        }
        return null
    }

    fun set(name: String, value: PyVal) {
        if (name in globals) {
            root().vars[name] = value
            return
        }
        if (name in nonlocals) {
            var cur = parent
            while (cur != null && cur.parent != null) {
                if (cur.vars.containsKey(name)) {
                    cur.vars[name] = value
                    return
                }
                cur = cur.parent
            }
            if (parent != null) {
                parent.vars[name] = value
                return
            }
        }
        vars[name] = value
    }

    fun delete(name: String): Boolean {
        if (name in globals) return root().vars.remove(name) != null
        return vars.remove(name) != null
    }
}

internal fun formatPyFloat(v: Double): String = when {
    v.isNaN() -> "nan"
    v.isInfinite() -> if (v > 0) "inf" else "-inf"
    v == 0.0 -> if (java.lang.Double.doubleToRawLongBits(v) < 0L) "-0.0" else "0.0"
    else -> v.toString()
}

internal fun pyReprString(raw: String): String {
    val useDouble = raw.contains('\'') && !raw.contains('"')
    val quote = if (useDouble) '"' else '\''
    val sb = StringBuilder(raw.length + 2)
    sb.append(quote)
    for (ch in raw) {
        when (ch) {
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            '\b' -> sb.append("\\b")
            quote -> sb.append('\\').append(quote)
            else -> {
                if (ch.code < 32 || ch.code == 127) {
                    sb.append(String.format(Locale.US, "\\x%02x", ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
    }
    sb.append(quote)
    return sb.toString()
}

internal fun escapeNonAscii(s: String): String = buildString(s.length) {
    for (ch in s) {
        if (ch.code in 0..127) append(ch)
        else if (ch.code <= 0xFF) append(String.format(Locale.US, "\\x%02x", ch.code))
        else append(String.format(Locale.US, "\\u%04x", ch.code))
    }
}

internal fun isNumeric(v: PyVal): Boolean = v is PyVal.IntVal || v is PyVal.FloatVal || v is PyVal.BoolVal

internal fun asLong(v: PyVal): Long = when (v) {
    is PyVal.IntVal -> v.value
    is PyVal.BoolVal -> if (v.value) 1L else 0L
    else -> throw ScriptError("Integer expected, got '${v.typeName}'", errorType = "TypeError")
}

internal fun asDouble(v: PyVal): Double = when (v) {
    is PyVal.FloatVal -> v.value
    is PyVal.IntVal -> v.value.toDouble()
    is PyVal.BoolVal -> if (v.value) 1.0 else 0.0
    else -> throw ScriptError("Number expected, got '${v.typeName}'", errorType = "TypeError")
}

internal fun pyEquals(a: PyVal, b: PyVal): Boolean {
    if (a === b && a !is PyVal.FloatVal) return true
    if (isNumeric(a) && isNumeric(b)) {
        val da = asDouble(a)
        val db = asDouble(b)
        if (da.isNaN() || db.isNaN()) return false
        return if ((a is PyVal.IntVal || a is PyVal.BoolVal) && (b is PyVal.IntVal || b is PyVal.BoolVal)) {
            asLong(a) == asLong(b)
        } else {
            da == db
        }
    }
    return when {
        a is PyVal.NoneVal && b is PyVal.NoneVal -> true
        a is PyVal.StrVal && b is PyVal.StrVal -> a.value == b.value
        a is PyVal.ListVal && b is PyVal.ListVal -> {
            a.items.size == b.items.size && a.items.indices.all { pyEquals(a.items[it], b.items[it]) }
        }
        a is PyVal.TupleVal && b is PyVal.TupleVal -> {
            a.items.size == b.items.size && a.items.indices.all { pyEquals(a.items[it], b.items[it]) }
        }
        a is PyVal.SetVal && b is PyVal.SetVal -> {
            a.items.size == b.items.size && a.items.all { it in b.items }
        }
        a is PyVal.DictVal && b is PyVal.DictVal -> {
            a.entries.size == b.entries.size && a.entries.all { (k, v) ->
                val bv = b.entries[k]
                bv != null && pyEquals(v, bv)
            }
        }
        a is PyVal.TypeVal && b is PyVal.TypeVal -> a.name == b.name
        else -> false
    }
}

internal fun pyCompare(a: PyVal, b: PyVal): Int {
    if (isNumeric(a) && isNumeric(b)) {
        return asDouble(a).compareTo(asDouble(b))
    }
    if (a is PyVal.StrVal && b is PyVal.StrVal) {
        return a.value.compareTo(b.value)
    }
    if (a is PyVal.ListVal && b is PyVal.ListVal) {
        val minSize = minOf(a.items.size, b.items.size)
        for (i in 0 until minSize) {
            val c = pyCompare(a.items[i], b.items[i])
            if (c != 0) return c
        }
        return a.items.size.compareTo(b.items.size)
    }
    if (a is PyVal.TupleVal && b is PyVal.TupleVal) {
        val minSize = minOf(a.items.size, b.items.size)
        for (i in 0 until minSize) {
            val c = pyCompare(a.items[i], b.items[i])
            if (c != 0) return c
        }
        return a.items.size.compareTo(b.items.size)
    }
    throw ScriptError("'${a.typeName}' aur '${b.typeName}' ko compare nahi kar sakte", errorType = "TypeError")
}

internal fun pyFloorDivLong(a: Long, b: Long): Long {
    if (b == 0L) throw ScriptError("division by zero", errorType = "ZeroDivisionError")
    return Math.floorDiv(a, b)
}

internal fun pyModLong(a: Long, b: Long): Long {
    if (b == 0L) throw ScriptError("integer modulo by zero", errorType = "ZeroDivisionError")
    return Math.floorMod(a, b)
}

internal fun pyFloorDivDouble(a: Double, b: Double): Double {
    if (b == 0.0) throw ScriptError("float floor division by zero", errorType = "ZeroDivisionError")
    return floor(a / b)
}

internal fun pyModDouble(a: Double, b: Double): Double {
    if (b == 0.0) throw ScriptError("float modulo", errorType = "ZeroDivisionError")
    val r = a % b
    return if (r != 0.0 && (r < 0) != (b < 0)) r + b else r
}

internal fun pyRound(num: PyVal, ndigits: Int?): PyVal {
    if (!isNumeric(num)) throw ScriptError("round() ko number chahiye", errorType = "TypeError")
    val d = asDouble(num)
    if (!d.isFinite()) return if (ndigits == null) throw ScriptError("cannot convert float NaN/inf to integer", errorType = "ValueError") else num
    val bd = BigDecimal.valueOf(d)
    return if (ndigits == null) {
        PyVal.IntVal(bd.setScale(0, RoundingMode.HALF_EVEN).longValueExact())
    } else {
        val rounded = bd.setScale(ndigits, RoundingMode.HALF_EVEN)
        if (num is PyVal.IntVal || num is PyVal.BoolVal) {
            PyVal.IntVal(rounded.toLong())
        } else {
            PyVal.FloatVal(rounded.toDouble())
        }
    }
}

internal fun toPyIterable(v: PyVal): List<PyVal> = when (v) {
    is PyVal.ListVal -> v.items.toList()
    is PyVal.TupleVal -> v.items
    is PyVal.SetVal -> v.items.map { it.value }
    is PyVal.DictVal -> v.entries.keys.map { it.value }
    is PyVal.StrVal -> v.value.map { PyVal.StrVal(it.toString()) }
    else -> throw ScriptError("'${v.typeName}' object is not iterable", errorType = "TypeError")
}

internal fun normalizeSliceIndices(len: Int, start: Int?, stop: Int?, step: Int): Triple<Int, Int, Int> {
    if (step == 0) throw ScriptError("slice step cannot be zero", errorType = "ValueError")
    return if (step > 0) {
        val s = if (start == null) 0 else if (start < 0) (start + len).coerceAtLeast(0) else start.coerceAtMost(len)
        val e = if (stop == null) len else if (stop < 0) (stop + len).coerceAtLeast(0) else stop.coerceAtMost(len)
        Triple(s, e, step)
    } else {
        val s = if (start == null) len - 1 else if (start < 0) (start + len).coerceAtLeast(-1) else start.coerceAtMost(len - 1)
        val e = if (stop == null) -1 else if (stop < 0) (stop + len).coerceAtLeast(-1) else stop.coerceAtMost(len - 1)
        Triple(s, e, step)
    }
}

internal fun sliceIndices(len: Int, start: Int?, stop: Int?, step: Int): List<Int> {
    val (s, e, st) = normalizeSliceIndices(len, start, stop, step)
    val res = ArrayList<Int>()
    var i = s
    if (st > 0) {
        while (i < e) { res.add(i); i += st }
    } else {
        while (i > e) { res.add(i); i += st }
    }
    return res
}

internal val PY_FORMAT_SPEC_REGEX = Regex("""^(?:(.)?([<>=^]))?([+\- ])?(#)?(0)?(\d+)?([,_])?(?:\.(\d+))?([bcdeEfFgGnosxX%])?$""")

internal fun isValidPyFormatSpec(spec: String): Boolean =
    spec.isEmpty() || PY_FORMAT_SPEC_REGEX.matches(spec)

internal fun formatPySpec(value: PyVal, spec: String): String {
    if (spec.isEmpty()) return value.toDisplayString()
    // [[fill]align][sign][#][0][width][grouping][.precision][type]
    val m = PY_FORMAT_SPEC_REGEX.matchEntire(spec)
        ?: throw ScriptError("Invalid format specifier '$spec'", errorType = "ValueError")
    val fillGroup = m.groupValues[1]
    val alignGroup = m.groupValues[2]
    val sign = m.groupValues[3]
    val alt = m.groupValues[4].isNotEmpty()
    val zeroPad = m.groupValues[5].isNotEmpty()
    val width = m.groupValues[6].toIntOrNull() ?: 0
    val grouping = m.groupValues[7]
    val precision = m.groupValues[8].toIntOrNull()
    val type = m.groupValues[9]

    var fill = if (fillGroup.isNotEmpty()) fillGroup[0] else if (zeroPad && alignGroup.isEmpty()) '0' else ' '
    var align = if (alignGroup.isNotEmpty()) alignGroup[0] else if (zeroPad) '=' else '\u0000'

    var prefix = ""
    var body: String

    when (type) {
        "d" -> {
            val l = if (isNumeric(value)) asLong(value) else throw ScriptError("Unknown format code 'd' for '${value.typeName}'", errorType = "ValueError")
            if (l < 0) prefix = "-" else if (sign == "+" || sign == " ") prefix = sign
            body = abs(l).toString()
            if (grouping.isNotEmpty()) body = applyGrouping(body, grouping[0])
            if (align == '\u0000') align = '>'
        }
        "b", "o", "x", "X" -> {
            val l = if (isNumeric(value)) asLong(value) else throw ScriptError("Unknown format code '$type' for '${value.typeName}'", errorType = "ValueError")
            val neg = l < 0
            val a = abs(l)
            val radix = when (type) { "b" -> 2; "o" -> 8; else -> 16 }
            var digits = a.toString(radix)
            if (type == "X") digits = digits.uppercase(Locale.US)
            val basePfx = if (alt) when (type) { "b" -> "0b"; "o" -> "0o"; "x" -> "0x"; else -> "0X" } else ""
            prefix = (if (neg) "-" else if (sign == "+" || sign == " ") sign else "") + basePfx
            body = digits
            if (align == '\u0000') align = '>'
        }
        "f", "F", "%" -> {
            val d = if (isNumeric(value)) asDouble(value) else throw ScriptError("Unknown format code '$type' for '${value.typeName}'", errorType = "ValueError")
            val prec = precision ?: 6
            val scaled = if (type == "%") d * 100.0 else d
            if (scaled.isNaN()) {
                body = if (type == "F") "NAN" else "nan"
            } else if (scaled.isInfinite()) {
                prefix = if (scaled < 0) "-" else if (sign == "+" || sign == " ") sign else ""
                body = if (type == "F") "INF" else "inf"
            } else {
                val neg = scaled < 0 || java.lang.Double.doubleToRawLongBits(scaled) == java.lang.Double.doubleToRawLongBits(-0.0)
                prefix = if (neg) "-" else if (sign == "+" || sign == " ") sign else ""
                val fmt = String.format(Locale.US, "%.${prec}f", abs(scaled))
                body = if (grouping.isNotEmpty()) {
                    val dotIdx = fmt.indexOf('.')
                    if (dotIdx >= 0) applyGrouping(fmt.substring(0, dotIdx), grouping[0]) + fmt.substring(dotIdx)
                    else applyGrouping(fmt, grouping[0])
                } else fmt
                if (type == "%") body += "%"
            }
            if (align == '\u0000') align = '>'
        }
        "e", "E" -> {
            val d = if (isNumeric(value)) asDouble(value) else throw ScriptError("Unknown format code '$type' for '${value.typeName}'", errorType = "ValueError")
            val prec = precision ?: 6
            val neg = d < 0
            prefix = if (neg) "-" else if (sign == "+" || sign == " ") sign else ""
            body = String.format(Locale.US, "%.${prec}$type", abs(d))
            if (align == '\u0000') align = '>'
        }
        "g", "G" -> {
            val d = if (isNumeric(value)) asDouble(value) else throw ScriptError("Unknown format code '$type' for '${value.typeName}'", errorType = "ValueError")
            val prec = precision ?: 6
            val neg = d < 0
            prefix = if (neg) "-" else if (sign == "+" || sign == " ") sign else ""
            body = String.format(Locale.US, "%.${prec}$type", abs(d))
            if (align == '\u0000') align = '>'
        }
        "s" -> {
            var s = value.toDisplayString()
            if (precision != null && precision < s.length) s = s.substring(0, precision)
            body = s
            if (align == '\u0000') align = '<'
        }
        else -> {
            if (isNumeric(value) && value !is PyVal.BoolVal && (precision != null || grouping.isNotEmpty())) {
                val d = asDouble(value)
                if (d < 0) prefix = "-" else if (sign == "+" || sign == " ") prefix = sign
                val fmt = if (precision != null) String.format(Locale.US, "%.${precision}f", abs(d))
                else if (value is PyVal.IntVal) abs(value.value).toString()
                else formatPyFloat(abs(d))
                body = if (grouping.isNotEmpty()) {
                    val dotIdx = fmt.indexOf('.')
                    if (dotIdx >= 0) applyGrouping(fmt.substring(0, dotIdx), grouping[0]) + fmt.substring(dotIdx)
                    else applyGrouping(fmt, grouping[0])
                } else fmt
                if (align == '\u0000') align = '>'
            } else {
                var s = value.toDisplayString()
                if (precision != null && precision < s.length && value is PyVal.StrVal) {
                    s = s.substring(0, precision)
                }
                body = s
                if (align == '\u0000') align = if (isNumeric(value) && value !is PyVal.BoolVal) '>' else '<'
            }
        }
    }

    val total = prefix.length + body.length
    if (total >= width) return prefix + body
    val padCount = width - total
    return when (align) {
        '<' -> prefix + body + fill.toString().repeat(padCount)
        '>' -> fill.toString().repeat(padCount) + prefix + body
        '=' -> prefix + fill.toString().repeat(padCount) + body
        '^' -> {
            val left = padCount / 2
            val right = padCount - left
            fill.toString().repeat(left) + prefix + body + fill.toString().repeat(right)
        }
        else -> prefix + body + fill.toString().repeat(padCount)
    }
}

private fun applyGrouping(digits: String, sep: Char): String {
    if (digits.length <= 3) return digits
    val sb = StringBuilder(digits.length + digits.length / 3)
    var count = 0
    for (i in digits.lastIndex downTo 0) {
        if (count > 0 && count % 3 == 0) sb.append(sep)
        sb.append(digits[i])
        count++
    }
    return sb.reverse().toString()
}
