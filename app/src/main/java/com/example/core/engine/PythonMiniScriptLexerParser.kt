package com.example.core.engine

import kotlin.math.pow

/**
 * Pure-Kotlin Python-style lexer, AST model, and recursive-descent parser for Toolkit.
 * Supports full Python-style expression/statement syntax including triple-quoted strings,
 * nested f-strings, comprehensions, generators, try/except/else/finally, def (*args, **kwargs),
 * lambda, slicing, unpacking, and strict statement-terminator validation.
 */
internal class ScriptError(
    message: String,
    val line: Int = 0,
    val col: Int = 1,
    val errorType: String = "RuntimeError"
) : Exception(message)

internal enum class PyTokType {
    NUMBER, STRING, FSTRING, IDENT,
    // Keywords
    TRUE, FALSE, NONE, AND, OR, NOT, IN, IS,
    IF, ELIF, ELSE, FOR, WHILE, DEF, RETURN,
    BREAK, CONTINUE, PASS, LAMBDA,
    TRY, EXCEPT, FINALLY, RAISE, ASSERT, DEL, GLOBAL, NONLOCAL, AS,
    // Operators & punctuation
    PLUS, MINUS, STAR, SLASH, DSLASH, PERCENT, DSTAR,
    AMP, PIPE, CARET, TILDE, LSHIFT, RSHIFT,
    EQ, NEQ, LT, LTE, GT, GTE,
    ASSIGN, PLUSEQ, MINUSEQ, STAREQ, SLASHEQ, DSLASHEQ, PERCENTEQ, DSTAREQ,
    AMPEQ, PIPEEQ, CARETEQ, LSHIFTEQ, RSHIFTEQ,
    LPAREN, RPAREN, LBRACKET, RBRACKET, LBRACE, RBRACE,
    COMMA, COLON, SEMI, DOT,
    // Structure
    NEWLINE, INDENT, DEDENT, EOF
}

internal data class PyToken(
    val type: PyTokType,
    val lexeme: String,
    val line: Int,
    val col: Int,
    val numValue: Double = 0.0,
    val isInt: Boolean = false
)

internal sealed class FStrPart {
    data class Literal(val text: String) : FStrPart()
    data class Expr(
        val expr: PyExpr,
        val rawExpr: String = "",
        val conversion: Char? = null,
        val formatSpec: String = "",
        val formatSpecExpr: PyExpr? = null,
        val debugPrefix: String? = null,
        val line: Int = 0
    ) : FStrPart()
}

internal sealed class SeqElem {
    data class Item(val expr: PyExpr) : SeqElem()
    data class Star(val expr: PyExpr) : SeqElem()
}

internal sealed class DictElem {
    data class Entry(val key: PyExpr, val value: PyExpr) : DictElem()
    data class Unpack(val expr: PyExpr) : DictElem()
}

internal data class PyCompClause(
    val target: PyTarget,
    val iterable: PyExpr,
    val filters: List<PyExpr>
)

internal enum class ParamKind { POSITIONAL, VARARG, KWONLY, KWARG }

internal data class PyParam(
    val name: String,
    val kind: ParamKind = ParamKind.POSITIONAL,
    val defaultExpr: PyExpr? = null
)

internal sealed class PyCallArg {
    data class Positional(val expr: PyExpr) : PyCallArg()
    data class Keyword(val name: String, val expr: PyExpr) : PyCallArg()
    data class Star(val expr: PyExpr) : PyCallArg()
    data class DoubleStar(val expr: PyExpr) : PyCallArg()
}

internal sealed class PyTarget {
    data class Var(val name: String) : PyTarget()
    data class Index(val obj: PyExpr, val index: PyExpr) : PyTarget()
    data class Slice(val obj: PyExpr, val start: PyExpr?, val stop: PyExpr?, val step: PyExpr?) : PyTarget()
    data class TupleTarget(val targets: List<PyTarget>, val starredIndex: Int = -1) : PyTarget()
}

internal data class PyExceptHandler(
    val types: List<String>,
    val alias: String?,
    val body: List<PyStmt>,
    val line: Int
)

internal sealed class PyStmt(val line: Int) {
    class ExprStmt(val expr: PyExpr, line: Int) : PyStmt(line)
    class Assign(val targets: List<PyTarget>, val op: String, val value: PyExpr, line: Int) : PyStmt(line)
    class IfStmt(
        val branches: List<Pair<PyExpr, List<PyStmt>>>,
        val elseBody: List<PyStmt>,
        line: Int
    ) : PyStmt(line)
    class ForStmt(
        val target: PyTarget,
        val iterable: PyExpr,
        val body: List<PyStmt>,
        val elseBody: List<PyStmt>,
        line: Int
    ) : PyStmt(line)
    class WhileStmt(
        val cond: PyExpr,
        val body: List<PyStmt>,
        val elseBody: List<PyStmt>,
        line: Int
    ) : PyStmt(line)
    class TryStmt(
        val tryBody: List<PyStmt>,
        val handlers: List<PyExceptHandler>,
        val elseBody: List<PyStmt>,
        val finallyBody: List<PyStmt>,
        line: Int
    ) : PyStmt(line)
    class DefStmt(
        val name: String,
        val params: List<PyParam>,
        val body: List<PyStmt>,
        line: Int
    ) : PyStmt(line)
    class ReturnStmt(val value: PyExpr?, line: Int) : PyStmt(line)
    class RaiseStmt(val expr: PyExpr?, line: Int) : PyStmt(line)
    class AssertStmt(val cond: PyExpr, val msg: PyExpr?, line: Int) : PyStmt(line)
    class DelStmt(val targets: List<PyTarget>, line: Int) : PyStmt(line)
    class GlobalStmt(val names: List<String>, line: Int) : PyStmt(line)
    class NonlocalStmt(val names: List<String>, line: Int) : PyStmt(line)
    class BreakStmt(line: Int) : PyStmt(line)
    class ContinueStmt(line: Int) : PyStmt(line)
    class PassStmt(line: Int) : PyStmt(line)
}

internal sealed class PyExpr {
    data class NumLit(val value: Double, val isInt: Boolean) : PyExpr()
    data class StrLit(val value: String) : PyExpr()
    data class FStrLit(val parts: List<FStrPart>) : PyExpr()
    data class BoolLit(val value: Boolean) : PyExpr()
    data object NoneLit : PyExpr()
    data class Var(val name: String) : PyExpr()
    data class ListLit(val elements: List<SeqElem>) : PyExpr()
    data class TupleLit(val elements: List<SeqElem>) : PyExpr()
    data class SetLit(val elements: List<SeqElem>) : PyExpr()
    data class DictLit(val entries: List<DictElem>) : PyExpr()
    data class ListComp(val expr: PyExpr, val clauses: List<PyCompClause>) : PyExpr()
    data class SetComp(val expr: PyExpr, val clauses: List<PyCompClause>) : PyExpr()
    data class DictComp(val keyExpr: PyExpr, val valExpr: PyExpr, val clauses: List<PyCompClause>) : PyExpr()
    data class Lambda(val params: List<PyParam>, val body: PyExpr) : PyExpr()
    data class Unary(val op: String, val operand: PyExpr) : PyExpr()
    data class Binary(val left: PyExpr, val op: String, val right: PyExpr) : PyExpr()
    data class CompareChain(val first: PyExpr, val comparisons: List<Pair<String, PyExpr>>) : PyExpr()
    data class Ternary(val cond: PyExpr, val thenExpr: PyExpr, val elseExpr: PyExpr) : PyExpr()
    data class Call(val callee: PyExpr, val args: List<PyCallArg>) : PyExpr()
    data class Attr(val obj: PyExpr, val name: String) : PyExpr()
    data class Index(val obj: PyExpr, val index: PyExpr) : PyExpr()
    data class Slice(val obj: PyExpr, val start: PyExpr?, val stop: PyExpr?, val step: PyExpr?) : PyExpr()
}

private val KEYWORD_MAP = mapOf(
    "True" to PyTokType.TRUE,
    "False" to PyTokType.FALSE,
    "None" to PyTokType.NONE,
    "and" to PyTokType.AND,
    "or" to PyTokType.OR,
    "not" to PyTokType.NOT,
    "in" to PyTokType.IN,
    "is" to PyTokType.IS,
    "if" to PyTokType.IF,
    "elif" to PyTokType.ELIF,
    "else" to PyTokType.ELSE,
    "for" to PyTokType.FOR,
    "while" to PyTokType.WHILE,
    "def" to PyTokType.DEF,
    "return" to PyTokType.RETURN,
    "break" to PyTokType.BREAK,
    "continue" to PyTokType.CONTINUE,
    "pass" to PyTokType.PASS,
    "lambda" to PyTokType.LAMBDA,
    "try" to PyTokType.TRY,
    "except" to PyTokType.EXCEPT,
    "finally" to PyTokType.FINALLY,
    "raise" to PyTokType.RAISE,
    "assert" to PyTokType.ASSERT,
    "del" to PyTokType.DEL,
    "global" to PyTokType.GLOBAL,
    "nonlocal" to PyTokType.NONLOCAL,
    "as" to PyTokType.AS
)

