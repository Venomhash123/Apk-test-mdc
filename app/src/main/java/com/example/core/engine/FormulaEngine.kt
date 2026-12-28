package com.example.core.engine

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * Pure-Kotlin formula evaluator for customizable Register & 33 kV Report calculations.
 *
 * Supports:
 * - Arithmetic: `+`, `-`, `*`, `/`, `%`, parentheses `(...)`, unary `-`/`+`
 * - Comparisons: `==`, `!=`, `<`, `<=`, `>`, `>=`
 * - Logic: `and`/`&&`, `or`/`||`, `not`/`!`
 * - Literals: integers, decimals, `"strings"`, `'strings'`, `true`, `false`
 * - Variables: case-insensitive keys from `vars` map
 * - Functions: MIN, MAX, AVG, SUM, ABS, ROUND, FLOOR, CEIL, IF, DUR, HHMM, DOT, CLAMP,
 *   CONCAT, LEN, UPPER, LOWER, COALESCE
 */
object FormulaEngine {

    private enum class TokType {
        NUM, STR, IDENT, OP, LPAREN, RPAREN, COMMA, EOF
    }

    private data class Tok(val type: TokType, val text: String, val pos: Int)

    data class EvalResult(
        val text: String,
        val number: Double?,
        val error: String? = null
    )

    fun validate(expression: String): String? {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return "Formula empty hai"
        return try {
            val tokens = tokenize(trimmed)
            val parser = Parser(tokens, emptyMap())
            parser.parseExpr()
            if (parser.peek().type != TokType.EOF) {
                "Unexpected token '${parser.peek().text}' at pos ${parser.peek().pos + 1}"
            } else null
        } catch (e: IllegalArgumentException) {
            e.message ?: "Invalid formula"
        }
    }

    fun evaluate(expression: String, vars: Map<String, String>): EvalResult {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return EvalResult("", null)
        return try {
            val ciVars = HashMap<String, String>(vars.size * 2)
            vars.forEach { (k, v) -> ciVars[k.lowercase()] = v }
            val tokens = tokenize(trimmed)
            val parser = Parser(tokens, ciVars)
            val raw = parser.parseExpr()
            if (parser.peek().type != TokType.EOF) {
                return EvalResult("", null, "Unexpected token '${parser.peek().text}'")
            }
            val num = when (raw) {
                is Double -> raw
                is Boolean -> if (raw) 1.0 else 0.0
                is String -> raw.toDoubleOrNull()
                else -> null
            }
            val text = when (raw) {
                is Double -> formatNumber(raw)
                is Boolean -> if (raw) "true" else "false"
                is String -> raw
                else -> ""
            }
            EvalResult(text = text, number = num, error = null)
        } catch (e: IllegalArgumentException) {
            EvalResult("", null, e.message ?: "Formula error")
        }
    }

    fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        val r = round(value)
        return if (abs(value - r) < 1e-9) {
            r.toLong().toString()
        } else {
            val rounded2 = round(value * 100.0) / 100.0
            val s = rounded2.toString()
            if (s.endsWith(".0")) s.dropLast(2) else s
        }
    }

    private fun tokenize(input: String): List<Tok> {
        val out = ArrayList<Tok>()
        var i = 0
        val n = input.length
        while (i < n) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c == '(' -> { out.add(Tok(TokType.LPAREN, "(", i)); i++ }
                c == ')' -> { out.add(Tok(TokType.RPAREN, ")", i)); i++ }
                c == ',' -> { out.add(Tok(TokType.COMMA, ",", i)); i++ }
                c == '"' || c == '\'' -> {
                    val start = i
                    val quote = c
                    i++
                    val sb = StringBuilder()
                    var closed = false
                    while (i < n) {
                        val ch = input[i]
                        if (ch == '\\' && i + 1 < n) {
                            when (input[i + 1]) {
                                'n' -> sb.append('\n')
                                't' -> sb.append('\t')
                                '\\' -> sb.append('\\')
                                '"' -> sb.append('"')
                                '\'' -> sb.append('\'')
                                else -> sb.append(input[i + 1])
                            }
                            i += 2
                        } else if (ch == quote) {
                            i++
                            closed = true
                            break
                        } else {
                            sb.append(ch)
                            i++
                        }
                    }
                    if (!closed) throw IllegalArgumentException("Unclosed string at pos ${start + 1}")
                    out.add(Tok(TokType.STR, sb.toString(), start))
                }
                c.isDigit() || (c == '.' && i + 1 < n && input[i + 1].isDigit()) -> {
                    val start = i
                    var seenDot = false
                    while (i < n && (input[i].isDigit() || input[i] == '.')) {
                        if (input[i] == '.') {
                            if (seenDot) throw IllegalArgumentException("Invalid number at pos ${start + 1}")
                            seenDot = true
                        }
                        i++
                    }
                    out.add(Tok(TokType.NUM, input.substring(start, i), start))
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < n && (input[i].isLetterOrDigit() || input[i] == '_' || input[i] == '.')) {
                        i++
                    }
                    val word = input.substring(start, i)
                    out.add(Tok(TokType.IDENT, word, start))
                }
                c == '+' || c == '-' || c == '*' || c == '/' || c == '%' -> {
                    out.add(Tok(TokType.OP, c.toString(), i)); i++
                }
                c == '=' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        out.add(Tok(TokType.OP, "==", i)); i += 2
                    } else {
                        out.add(Tok(TokType.OP, "==", i)); i++
                    }
                }
                c == '!' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        out.add(Tok(TokType.OP, "!=", i)); i += 2
                    } else {
                        out.add(Tok(TokType.OP, "!", i)); i++
                    }
                }
                c == '<' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        out.add(Tok(TokType.OP, "<=", i)); i += 2
                    } else {
                        out.add(Tok(TokType.OP, "<", i)); i++
                    }
                }
                c == '>' -> {
                    if (i + 1 < n && input[i + 1] == '=') {
                        out.add(Tok(TokType.OP, ">=", i)); i += 2
                    } else {
                        out.add(Tok(TokType.OP, ">", i)); i++
                    }
                }
                c == '&' && i + 1 < n && input[i + 1] == '&' -> {
                    out.add(Tok(TokType.OP, "&&", i)); i += 2
                }
                c == '|' && i + 1 < n && input[i + 1] == '|' -> {
                    out.add(Tok(TokType.OP, "||", i)); i += 2
                }
                else -> throw IllegalArgumentException("Unexpected character '$c' at pos ${i + 1}")
            }
        }
        out.add(Tok(TokType.EOF, "", n))
        return out
    }

    private class Parser(
        private val tokens: List<Tok>,
        private val vars: Map<String, String>
    ) {
        private var idx = 0

        fun peek(): Tok = tokens.getOrElse(idx) { tokens.last() }
        private fun consume(): Tok = peek().also { idx++ }

        fun parseExpr(): Any = parseOr()

        private fun parseOr(): Any {
            var left = parseAnd()
            while (isOp("||") || isWord("or")) {
                consume()
                val right = parseAnd()
                left = toBool(left) || toBool(right)
            }
            return left
        }

        private fun parseAnd(): Any {
            var left = parseCompare()
            while (isOp("&&") || isWord("and")) {
                consume()
                val right = parseCompare()
                left = toBool(left) && toBool(right)
            }
            return left
        }

        private fun parseCompare(): Any {
            var left = parseAdd()
            while (true) {
                val t = peek()
                if (t.type == TokType.OP && t.text in listOf("==", "!=", "<", "<=", ">", ">=")) {
                    consume()
                    val right = parseAdd()
                    left = compareValues(left, right, t.text)
                } else break
            }
            return left
        }

        private fun parseAdd(): Any {
            var left = parseMul()
            while (isOp("+") || isOp("-")) {
                val op = consume().text
                val right = parseMul()
                left = if (op == "+") {
                    if ((left is String && left.toDoubleOrNull() == null && left.isNotEmpty()) ||
                        (right is String && right.toDoubleOrNull() == null && right.isNotEmpty())
                    ) {
                        asText(left) + asText(right)
                    } else {
                        toNum(left) + toNum(right)
                    }
                } else {
                    toNum(left) - toNum(right)
                }
            }
            return left
        }

        private fun parseMul(): Any {
            var left = parseUnary()
            while (isOp("*") || isOp("/") || isOp("%")) {
                val op = consume().text
                val right = parseUnary()
                val a = toNum(left)
                val b = toNum(right)
                left = when (op) {
                    "*" -> a * b
                    "/" -> if (abs(b) < 1e-12) 0.0 else a / b
                    else -> if (abs(b) < 1e-12) 0.0 else a % b
                }
            }
            return left
        }

        private fun parseUnary(): Any {
            if (isOp("-")) { consume(); return -toNum(parseUnary()) }
            if (isOp("+")) { consume(); return toNum(parseUnary()) }
            if (isOp("!") || isWord("not")) { consume(); return !toBool(parseUnary()) }
            return parsePrimary()
        }

        private fun parsePrimary(): Any {
            val t = peek()
            return when (t.type) {
                TokType.NUM -> {
                    consume()
                    t.text.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number '${t.text}'")
                }
                TokType.STR -> {
                    consume()
                    t.text
                }
                TokType.LPAREN -> {
                    consume()
                    val inner = parseExpr()
                    if (peek().type != TokType.RPAREN) {
                        throw IllegalArgumentException("Missing closing ')' at pos ${peek().pos + 1}")
                    }
                    consume()
                    inner
                }
                TokType.IDENT -> {
                    consume()
                    val lower = t.text.lowercase()
                    if (peek().type == TokType.LPAREN) {
                        consume()
                        val args = ArrayList<Any>()
                        if (peek().type != TokType.RPAREN) {
                            args.add(parseExpr())
                            while (peek().type == TokType.COMMA) {
                                consume()
                                args.add(parseExpr())
                            }
                        }
                        if (peek().type != TokType.RPAREN) {
                            throw IllegalArgumentException("Missing ')' after $lower(...) call")
                        }
                        consume()
                        callFunction(lower, args)
                    } else {
                        when (lower) {
                            "true" -> true
                            "false" -> false
                            else -> {
                                val v = vars[lower].orEmpty()
                                val tv = v.trim()
                                val n = tv.toDoubleOrNull()
                                if (n != null && tv.isNotEmpty() && (!tv.startsWith("0") || tv == "0" || tv.startsWith("0."))) n else v
                            }
                        }
                    }
                }
                else -> throw IllegalArgumentException("Unexpected token '${t.text.ifEmpty { "end" }}' at pos ${t.pos + 1}")
            }
        }

        private fun callFunction(name: String, args: List<Any>): Any = when (name) {
            "min" -> if (args.isEmpty()) 0.0 else args.minOf { toNum(it) }
            "max" -> if (args.isEmpty()) 0.0 else args.maxOf { toNum(it) }
            "sum" -> args.sumOf { toNum(it) }
            "avg" -> if (args.isEmpty()) 0.0 else args.sumOf { toNum(it) } / args.size.toDouble()
            "abs" -> abs(toNum(args.firstOrNull() ?: 0.0))
            "round" -> {
                val x = toNum(args.firstOrNull() ?: 0.0)
                val dec = toNum(args.getOrNull(1) ?: 0.0).toInt().coerceIn(0, 6)
                if (dec == 0) round(x) else {
                    val f = Math.pow(10.0, dec.toDouble())
                    round(x * f) / f
                }
            }
            "floor" -> floor(toNum(args.firstOrNull() ?: 0.0))
            "ceil" -> ceil(toNum(args.firstOrNull() ?: 0.0))
            "clamp" -> {
                val x = toNum(args.getOrNull(0) ?: 0.0)
                val lo = toNum(args.getOrNull(1) ?: 0.0)
                val hi = toNum(args.getOrNull(2) ?: 1440.0)
                x.coerceIn(minOf(lo, hi), maxOf(lo, hi))
            }
            "if" -> {
                val cond = toBool(args.getOrNull(0) ?: false)
                if (cond) args.getOrNull(1) ?: "" else args.getOrNull(2) ?: ""
            }
            "dur" -> {
                val se = parseTimeMinutes(asText(args.getOrNull(0) ?: ""))
                val tak = parseTimeMinutes(asText(args.getOrNull(1) ?: ""))
                if (se == null || tak == null) 0.0
                else if (tak >= se) (tak - se).toDouble() else ((1440 - se) + tak).toDouble()
            }
            "hhmm" -> {
                val mins = toNum(args.firstOrNull() ?: 0.0).toInt().coerceAtLeast(0)
                val h = mins / 60
                val m = mins % 60
                "%02d:%02d".format(h, m)
            }
            "dot" -> {
                val mins = toNum(args.firstOrNull() ?: 0.0).toInt().coerceAtLeast(0)
                val h = mins / 60
                val m = mins % 60
                if (h == 0 && m == 0) "0" else "%d.%02d".format(h, m)
            }
            "concat" -> args.joinToString("") { asText(it) }
            "len" -> asText(args.firstOrNull() ?: "").length.toDouble()
            "upper" -> asText(args.firstOrNull() ?: "").uppercase()
            "lower" -> asText(args.firstOrNull() ?: "").lowercase()
            "coalesce" -> args.firstOrNull { asText(it).isNotBlank() } ?: ""
            else -> throw IllegalArgumentException("Unknown function '$name(...)'")
        }

        private fun parseTimeMinutes(raw: String): Int? {
            val clean = raw.trim().replace(":", "")
            if (clean.length == 4 && clean.all { it.isDigit() }) {
                val hh = clean.substring(0, 2).toInt()
                val mm = clean.substring(2, 4).toInt()
                if (hh == 24 && mm == 0) return 1440
                if (hh in 0..23 && mm in 0..59) return hh * 60 + mm
            }
            return raw.trim().toIntOrNull()
        }

        private fun compareValues(a: Any, b: Any, op: String): Boolean {
            val an = (a as? Double) ?: asText(a).trim().toDoubleOrNull()
            val bn = (b as? Double) ?: asText(b).trim().toDoubleOrNull()
            return if (an != null && bn != null && asText(a).isNotBlank() && asText(b).isNotBlank()) {
                when (op) {
                    "==" -> abs(an - bn) < 1e-9
                    "!=" -> abs(an - bn) >= 1e-9
                    "<" -> an < bn
                    "<=" -> an <= bn
                    ">" -> an > bn
                    ">=" -> an >= bn
                    else -> false
                }
            } else {
                val sa = asText(a).trim()
                val sb = asText(b).trim()
                when (op) {
                    "==" -> sa.equals(sb, ignoreCase = true)
                    "!=" -> !sa.equals(sb, ignoreCase = true)
                    "<" -> sa.compareTo(sb, ignoreCase = true) < 0
                    "<=" -> sa.compareTo(sb, ignoreCase = true) <= 0
                    ">" -> sa.compareTo(sb, ignoreCase = true) > 0
                    ">=" -> sa.compareTo(sb, ignoreCase = true) >= 0
                    else -> false
                }
            }
        }

        private fun isOp(op: String) = peek().type == TokType.OP && peek().text == op
        private fun isWord(word: String) = peek().type == TokType.IDENT && peek().text.equals(word, ignoreCase = true)

        private fun toNum(v: Any): Double = when (v) {
            is Double -> v
            is Boolean -> if (v) 1.0 else 0.0
            is String -> {
                val s = v.trim()
                if (s.isEmpty()) 0.0
                else if (s.contains(":") && s.length in 4..5) {
                    val p = s.split(":")
                    val h = p.getOrNull(0)?.toDoubleOrNull() ?: 0.0
                    val m = p.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                    h * 60.0 + m
                } else s.toDoubleOrNull() ?: 0.0
            }
            else -> 0.0
        }

        private fun toBool(v: Any): Boolean = when (v) {
            is Boolean -> v
            is Double -> abs(v) > 1e-9
            is String -> v.isNotBlank() && !v.equals("false", true) && v != "0"
            else -> false
        }

        private fun asText(v: Any): String = when (v) {
            is Double -> formatNumber(v)
            is Boolean -> if (v) "true" else "false"
            is String -> v
            else -> ""
        }
    }
}