internal class PyLexer(rawSource: String, private val lineOffset: Int = 0) {
    private val src: String = rawSource.replace("\r\n", "\n").replace("\r", "\n").replace('\u00A0', ' ')
    private val n: Int = src.length
    private var pos: Int = 0
    private var line: Int = 1 + lineOffset
    private var col: Int = 1
    private var atLineStart: Boolean = true
    private var parenDepth: Int = 0
    private val indentStack = ArrayDeque<Int>().apply { addLast(0) }
    private val out = ArrayList<PyToken>()
    private var seenAnyContentLine: Boolean = false

    fun tokenize(): List<PyToken> {
        while (pos < n) {
            if (atLineStart && parenDepth == 0) {
                if (!handleLeadingIndent()) continue
            }
            if (pos >= n) break
            val c = src[pos]
            when {
                c == ' ' || c == '\t' -> advance()
                c == '\\' && pos + 1 < n && src[pos + 1] == '\n' -> {
                    advance(); advance() // explicit line continuation
                }
                c == '#' -> {
                    while (pos < n && src[pos] != '\n') advance()
                }
                c == '\n' -> {
                    val ln = line; val cl = col
                    advance()
                    if (parenDepth == 0) {
                        if (out.isNotEmpty() && out.last().type != PyTokType.NEWLINE &&
                            out.last().type != PyTokType.INDENT && out.last().type != PyTokType.DEDENT
                        ) {
                            out.add(PyToken(PyTokType.NEWLINE, "\\n", ln, cl))
                        }
                        atLineStart = true
                    }
                }
                isStringPrefixStart() -> scanStringWithPrefix()
                c == '\'' || c == '"' -> scanString(isF = false, isRaw = false)
                c.isDigit() || (c == '.' && pos + 1 < n && src[pos + 1].isDigit()) -> scanNumber()
                c.isLetter() || c == '_' -> scanIdent()
                else -> scanSymbol()
            }
        }
        if (out.isNotEmpty() && out.last().type != PyTokType.NEWLINE) {
            out.add(PyToken(PyTokType.NEWLINE, "\\n", line, col))
        }
        while (indentStack.size > 1) {
            indentStack.removeLast()
            out.add(PyToken(PyTokType.DEDENT, "", line, col))
        }
        out.add(PyToken(PyTokType.EOF, "", line, col))
        return out
    }

    private fun handleLeadingIndent(): Boolean {
        var indent = 0
        val startLine = line
        while (pos < n) {
            val ch = src[pos]
            when (ch) {
                ' ' -> { indent++; advance() }
                '\t' -> { indent += 4; advance() }
                '\n' -> { advance(); return false }
                '#' -> {
                    while (pos < n && src[pos] != '\n') advance()
                    if (pos < n && src[pos] == '\n') advance()
                    return false
                }
                else -> break
            }
        }
        if (pos >= n) return false
        atLineStart = false
        val top = indentStack.last()
        if (!seenAnyContentLine && indent > 0) {
            throw ScriptError(
                "Shuru ki line me extra space/indent nahi hona chahiye (IndentationError: unexpected indent)",
                startLine, 1, "IndentationError"
            )
        }
        seenAnyContentLine = true
        if (indent > top) {
            indentStack.addLast(indent)
            out.add(PyToken(PyTokType.INDENT, "", startLine, 1))
        } else if (indent < top) {
            while (indentStack.size > 1 && indentStack.last() > indent) {
                indentStack.removeLast()
                out.add(PyToken(PyTokType.DEDENT, "", startLine, 1))
            }
            if (indentStack.last() != indent) {
                throw ScriptError("Galat indentation level (IndentationError)", startLine, 1, "IndentationError")
            }
        }
        return true
    }

    private fun advance(): Char {
        val ch = src[pos++]
        if (ch == '\n') { line++; col = 1 } else { col++ }
        return ch
    }

    private fun isStringPrefixStart(): Boolean {
        val c = src[pos].lowercaseChar()
        if (c !in setOf('r', 'f', 'u', 'b')) return false
        if (pos + 1 < n && (src[pos + 1] == '\'' || src[pos + 1] == '"')) return true
        if (pos + 2 < n && (src[pos + 2] == '\'' || src[pos + 2] == '"')) {
            val p2 = "$c${src[pos + 1].lowercaseChar()}"
            return p2 in setOf("rf", "fr", "rb", "br")
        }
        return false
    }

    private fun scanStringWithPrefix() {
        val c1 = src[pos].lowercaseChar()
        val isOne = pos + 1 < n && (src[pos + 1] == '\'' || src[pos + 1] == '"')
        val isTwo = !isOne && pos + 2 < n && (src[pos + 2] == '\'' || src[pos + 2] == '"')
        val prefix = if (isTwo) {
            val s = "$c1${src[pos + 1].lowercaseChar()}"
            advance(); advance(); s
        } else {
            advance(); c1.toString()
        }
        scanString(isF = prefix.contains('f'), isRaw = prefix.contains('r'))
    }

    private fun scanString(isF: Boolean, isRaw: Boolean) {
        val startLine = line
        val startCol = col
        val q = advance()
        val isTriple = pos + 1 < n && src[pos] == q && src[pos + 1] == q
        if (isTriple) { advance(); advance() }
        val sb = StringBuilder()

        var closed = false
        val fStack = ArrayDeque<Int>() // tracks nesting inside { ... } when isF
        var innerQuote: Char? = null
        var innerTriple = false
        var inFormatSpec = false
        var fBracketDepth = 0

        while (pos < n) {
            val ch = src[pos]
            if (isF && fStack.isNotEmpty()) {
                if (innerQuote != null) {
                    if (ch == '\\' && pos + 1 < n) {
                        sb.append(advance()); sb.append(advance()); continue
                    }
                    if (innerTriple && pos + 2 < n && ch == innerQuote && src[pos + 1] == innerQuote && src[pos + 2] == innerQuote) {
                        sb.append(advance()); sb.append(advance()); sb.append(advance())
                        innerQuote = null; innerTriple = false; continue
                    }
                    if (!innerTriple && ch == innerQuote) {
                        sb.append(advance()); innerQuote = null; continue
                    }
                    sb.append(advance()); continue
                }
                if (!inFormatSpec && (ch == '\'' || ch == '"')) {
                    if (pos + 2 < n && src[pos + 1] == ch && src[pos + 2] == ch) {
                        innerQuote = ch; innerTriple = true
                        sb.append(advance()); sb.append(advance()); sb.append(advance())
                    } else {
                        innerQuote = ch; innerTriple = false
                        sb.append(advance())
                    }
                    continue
                }
                if (ch == '(' || ch == '[') { fBracketDepth++; sb.append(advance()); continue }
                if (ch == ')' || ch == ']') { if (fBracketDepth > 0) fBracketDepth--; sb.append(advance()); continue }
                if (ch == '{') { fStack.addLast(0); sb.append(advance()); continue }
                if (ch == '}') {
                    fStack.removeLast()
                    if (fStack.isEmpty()) { inFormatSpec = false; fBracketDepth = 0 }
                    sb.append(advance()); continue
                }
                if (ch == ':' && fStack.size == 1 && fBracketDepth == 0 && !(pos + 1 < n && src[pos + 1] == '=')) {
                    inFormatSpec = true
                }
                if (ch == '\n' && !isTriple) {
                    throw ScriptError("f-string band nahi hui (unterminated string literal)", startLine, startCol, "SyntaxError")
                }
                sb.append(advance()); continue
            }

            if (isTriple && ch == q && pos + 2 < n && src[pos + 1] == q && src[pos + 2] == q) {
                advance(); advance(); advance(); closed = true; break
            }
            if (!isTriple && ch == q) {
                advance(); closed = true; break
            }
            if (!isTriple && ch == '\n') {
                throw ScriptError("String band nahi hui (unterminated string literal)", startLine, startCol, "SyntaxError")
            }
            if (isF && ch == '{') {
                if (pos + 1 < n && src[pos + 1] == '{') {
                    sb.append(advance()); sb.append(advance()); continue
                }
                fStack.addLast(0)
                sb.append(advance()); continue
            }
            if (ch == '\\' && pos + 1 < n) {
                val next = src[pos + 1]
                if (isF) {
                    // Keep escapes inside raw f-string buffer for parseFString to handle
                    sb.append(advance()); sb.append(advance()); continue
                }
                if (isRaw) {
                    if (next == q || next == '\\') {
                        sb.append(advance()); sb.append(advance())
                    } else {
                        sb.append(advance())
                    }
                } else {
                    advance() // consume backslash
                    when (val esc = advance()) {
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        '\\' -> sb.append('\\')
                        '\'' -> sb.append('\'')
                        '"' -> sb.append('"')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        '0' -> sb.append('\u0000')
                        '\n' -> Unit // line continuation
                        'x' -> {
                            if (pos + 2 <= n) {
                                val hex = src.substring(pos, pos + 2)
                                val cp = hex.toIntOrNull(16)
                                    ?: throw ScriptError("Invalid \\x escape '\\x$hex'", line, col, "SyntaxError")
                                advance(); advance()
                                sb.append(cp.toChar())
                            } else throw ScriptError("Incomplete \\x escape", line, col, "SyntaxError")
                        }
                        'u' -> {
                            if (pos + 4 <= n) {
                                val hex = src.substring(pos, pos + 4)
                                val cp = hex.toIntOrNull(16)
                                    ?: throw ScriptError("Invalid \\u escape '\\u$hex'", line, col, "SyntaxError")
                                repeat(4) { advance() }
                                sb.append(cp.toChar())
                            } else throw ScriptError("Incomplete \\u escape", line, col, "SyntaxError")
                        }
                        'U' -> {
                            if (pos + 8 <= n) {
                                val hex = src.substring(pos, pos + 8)
                                val cp = hex.toIntOrNull(16)
                                    ?: throw ScriptError("Invalid \\U escape '\\U$hex'", line, col, "SyntaxError")
                                repeat(8) { advance() }
                                sb.appendCodePoint(cp)
                            } else throw ScriptError("Incomplete \\U escape", line, col, "SyntaxError")
                        }
                        else -> sb.append('\\').append(esc)
                    }
                }
                continue
            }
            sb.append(advance())
        }

        if (!closed) {
            throw ScriptError(
                if (isTriple) "Triple-quoted string band nahi hui (\"\"\" ya ''')" else "String band nahi hui (unterminated string literal)",
                startLine, startCol, "SyntaxError"
            )
        }
        val rawFlag = if (isF && isRaw) "R:" else if (isF) "E:" else ""
        out.add(
            PyToken(
                type = if (isF) PyTokType.FSTRING else PyTokType.STRING,
                lexeme = if (isF) rawFlag + sb.toString() else sb.toString(),
                line = startLine,
                col = startCol
            )
        )
    }

    private fun scanNumber() {
        val startLine = line; val startCol = col
        val sb = StringBuilder()
        if (src[pos] == '0' && pos + 1 < n) {
            val nx = src[pos + 1].lowercaseChar()
            if (nx == 'x' || nx == 'o' || nx == 'b') {
                sb.append(advance()); sb.append(advance())
                while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) sb.append(advance())
                val clean = sb.substring(2).replace("_", "")
                val radix = when (nx) { 'x' -> 16; 'o' -> 8; else -> 2 }
                val parsed = clean.toLongOrNull(radix)
                    ?: throw ScriptError("Invalid number literal '${sb}'", startLine, startCol, "SyntaxError")
                out.add(PyToken(PyTokType.NUMBER, sb.toString(), startLine, startCol, parsed.toDouble(), isInt = true))
                return
            }
        }
        var isFloat = false
        while (pos < n && (src[pos].isDigit() || src[pos] == '_')) sb.append(advance())
        if (pos < n && src[pos] == '.' && !(pos + 1 < n && src[pos + 1] == '.')) {
            isFloat = true
            sb.append(advance())
            while (pos < n && (src[pos].isDigit() || src[pos] == '_')) sb.append(advance())
        }
        if (pos < n && (src[pos] == 'e' || src[pos] == 'E')) {
            isFloat = true
            sb.append(advance())
            if (pos < n && (src[pos] == '+' || src[pos] == '-')) sb.append(advance())
            while (pos < n && (src[pos].isDigit() || src[pos] == '_')) sb.append(advance())
        }
        val clean = sb.toString().replace("_", "")
        if (!isFloat && clean.length > 1 && clean[0] == '0' && clean.any { it != '0' }) {
            throw ScriptError(
                "Leading zero integer '$sb' Python me allowed nahi hai — time/code ke liye string '\"$sb\"' likhein",
                startLine, startCol, "SyntaxError"
            )
        }
        if (pos < n && (src[pos].isLetter() || src[pos] == '_')) {
            val badTail = buildString {
                while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) append(advance())
            }
            throw ScriptError("Invalid number literal '$sb$badTail'", startLine, startCol, "SyntaxError")
        }
        val num = clean.toDoubleOrNull()
            ?: throw ScriptError("Invalid number literal '$sb'", startLine, startCol, "SyntaxError")
        out.add(PyToken(PyTokType.NUMBER, sb.toString(), startLine, startCol, num, isInt = !isFloat))
    }

    private fun scanIdent() {
        val startLine = line; val startCol = col
        val sb = StringBuilder()
        while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) sb.append(advance())
        val word = sb.toString()
        val kw = KEYWORD_MAP[word]
        out.add(PyToken(kw ?: PyTokType.IDENT, word, startLine, startCol))
    }

    private fun scanSymbol() {
        val startLine = line; val startCol = col
        val c = advance()
        fun peekCh(): Char? = if (pos < n) src[pos] else null
        fun matchCh(expected: Char): Boolean {
            if (pos < n && src[pos] == expected) { advance(); return true }
            return false
        }
        val tok = when (c) {
            '+' -> when {
                matchCh('+') -> throw ScriptError("'++' Python me nahi hota — '+= 1' use karein", startLine, startCol, "SyntaxError")
                matchCh('=') -> PyTokType.PLUSEQ to "+="
                else -> PyTokType.PLUS to "+"
            }
            '-' -> when {
                matchCh('-') -> throw ScriptError("'--' Python me nahi hota — '-= 1' use karein", startLine, startCol, "SyntaxError")
                matchCh('=') -> PyTokType.MINUSEQ to "-="
                else -> PyTokType.MINUS to "-"
            }
            '*' -> when {
                matchCh('*') -> if (matchCh('=')) PyTokType.DSTAREQ to "**=" else PyTokType.DSTAR to "**"
                matchCh('=') -> PyTokType.STAREQ to "*="
                else -> PyTokType.STAR to "*"
            }
            '/' -> when {
                matchCh('/') -> if (matchCh('=')) PyTokType.DSLASHEQ to "//=" else PyTokType.DSLASH to "//"
                matchCh('=') -> PyTokType.SLASHEQ to "/="
                else -> PyTokType.SLASH to "/"
            }
            '%' -> if (matchCh('=')) PyTokType.PERCENTEQ to "%=" else PyTokType.PERCENT to "%"
            '&' -> when {
                matchCh('&') -> throw ScriptError("'&&' Python me invalid hai — 'and' use karein", startLine, startCol, "SyntaxError")
                matchCh('=') -> PyTokType.AMPEQ to "&="
                else -> PyTokType.AMP to "&"
            }
            '|' -> when {
                matchCh('|') -> throw ScriptError("'||' Python me invalid hai — 'or' use karein", startLine, startCol, "SyntaxError")
                matchCh('=') -> PyTokType.PIPEEQ to "|="
                else -> PyTokType.PIPE to "|"
            }
            '^' -> if (matchCh('=')) PyTokType.CARETEQ to "^=" else PyTokType.CARET to "^"
            '~' -> PyTokType.TILDE to "~"
            '<' -> when {
                matchCh('<') -> if (matchCh('=')) PyTokType.LSHIFTEQ to "<<=" else PyTokType.LSHIFT to "<<"
                matchCh('=') -> PyTokType.LTE to "<="
                else -> PyTokType.LT to "<"
            }
            '>' -> when {
                matchCh('>') -> if (matchCh('=')) PyTokType.RSHIFTEQ to ">>=" else PyTokType.RSHIFT to ">>"
                matchCh('=') -> PyTokType.GTE to ">="
                else -> PyTokType.GT to ">"
            }
            '=' -> when {
                matchCh('=') -> {
                    if (matchCh('=')) throw ScriptError("'===' Python me invalid hai — '==' use karein", startLine, startCol, "SyntaxError")
                    PyTokType.EQ to "=="
                }
                else -> PyTokType.ASSIGN to "="
            }
            '!' -> when {
                matchCh('=') -> {
                    if (matchCh('=')) throw ScriptError("'!==' Python me invalid hai — '!=' use karein", startLine, startCol, "SyntaxError")
                    PyTokType.NEQ to "!="
                }
                else -> throw ScriptError("'!' Python me invalid hai — 'not' use karein", startLine, startCol, "SyntaxError")
            }
            '(' -> { parenDepth++; PyTokType.LPAREN to "(" }
            ')' -> { if (parenDepth > 0) parenDepth--; PyTokType.RPAREN to ")" }
            '[' -> { parenDepth++; PyTokType.LBRACKET to "[" }
            ']' -> { if (parenDepth > 0) parenDepth--; PyTokType.RBRACKET to "]" }
            '{' -> { parenDepth++; PyTokType.LBRACE to "{" }
            '}' -> { if (parenDepth > 0) parenDepth--; PyTokType.RBRACE to "}" }
            ',' -> PyTokType.COMMA to ","
            ':' -> PyTokType.COLON to ":"
            ';' -> PyTokType.SEMI to ";"
            '.' -> PyTokType.DOT to "."
            else -> throw ScriptError("Unexpected character '$c' (peek=${peekCh() ?: ' '})", startLine, startCol, "SyntaxError")
        }
        out.add(PyToken(tok.first, tok.second, startLine, startCol))
    }
}

internal class PyParser(private val tokens: List<PyToken>) {
    private var pos = 0

    private fun peek(offset: Int = 0): PyToken {
        val idx = (pos + offset).coerceIn(0, tokens.lastIndex)
        return tokens[idx]
    }

    private fun check(type: PyTokType): Boolean = peek().type == type

    private fun match(type: PyTokType): Boolean {
        if (check(type)) { pos++; return true }
        return false
    }

    private fun expect(type: PyTokType, msg: String): PyToken {
        if (check(type)) return tokens[pos++]
        val t = peek()
        throw ScriptError(msg, t.line, t.col, "SyntaxError")
    }

    private fun skipNewlines() {
        while (check(PyTokType.NEWLINE)) pos++
    }

    fun parseProgram(): List<PyStmt> {
        val stmts = ArrayList<PyStmt>()
        skipNewlines()
        while (!check(PyTokType.EOF)) {
            stmts.addAll(parseStmt())
            skipNewlines()
        }
        return stmts
    }

    fun parseSingleExpr(): PyExpr {
        skipNewlines()
        val e = parseExpr()
        skipNewlines()
        if (!check(PyTokType.EOF)) {
            val t = peek()
            throw ScriptError("Unexpected '${t.lexeme}'", t.line, t.col, "SyntaxError")
        }
        return e
    }

    private fun expectClose(type: PyTokType, openTok: PyToken, expectedSymbol: String): PyToken {
        if (check(type)) return tokens[pos++]
        val t = peek()
        if (t.type == PyTokType.EOF || t.type == PyTokType.NEWLINE) {
            throw ScriptError(
                "Bracket '${openTok.lexeme}' (line ${openTok.line}) band nahi hua — '$expectedSymbol' expected",
                openTok.line, openTok.col, "SyntaxError"
            )
        }
        throw ScriptError("'$expectedSymbol' expected (got '${t.lexeme}')", t.line, t.col, "SyntaxError")
    }

    private fun parseStmt(): List<PyStmt> {
        val t = peek()
        return when (t.type) {
            PyTokType.IF -> listOf(parseIf())
            PyTokType.FOR -> listOf(parseFor())
            PyTokType.WHILE -> listOf(parseWhile())
            PyTokType.TRY -> listOf(parseTry())
            PyTokType.DEF -> listOf(parseDef())
            PyTokType.ELIF -> throw ScriptError("'elif' se pehle 'if' hona chahiye", t.line, t.col, "SyntaxError")
            PyTokType.ELSE -> throw ScriptError("'else:' se pehle 'if'/'for'/'while'/'try' hona chahiye", t.line, t.col, "SyntaxError")
            PyTokType.EXCEPT -> throw ScriptError("'except:' se pehle 'try:' hona chahiye", t.line, t.col, "SyntaxError")
            PyTokType.FINALLY -> throw ScriptError("'finally:' se pehle 'try:' hona chahiye", t.line, t.col, "SyntaxError")
            else -> parseSimpleStmtList()
        }
    }

    private fun parseSimpleStmtList(): List<PyStmt> {
        val list = ArrayList<PyStmt>()
        list.add(parseSimpleStmt())
        while (match(PyTokType.SEMI)) {
            if (check(PyTokType.NEWLINE) || check(PyTokType.EOF) || check(PyTokType.DEDENT)) break
            list.add(parseSimpleStmt())
        }
        if (check(PyTokType.NEWLINE)) pos++
        else if (!check(PyTokType.EOF) && !check(PyTokType.DEDENT)) {
            val t = peek()
            throw ScriptError(
                "SyntaxError: unexpected '${t.lexeme}' (operator jaise '+' missing ho sakta hai)",
                t.line, t.col, "SyntaxError"
            )
        }
        return list
    }

    private fun parseSimpleStmt(): PyStmt {
        val t = peek()
        return when (t.type) {
            PyTokType.PASS -> { pos++; PyStmt.PassStmt(t.line) }
            PyTokType.BREAK -> { pos++; PyStmt.BreakStmt(t.line) }
            PyTokType.CONTINUE -> { pos++; PyStmt.ContinueStmt(t.line) }
            PyTokType.RETURN -> {
                pos++
                val v = if (check(PyTokType.NEWLINE) || check(PyTokType.SEMI) || check(PyTokType.EOF) || check(PyTokType.DEDENT)) null
                else parseTupleOrExpr()
                PyStmt.ReturnStmt(v, t.line)
            }
            PyTokType.RAISE -> {
                pos++
                val v = if (check(PyTokType.NEWLINE) || check(PyTokType.SEMI) || check(PyTokType.EOF) || check(PyTokType.DEDENT)) null
                else parseExpr()
                PyStmt.RaiseStmt(v, t.line)
            }
            PyTokType.ASSERT -> {
                pos++
                val cond = parseExpr()
                val msg = if (match(PyTokType.COMMA)) parseExpr() else null
                PyStmt.AssertStmt(cond, msg, t.line)
            }
            PyTokType.DEL -> {
                pos++
                val targets = ArrayList<PyTarget>()
                targets.add(exprToTarget(parsePostfix(), t.line))
                while (match(PyTokType.COMMA)) {
                    if (check(PyTokType.NEWLINE) || check(PyTokType.SEMI) || check(PyTokType.EOF)) break
                    targets.add(exprToTarget(parsePostfix(), t.line))
                }
                PyStmt.DelStmt(targets, t.line)
            }
            PyTokType.GLOBAL -> {
                pos++
                val names = ArrayList<String>()
                names.add(expect(PyTokType.IDENT, "global ke baad variable naam chahiye").lexeme)
                while (match(PyTokType.COMMA)) {
                    names.add(expect(PyTokType.IDENT, "Variable naam chahiye").lexeme)
                }
                PyStmt.GlobalStmt(names, t.line)
            }
            PyTokType.NONLOCAL -> {
                pos++
                val names = ArrayList<String>()
                names.add(expect(PyTokType.IDENT, "nonlocal ke baad variable naam chahiye").lexeme)
                while (match(PyTokType.COMMA)) {
                    names.add(expect(PyTokType.IDENT, "Variable naam chahiye").lexeme)
                }
                PyStmt.NonlocalStmt(names, t.line)
            }
            else -> {
                val firstExpr = parseTupleOrExpr()
                val op = peek().type
                if (op == PyTokType.ASSIGN) {
                    val targets = ArrayList<PyTarget>()
                    targets.add(exprToTarget(firstExpr, t.line))
                    var rhs: PyExpr
                    while (true) {
                        pos++ // consume '='
                        rhs = parseTupleOrExpr()
                        if (check(PyTokType.ASSIGN)) {
                            targets.add(exprToTarget(rhs, peek().line))
                        } else break
                    }
                    PyStmt.Assign(targets, "=", rhs, t.line)
                } else if (op in AUG_ASSIGN_OPS) {
                    val opStr = tokens[pos++].lexeme
                    val augTarget = exprToTarget(firstExpr, t.line)
                    if (augTarget is PyTarget.TupleTarget) {
                        throw ScriptError("'$opStr' multiple targets (tuple/list unpacking) par allowed nahi hai", t.line, t.col, "SyntaxError")
                    }
                    val rhs = parseTupleOrExpr()
                    PyStmt.Assign(listOf(augTarget), opStr, rhs, t.line)
                } else {
                    if (firstExpr is PyExpr.TupleLit && firstExpr.elements.any { it is SeqElem.Star }) {
                        throw ScriptError("'*x' sirf unpacking assignment ya list/tuple/call ke andar use kar sakte hain", t.line, t.col, "SyntaxError")
                    }
                    PyStmt.ExprStmt(firstExpr, t.line)
                }
            }
        }
    }

    private fun parseSuite(): List<PyStmt> {
        expect(PyTokType.COLON, "':' expected")
        if (!check(PyTokType.NEWLINE)) {
            return parseSimpleStmtList()
        }
        skipNewlines()
        expect(PyTokType.INDENT, "Indented block expected (4 spaces)")
        val body = ArrayList<PyStmt>()
        skipNewlines()
        while (!check(PyTokType.DEDENT) && !check(PyTokType.EOF)) {
            body.addAll(parseStmt())
            skipNewlines()
        }
        match(PyTokType.DEDENT)
        if (body.isEmpty()) {
            throw ScriptError("Block khali hai (pass likhein)", peek().line, peek().col, "IndentationError")
        }
        return body
    }

    private fun parseCondExpr(keyword: String): PyExpr {
        val cond = parseExpr()
        if (check(PyTokType.ASSIGN)) {
            val eq = peek()
            throw ScriptError(
                "'$keyword' condition me single '=' nahi, comparison ke liye '==' use karein",
                eq.line, eq.col, "SyntaxError"
            )
        }
        return cond
    }

    private fun parseIf(): PyStmt.IfStmt {
        val startLine = tokens[pos++].line
        val branches = ArrayList<Pair<PyExpr, List<PyStmt>>>()
        val cond = parseCondExpr("if")
        branches.add(cond to parseSuite())
        skipNewlines()
        while (match(PyTokType.ELIF)) {
            val eCond = parseCondExpr("elif")
            branches.add(eCond to parseSuite())
            skipNewlines()
        }
        val elseBody = if (match(PyTokType.ELSE)) parseSuite() else emptyList()
        return PyStmt.IfStmt(branches, elseBody, startLine)
    }

    private fun parseFor(): PyStmt.ForStmt {
        val startLine = tokens[pos++].line
        val targetExpr = parseForTargetExpr()
        expect(PyTokType.IN, "'in' expected in for loop")
        val iterable = parseTupleOrExpr()
        val body = parseSuite()
        skipNewlines()
        val elseBody = if (match(PyTokType.ELSE)) parseSuite() else emptyList()
        return PyStmt.ForStmt(exprToTarget(targetExpr, startLine), iterable, body, elseBody, startLine)
    }

    private fun parseForTargetExpr(): PyExpr {
        val elems = ArrayList<SeqElem>()
        fun readOne(): SeqElem {
            return if (match(PyTokType.STAR)) SeqElem.Star(parsePostfix())
            else SeqElem.Item(parsePostfix())
        }
        elems.add(readOne())
        var isTuple = false
        while (match(PyTokType.COMMA)) {
            isTuple = true
            if (check(PyTokType.IN)) break
            elems.add(readOne())
        }
        return if (!isTuple && elems.size == 1 && elems[0] is SeqElem.Item) {
            (elems[0] as SeqElem.Item).expr
        } else {
            PyExpr.TupleLit(elems)
        }
    }

    private fun parseWhile(): PyStmt.WhileStmt {
        val startLine = tokens[pos++].line
        val cond = parseCondExpr("while")
        val body = parseSuite()
        skipNewlines()
        val elseBody = if (match(PyTokType.ELSE)) parseSuite() else emptyList()
        return PyStmt.WhileStmt(cond, body, elseBody, startLine)
    }

    private fun parseTry(): PyStmt.TryStmt {
        val startLine = tokens[pos++].line
        val tryBody = parseSuite()
        skipNewlines()
        val handlers = ArrayList<PyExceptHandler>()
        var seenBareExcept = false
        while (match(PyTokType.EXCEPT)) {
            val hLine = peek(-1).line
            if (seenBareExcept) {
                throw ScriptError("Bare 'except:' hamesha aakhir me hona chahiye", hLine, 1, "SyntaxError")
            }
            val types = ArrayList<String>()
            var alias: String? = null
            if (!check(PyTokType.COLON)) {
                if (match(PyTokType.LPAREN)) {
                    val openTok = peek(-1)
                    types.add(expect(PyTokType.IDENT, "Exception type naam chahiye").lexeme)
                    while (match(PyTokType.COMMA)) {
                        if (check(PyTokType.RPAREN)) break
                        types.add(expect(PyTokType.IDENT, "Exception type naam chahiye").lexeme)
                    }
                    expectClose(PyTokType.RPAREN, openTok, ")")
                } else {
                    types.add(expect(PyTokType.IDENT, "Exception type naam chahiye").lexeme)
                }
                if (match(PyTokType.AS)) {
                    alias = expect(PyTokType.IDENT, "Exception alias naam chahiye").lexeme
                }
            } else {
                seenBareExcept = true
            }
            val hBody = parseSuite()
            handlers.add(PyExceptHandler(types, alias, hBody, hLine))
            skipNewlines()
        }
        val elseBody = if (match(PyTokType.ELSE)) {
            if (handlers.isEmpty()) throw ScriptError("'else:' ke liye 'except:' zaroori hai", peek(-1).line, 1, "SyntaxError")
            val b = parseSuite(); skipNewlines(); b
        } else emptyList()
        val finallyBody = if (match(PyTokType.FINALLY)) parseSuite() else emptyList()
        if (handlers.isEmpty() && finallyBody.isEmpty()) {
            throw ScriptError("'try:' ke saath 'except:' ya 'finally:' zaroori hai", startLine, 1, "SyntaxError")
        }
        return PyStmt.TryStmt(tryBody, handlers, elseBody, finallyBody, startLine)
    }

    private fun parseDef(): PyStmt.DefStmt {
        val startLine = tokens[pos++].line
        val name = expect(PyTokType.IDENT, "Function naam chahiye").lexeme
        val openTok = expect(PyTokType.LPAREN, "'(' expected")
        val params = parseParamList(PyTokType.RPAREN, startLine)
        expectClose(PyTokType.RPAREN, openTok, ")")
        val body = parseSuite()
        return PyStmt.DefStmt(name, params, body, startLine)
    }

    private fun parseParamList(terminator: PyTokType, lineNo: Int): List<PyParam> {
        val params = ArrayList<PyParam>()
        var seenDefault = false
        var seenVarArg = false
        var seenKwOnlyMarker = false
        var seenKwArg = false
        val seenNames = HashSet<String>()

        while (!check(terminator) && !check(PyTokType.EOF)) {
            if (seenKwArg) {
                throw ScriptError("Parameter '**kwargs' ke baad aur parameter nahi aa sakta", peek().line, peek().col, "SyntaxError")
            }
            when {
                match(PyTokType.DSTAR) -> {
                    val pName = expect(PyTokType.IDENT, "Parameter naam chahiye").lexeme
                    if (!seenNames.add(pName)) throw ScriptError("Duplicate parameter '$pName'", lineNo, 1, "SyntaxError")
                    seenKwArg = true
                    params.add(PyParam(pName, ParamKind.KWARG, null))
                }
                match(PyTokType.STAR) -> {
                    if (seenVarArg || seenKwOnlyMarker) {
                        throw ScriptError("Ek function me sirf ek '*' allowed hai", peek().line, peek().col, "SyntaxError")
                    }
                    if (check(PyTokType.IDENT)) {
                        val pName = tokens[pos++].lexeme
                        if (!seenNames.add(pName)) throw ScriptError("Duplicate parameter '$pName'", lineNo, 1, "SyntaxError")
                        seenVarArg = true
                        params.add(PyParam(pName, ParamKind.VARARG, null))
                    } else {
                        seenKwOnlyMarker = true
                    }
                }
                else -> {
                    val pName = expect(PyTokType.IDENT, "Parameter naam chahiye").lexeme
                    if (!seenNames.add(pName)) throw ScriptError("Duplicate parameter '$pName'", lineNo, 1, "SyntaxError")
                    val defExpr = if (match(PyTokType.ASSIGN)) parseExpr() else null
                    val kind = if (seenVarArg || seenKwOnlyMarker) ParamKind.KWONLY else ParamKind.POSITIONAL
                    if (kind == ParamKind.POSITIONAL) {
                        if (defExpr == null && seenDefault) {
                            throw ScriptError("Default parameter ke baad non-default parameter nahi aa sakta", lineNo, 1, "SyntaxError")
                        }
                        if (defExpr != null) seenDefault = true
                    }
                    params.add(PyParam(pName, kind, defExpr))
                }
            }
            if (!match(PyTokType.COMMA)) break
        }
        return params
    }

    private fun parseTupleOrExpr(): PyExpr {
        val elems = ArrayList<SeqElem>()
        fun readItem(): SeqElem = if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr())
        elems.add(readItem())
        var isTuple = false
        while (match(PyTokType.COMMA)) {
            isTuple = true
            if (check(PyTokType.NEWLINE) || check(PyTokType.SEMI) || check(PyTokType.EOF) ||
                check(PyTokType.ASSIGN) || check(PyTokType.COLON) || check(PyTokType.RPAREN) ||
                check(PyTokType.RBRACKET) || check(PyTokType.DEDENT)
            ) break
            elems.add(readItem())
        }
        return if (!isTuple && elems.size == 1 && elems[0] is SeqElem.Item) {
            (elems[0] as SeqElem.Item).expr
        } else {
            PyExpr.TupleLit(elems)
        }
    }

    private fun exprToTarget(expr: PyExpr, line: Int): PyTarget = when (expr) {
        is PyExpr.Var -> PyTarget.Var(expr.name)
        is PyExpr.Index -> PyTarget.Index(expr.obj, expr.index)
        is PyExpr.Slice -> PyTarget.Slice(expr.obj, expr.start, expr.stop, expr.step)
        is PyExpr.TupleLit -> {
            var starIdx = -1
            val ts = expr.elements.mapIndexed { idx, el ->
                when (el) {
                    is SeqElem.Item -> exprToTarget(el.expr, line)
                    is SeqElem.Star -> {
                        if (starIdx >= 0) throw ScriptError("Assignment me sirf ek '*target' allowed hai", line, 1, "SyntaxError")
                        starIdx = idx
                        exprToTarget(el.expr, line)
                    }
                }
            }
            PyTarget.TupleTarget(ts, starIdx)
        }
        is PyExpr.ListLit -> {
            var starIdx = -1
            val ts = expr.elements.mapIndexed { idx, el ->
                when (el) {
                    is SeqElem.Item -> exprToTarget(el.expr, line)
                    is SeqElem.Star -> {
                        if (starIdx >= 0) throw ScriptError("Assignment me sirf ek '*target' allowed hai", line, 1, "SyntaxError")
                        starIdx = idx
                        exprToTarget(el.expr, line)
                    }
                }
            }
            PyTarget.TupleTarget(ts, starIdx)
        }
        else -> throw ScriptError("Invalid assignment target", line, 1, "SyntaxError")
    }

    private fun parseExpr(): PyExpr {
        if (check(PyTokType.LAMBDA)) return parseLambda()
        val thenExpr = parseOr()
        if (match(PyTokType.IF)) {
            val cond = parseOr()
            expect(PyTokType.ELSE, "'else' expected in ternary expression")
            val elseExpr = parseExpr()
            return PyExpr.Ternary(cond, thenExpr, elseExpr)
        }
        return thenExpr
    }

    private fun parseLambda(): PyExpr.Lambda {
        val ln = tokens[pos++].line
        val params = if (check(PyTokType.COLON)) emptyList() else parseParamList(PyTokType.COLON, ln)
        expect(PyTokType.COLON, "':' expected in lambda")
        val body = parseExpr()
        return PyExpr.Lambda(params, body)
    }

    private fun parseOr(): PyExpr {
        var left = parseAnd()
        while (match(PyTokType.OR)) left = PyExpr.Binary(left, "or", parseAnd())
        return left
    }

    private fun parseAnd(): PyExpr {
        var left = parseNot()
        while (match(PyTokType.AND)) left = PyExpr.Binary(left, "and", parseNot())
        return left
    }

    private fun parseNot(): PyExpr {
        return if (match(PyTokType.NOT)) PyExpr.Unary("not", parseNot())
        else parseCompare()
    }

    private fun parseCompare(): PyExpr {
        val first = parseBitOr()
        val cmps = ArrayList<Pair<String, PyExpr>>()
        while (true) {
            val op = when {
                match(PyTokType.EQ) -> "=="
                match(PyTokType.NEQ) -> "!="
                match(PyTokType.LT) -> "<"
                match(PyTokType.LTE) -> "<="
                match(PyTokType.GT) -> ">"
                match(PyTokType.GTE) -> ">="
                match(PyTokType.IN) -> "in"
                match(PyTokType.IS) -> if (match(PyTokType.NOT)) "is not" else "is"
                check(PyTokType.NOT) && peek(1).type == PyTokType.IN -> { pos += 2; "not in" }
                else -> null
            } ?: break
            cmps.add(op to parseBitOr())
        }
        return if (cmps.isEmpty()) first else PyExpr.CompareChain(first, cmps)
    }

    private fun parseBitOr(): PyExpr {
        var left = parseBitXor()
        while (match(PyTokType.PIPE)) left = PyExpr.Binary(left, "|", parseBitXor())
        return left
    }

    private fun parseBitXor(): PyExpr {
        var left = parseBitAnd()
        while (match(PyTokType.CARET)) left = PyExpr.Binary(left, "^", parseBitAnd())
        return left
    }

    private fun parseBitAnd(): PyExpr {
        var left = parseShift()
        while (match(PyTokType.AMP)) left = PyExpr.Binary(left, "&", parseShift())
        return left
    }

    private fun parseShift(): PyExpr {
        var left = parseAdd()
        while (true) {
            val op = when {
                match(PyTokType.LSHIFT) -> "<<"
                match(PyTokType.RSHIFT) -> ">>"
                else -> break
            }
            left = PyExpr.Binary(left, op, parseAdd())
        }
        return left
    }

    private fun parseAdd(): PyExpr {
        var left = parseMul()
        while (true) {
            val op = when {
                match(PyTokType.PLUS) -> "+"
                match(PyTokType.MINUS) -> "-"
                else -> break
            }
            left = PyExpr.Binary(left, op, parseMul())
        }
        return left
    }

    private fun parseMul(): PyExpr {
        var left = parseUnary()
        while (true) {
            val op = when {
                match(PyTokType.STAR) -> "*"
                match(PyTokType.SLASH) -> "/"
                match(PyTokType.DSLASH) -> "//"
                match(PyTokType.PERCENT) -> "%"
                else -> break
            }
            left = PyExpr.Binary(left, op, parseUnary())
        }
        return left
    }

    private fun parseUnary(): PyExpr {
        return when {
            match(PyTokType.MINUS) -> PyExpr.Unary("-", parseUnary())
            match(PyTokType.PLUS) -> PyExpr.Unary("+", parseUnary())
            match(PyTokType.TILDE) -> PyExpr.Unary("~", parseUnary())
            else -> parsePower()
        }
    }

    private fun parsePower(): PyExpr {
        val base = parsePostfix()
        return if (match(PyTokType.DSTAR)) PyExpr.Binary(base, "**", parseUnary()) else base
    }

    private fun parsePostfix(): PyExpr {
        var expr = parsePrimary()
        while (true) {
            when {
                match(PyTokType.DOT) -> {
                    val name = expect(PyTokType.IDENT, "Attribute naam chahiye").lexeme
                    expr = PyExpr.Attr(expr, name)
                }
                match(PyTokType.LPAREN) -> {
                    val openTok = peek(-1)
                    val args = parseCallArgs(openTok)
                    expr = PyExpr.Call(expr, args)
                }
                match(PyTokType.LBRACKET) -> {
                    val openTok = peek(-1)
                    if (match(PyTokType.COLON)) {
                        val stop = if (!check(PyTokType.COLON) && !check(PyTokType.RBRACKET)) parseExpr() else null
                        val step = if (match(PyTokType.COLON) && !check(PyTokType.RBRACKET)) parseExpr() else null
                        if (check(PyTokType.COLON)) {
                            val bad = peek()
                            throw ScriptError("Slice me maximum 2 ':' (start:stop:step) allowed hain", bad.line, bad.col, "SyntaxError")
                        }
                        expectClose(PyTokType.RBRACKET, openTok, "]")
                        expr = PyExpr.Slice(expr, null, stop, step)
                    } else {
                        val first = parseExpr()
                        if (match(PyTokType.COLON)) {
                            val stop = if (!check(PyTokType.COLON) && !check(PyTokType.RBRACKET)) parseExpr() else null
                            val step = if (match(PyTokType.COLON) && !check(PyTokType.RBRACKET)) parseExpr() else null
                            if (check(PyTokType.COLON)) {
                                val bad = peek()
                                throw ScriptError("Slice me maximum 2 ':' (start:stop:step) allowed hain", bad.line, bad.col, "SyntaxError")
                            }
                            expectClose(PyTokType.RBRACKET, openTok, "]")
                            expr = PyExpr.Slice(expr, first, stop, step)
                        } else {
                            expectClose(PyTokType.RBRACKET, openTok, "]")
                            expr = PyExpr.Index(expr, first)
                        }
                    }
                }
                else -> break
            }
        }
        return expr
    }

    private fun parseCallArgs(openTok: PyToken): List<PyCallArg> {
        val args = ArrayList<PyCallArg>()
        var seenKw = false
        var seenDoubleStar = false
        val seenKwNames = HashSet<String>()
        while (!check(PyTokType.RPAREN) && !check(PyTokType.EOF)) {
            when {
                match(PyTokType.DSTAR) -> {
                    seenDoubleStar = true
                    args.add(PyCallArg.DoubleStar(parseExpr()))
                }
                match(PyTokType.STAR) -> {
                    if (seenDoubleStar) {
                        val t = peek()
                        throw ScriptError("Positional '*args' '**kwargs' ke baad nahi aa sakta", t.line, t.col, "SyntaxError")
                    }
                    args.add(PyCallArg.Star(parseExpr()))
                }
                check(PyTokType.IDENT) && peek(1).type == PyTokType.ASSIGN -> {
                    val kwTok = tokens[pos]
                    pos += 2
                    if (!seenKwNames.add(kwTok.lexeme)) {
                        throw ScriptError("Keyword argument '${kwTok.lexeme}' do baar pass kiya gaya hai", kwTok.line, kwTok.col, "SyntaxError")
                    }
                    seenKw = true
                    args.add(PyCallArg.Keyword(kwTok.lexeme, parseExpr()))
                }
                else -> {
                    if (seenKw || seenDoubleStar) {
                        val t = peek()
                        throw ScriptError("Positional argument keyword argument ke baad nahi aa sakta", t.line, t.col, "SyntaxError")
                    }
                    val firstExpr = parseExpr()
                    if (check(PyTokType.FOR)) {
                        val clauses = parseCompClauses()
                        if (!check(PyTokType.RPAREN)) {
                            throw ScriptError("Generator expression par parenthesized (...) lagayein", peek().line, peek().col, "SyntaxError")
                        }
                        args.add(PyCallArg.Positional(PyExpr.ListComp(firstExpr, clauses)))
                    } else {
                        args.add(PyCallArg.Positional(firstExpr))
                    }
                }
            }
            if (!match(PyTokType.COMMA)) break
        }
        expectClose(PyTokType.RPAREN, openTok, ")")
        return args
    }

    private fun parsePrimary(): PyExpr {
        val t = peek()
        return when (t.type) {
            PyTokType.NUMBER -> { pos++; PyExpr.NumLit(t.numValue, t.isInt) }
            PyTokType.STRING, PyTokType.FSTRING -> parseAdjacentStrings()
            PyTokType.TRUE -> { pos++; PyExpr.BoolLit(true) }
            PyTokType.FALSE -> { pos++; PyExpr.BoolLit(false) }
            PyTokType.NONE -> { pos++; PyExpr.NoneLit }
            PyTokType.IDENT -> { pos++; PyExpr.Var(t.lexeme) }
            PyTokType.LPAREN -> parseParenOrTupleOrGen()
            PyTokType.LBRACKET -> parseListOrComp()
            PyTokType.LBRACE -> parseDictOrSetOrComp()
            else -> throw ScriptError("Unexpected '${t.lexeme}'", t.line, t.col, "SyntaxError")
        }
    }

    private fun parseAdjacentStrings(): PyExpr {
        val first = tokens[pos++]
        val chunks = mutableListOf(first)
        while (check(PyTokType.STRING) || check(PyTokType.FSTRING)) {
            chunks.add(tokens[pos++])
        }
        if (chunks.size == 1) {
            return if (first.type == PyTokType.STRING) PyExpr.StrLit(first.lexeme)
            else parseFString(first.lexeme, first.line)
        }
        if (chunks.all { it.type == PyTokType.STRING }) {
            return PyExpr.StrLit(chunks.joinToString("") { it.lexeme })
        }
        val mergedParts = ArrayList<FStrPart>()
        for (ch in chunks) {
            if (ch.type == PyTokType.STRING) {
                if (ch.lexeme.isNotEmpty()) mergedParts.add(FStrPart.Literal(ch.lexeme))
            } else {
                mergedParts.addAll(parseFString(ch.lexeme, ch.line).parts)
            }
        }
        return PyExpr.FStrLit(mergedParts)
    }

    private fun parseParenOrTupleOrGen(): PyExpr {
        val openTok = tokens[pos++] // '('
        if (match(PyTokType.RPAREN)) return PyExpr.TupleLit(emptyList())
        val first = if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr())
        if (first is SeqElem.Item && check(PyTokType.FOR)) {
            val clauses = parseCompClauses()
            expectClose(PyTokType.RPAREN, openTok, ")")
            return PyExpr.ListComp(first.expr, clauses)
        }
        if (match(PyTokType.COMMA)) {
            val items = mutableListOf(first)
            while (!check(PyTokType.RPAREN) && !check(PyTokType.EOF)) {
                items.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
                if (!match(PyTokType.COMMA)) break
            }
            expectClose(PyTokType.RPAREN, openTok, ")")
            return PyExpr.TupleLit(items)
        }
        expectClose(PyTokType.RPAREN, openTok, ")")
        return when (first) {
            is SeqElem.Item -> first.expr
            is SeqElem.Star -> throw ScriptError("'*x' ke baad ',' chahiye tuple me", peek().line, peek().col, "SyntaxError")
        }
    }

    private fun parseCompClauses(): List<PyCompClause> {
        val clauses = ArrayList<PyCompClause>()
        while (match(PyTokType.FOR)) {
            val target = exprToTarget(parseForTargetExpr(), peek(-1).line)
            expect(PyTokType.IN, "'in' expected in comprehension")
            val iter = parseOr()
            val filters = ArrayList<PyExpr>()
            while (match(PyTokType.IF)) filters.add(parseOr())
            clauses.add(PyCompClause(target, iter, filters))
        }
        if (clauses.isEmpty()) {
            throw ScriptError("Comprehension mein 'for' chahiye", peek().line, peek().col, "SyntaxError")
        }
        return clauses
    }

    private fun parseListOrComp(): PyExpr {
        val openTok = tokens[pos++] // '['
        if (match(PyTokType.RBRACKET)) return PyExpr.ListLit(emptyList())
        val first = if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr())
        if (first is SeqElem.Item && check(PyTokType.FOR)) {
            val clauses = parseCompClauses()
            expectClose(PyTokType.RBRACKET, openTok, "]")
            return PyExpr.ListComp(first.expr, clauses)
        }
        val items = mutableListOf(first)
        while (match(PyTokType.COMMA)) {
            if (check(PyTokType.RBRACKET)) break
            items.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
        }
        expectClose(PyTokType.RBRACKET, openTok, "]")
        return PyExpr.ListLit(items)
    }

    private fun parseDictOrSetOrComp(): PyExpr {
        val openTok = tokens[pos++] // '{'
        if (match(PyTokType.RBRACE)) return PyExpr.DictLit(emptyList())
        if (match(PyTokType.DSTAR)) {
            val entries = mutableListOf<DictElem>(DictElem.Unpack(parseExpr()))
            while (match(PyTokType.COMMA)) {
                if (check(PyTokType.RBRACE)) break
                if (match(PyTokType.DSTAR)) entries.add(DictElem.Unpack(parseExpr()))
                else {
                    val k = parseExpr()
                    expect(PyTokType.COLON, "':' expected in dict literal")
                    entries.add(DictElem.Entry(k, parseExpr()))
                }
            }
            expectClose(PyTokType.RBRACE, openTok, "}")
            return PyExpr.DictLit(entries)
        }
        if (match(PyTokType.STAR)) {
            val elems = mutableListOf<SeqElem>(SeqElem.Star(parseExpr()))
            while (match(PyTokType.COMMA)) {
                if (check(PyTokType.RBRACE)) break
                elems.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
            }
            expectClose(PyTokType.RBRACE, openTok, "}")
            return PyExpr.SetLit(elems)
        }
        val first = parseExpr()
        if (match(PyTokType.COLON)) {
            val firstVal = parseExpr()
            if (check(PyTokType.FOR)) {
                val clauses = parseCompClauses()
                expectClose(PyTokType.RBRACE, openTok, "}")
                return PyExpr.DictComp(first, firstVal, clauses)
            }
            val entries = mutableListOf<DictElem>(DictElem.Entry(first, firstVal))
            while (match(PyTokType.COMMA)) {
                if (check(PyTokType.RBRACE)) break
                if (match(PyTokType.DSTAR)) entries.add(DictElem.Unpack(parseExpr()))
                else {
                    val k = parseExpr()
                    expect(PyTokType.COLON, "':' expected in dict literal")
                    entries.add(DictElem.Entry(k, parseExpr()))
                }
            }
            expectClose(PyTokType.RBRACE, openTok, "}")
            return PyExpr.DictLit(entries)
        }
        if (check(PyTokType.FOR)) {
            val clauses = parseCompClauses()
            expectClose(PyTokType.RBRACE, openTok, "}")
            return PyExpr.SetComp(first, clauses)
        }
        val setElems = mutableListOf<SeqElem>(SeqElem.Item(first))
        while (match(PyTokType.COMMA)) {
            if (check(PyTokType.RBRACE)) break
            setElems.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
        }
        expectClose(PyTokType.RBRACE, openTok, "}")
        return PyExpr.SetLit(setElems)
    }

    private fun parseFString(taggedRaw: String, startLine: Int): PyExpr.FStrLit {
        val isRaw = taggedRaw.startsWith("R:")
        val raw = if (taggedRaw.startsWith("R:") || taggedRaw.startsWith("E:")) taggedRaw.substring(2) else taggedRaw
        val parts = ArrayList<FStrPart>()
        val lit = StringBuilder()
        var i = 0
        var curLine = startLine
        val len = raw.length

        fun flushLit() {
            if (lit.isNotEmpty()) {
                parts.add(FStrPart.Literal(lit.toString()))
                lit.clear()
            }
        }

        while (i < len) {
            val c = raw[i]
            if (c == '\\' && i + 1 < len) {
                val nx = raw[i + 1]
                if (isRaw) {
                    lit.append('\\').append(nx); if (nx == '\n') curLine++; i += 2; continue
                }
                when (nx) {
                    'n' -> { lit.append('\n'); i += 2 }
                    'r' -> { lit.append('\r'); i += 2 }
                    't' -> { lit.append('\t'); i += 2 }
                    '\\' -> { lit.append('\\'); i += 2 }
                    '\'' -> { lit.append('\''); i += 2 }
                    '"' -> { lit.append('"'); i += 2 }
                    'b' -> { lit.append('\b'); i += 2 }
                    'f' -> { lit.append('\u000C'); i += 2 }
                    '0' -> { lit.append('\u0000'); i += 2 }
                    '\n' -> { curLine++; i += 2 }
                    'x' -> {
                        if (i + 4 <= len) {
                            val cp = raw.substring(i + 2, i + 4).toIntOrNull(16)
                                ?: throw ScriptError("Invalid \\x escape", curLine, 1, "SyntaxError")
                            lit.append(cp.toChar()); i += 4
                        } else throw ScriptError("Incomplete \\x escape", curLine, 1, "SyntaxError")
                    }
                    'u' -> {
                        if (i + 6 <= len) {
                            val cp = raw.substring(i + 2, i + 6).toIntOrNull(16)
                                ?: throw ScriptError("Invalid \\u escape", curLine, 1, "SyntaxError")
                            lit.append(cp.toChar()); i += 6
                        } else throw ScriptError("Incomplete \\u escape", curLine, 1, "SyntaxError")
                    }
                    else -> { lit.append('\\').append(nx); i += 2 }
                }
                continue
            }
            if (c == '{') {
                if (i + 1 < len && raw[i + 1] == '{') { lit.append('{'); i += 2; continue }
                flushLit()
                val exprLine = curLine
                i++ // consume '{'
                val exprStart = i
                var braceDepth = 1
                var bracketDepth = 0
                var inQ: Char? = null
                var inTriple = false
                var inFmt = false
                while (i < len && braceDepth > 0) {
                    val ec = raw[i]
                    if (ec == '\n') curLine++
                    if (inQ != null) {
                        if (ec == '\\' && i + 1 < len) { i += 2; continue }
                        if (inTriple && i + 2 < len && ec == inQ && raw[i + 1] == inQ && raw[i + 2] == inQ) {
                            inQ = null; inTriple = false; i += 3; continue
                        }
                        if (!inTriple && ec == inQ) inQ = null
                        i++; continue
                    }
                    when {
                        !inFmt && (ec == '\'' || ec == '"') -> {
                            if (i + 2 < len && raw[i + 1] == ec && raw[i + 2] == ec) {
                                inQ = ec; inTriple = true; i += 3
                            } else { inQ = ec; inTriple = false; i++ }
                        }
                        ec == '(' || ec == '[' -> { bracketDepth++; i++ }
                        ec == ')' || ec == ']' -> { if (bracketDepth > 0) bracketDepth--; i++ }
                        ec == '{' -> { braceDepth++; i++ }
                        ec == '}' -> { braceDepth--; if (braceDepth > 0) i++ }
                        ec == ':' && braceDepth == 1 && bracketDepth == 0 && raw.getOrNull(i + 1) != '=' -> {
                            inFmt = true; i++
                        }
                        else -> i++
                    }
                }
                if (braceDepth != 0) {
                    throw ScriptError("f-string mein '}' band nahi hua", exprLine, 1, "SyntaxError")
                }
                val fullInside = raw.substring(exprStart, i)
                i++ // consume closing '}'
                if (fullInside.isBlank()) {
                    throw ScriptError("f-string {} khali hai", exprLine, 1, "SyntaxError")
                }

                // Split top-level expression, optional debug '=', optional '!conv', optional ':formatSpec'
                var bDepth = 0; var sq: Char? = null; var tr = false
                var splitConv = -1; var splitColon = -1; var debugEqIdx = -1
                var j = 0
                while (j < fullInside.length) {
                    val ch = fullInside[j]
                    if (sq != null) {
                        if (ch == '\\' && j + 1 < fullInside.length) { j += 2; continue }
                        if (tr && j + 2 < fullInside.length && ch == sq && fullInside[j + 1] == sq && fullInside[j + 2] == sq) {
                            sq = null; tr = false; j += 3; continue
                        }
                        if (!tr && ch == sq) sq = null
                        j++; continue
                    }
                    when (ch) {
                        '\'', '"' -> {
                            if (j + 2 < fullInside.length && fullInside[j + 1] == ch && fullInside[j + 2] == ch) {
                                sq = ch; tr = true; j += 3
                            } else { sq = ch; tr = false; j++ }
                        }
                        '(', '[', '{' -> { bDepth++; j++ }
                        ')', ']', '}' -> { if (bDepth > 0) bDepth--; j++ }
                        '=' -> {
                            if (bDepth == 0) {
                                val prev = fullInside.getOrNull(j - 1)
                                val next = fullInside.getOrNull(j + 1)
                                if (prev !in listOf('=', '!', '<', '>') && next != '=') {
                                    debugEqIdx = j
                                }
                            }
                            j++
                        }
                        '!' -> {
                            if (bDepth == 0 && fullInside.getOrNull(j + 1) != '=') {
                                if (splitConv < 0) splitConv = j
                            }
                            j++
                        }
                        ':' -> {
                            if (bDepth == 0 && fullInside.getOrNull(j + 1) != '=') {
                                splitColon = j; break
                            }
                            j++
                        }
                        else -> j++
                    }
                }
                val convPos = if (splitConv >= 0 && (splitColon < 0 || splitConv < splitColon)) splitConv else -1
                val exprEnd = when {
                    debugEqIdx >= 0 && (convPos < 0 || debugEqIdx < convPos) && (splitColon < 0 || debugEqIdx < splitColon) -> debugEqIdx
                    convPos >= 0 -> convPos
                    splitColon >= 0 -> splitColon
                    else -> fullInside.length
                }
                val trimmedExpr = fullInside.substring(0, exprEnd).trim()
                if (trimmedExpr.isEmpty()) {
                    throw ScriptError("f-string {} khali hai", exprLine, 1, "SyntaxError")
                }
                val debugPrefix = if (debugEqIdx >= 0 && debugEqIdx == exprEnd) fullInside.substring(0, debugEqIdx + 1) else null
                var convChar: Char? = if (convPos >= 0) {
                    val cStr = fullInside.substring(convPos + 1, if (splitColon >= 0) splitColon else fullInside.length).trim()
                    if (cStr.length != 1 || cStr[0] !in listOf('s', 'r', 'a')) {
                        throw ScriptError("f-string me invalid conversion '!$cStr' (sirf !s, !r ya !a supported hai)", exprLine, 1, "SyntaxError")
                    }
                    cStr[0]
                } else null
                if (debugPrefix != null && convChar == null && splitColon < 0) convChar = 'r'
                val rawSpec = if (splitColon >= 0) fullInside.substring(splitColon + 1) else ""
                val specExpr = if (rawSpec.contains('{')) parseFString("E:$rawSpec", exprLine) else null

                val exprTokens = PyLexer(trimmedExpr, lineOffset = exprLine - 1).tokenize()
                val parsedExpr = PyParser(exprTokens).parseSingleExpr()
                parts.add(
                    FStrPart.Expr(
                        expr = parsedExpr,
                        rawExpr = trimmedExpr,
                        conversion = convChar,
                        formatSpec = if (specExpr == null) rawSpec else "",
                        formatSpecExpr = specExpr,
                        debugPrefix = debugPrefix,
                        line = exprLine
                    )
                )
            } else if (c == '}') {
                if (i + 1 < len && raw[i + 1] == '}') { lit.append('}'); i += 2; continue }
                throw ScriptError("f-string me single '}' allowed nahi hai (literal ke liye '}}' likhein)", curLine, 1, "SyntaxError")
            } else {
                if (c == '\n') curLine++
                lit.append(c); i++
            }
        }
        flushLit()
        return PyExpr.FStrLit(parts)
    }

    companion object {
        private val AUG_ASSIGN_OPS = setOf(
            PyTokType.PLUSEQ, PyTokType.MINUSEQ, PyTokType.STAREQ, PyTokType.SLASHEQ,
            PyTokType.DSLASHEQ, PyTokType.PERCENTEQ, PyTokType.DSTAREQ,
            PyTokType.AMPEQ, PyTokType.PIPEEQ, PyTokType.CARETEQ,
            PyTokType.LSHIFTEQ, PyTokType.RSHIFTEQ
        )
    }
}
