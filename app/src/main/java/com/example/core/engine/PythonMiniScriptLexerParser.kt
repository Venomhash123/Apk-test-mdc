package com.example.core.engine

class ScriptError(
    val rawMessage: String,
    val line: Int = 0,
    val col: Int = 0,
    val errorType: String = "RuntimeError"
) : RuntimeException(
    if (line > 0) "Line $line: $rawMessage" else rawMessage
)

internal enum class PyTokType {
    IDENT, NUMBER, STRING, FSTRING,
    NEWLINE, INDENT, DEDENT, EOF,
    LPAREN, RPAREN, LBRACKET, RBRACKET, LBRACE, RBRACE,
    COMMA, COLON, SEMICOLON, DOT,
    PLUS, MINUS, STAR, SLASH, DSLASH, PERCENT, DSTAR,
    AMP, PIPE, CARET, TILDE, LSHIFT, RSHIFT,
    EQ, PLUS_EQ, MINUS_EQ, STAR_EQ, SLASH_EQ, PERCENT_EQ, DSLASH_EQ, DSTAR_EQ,
    AMP_EQ, PIPE_EQ, CARET_EQ, LSHIFT_EQ, RSHIFT_EQ,
    EQEQ, NEQ, LT, LTE, GT, GTE,
    IF, ELIF, ELSE, FOR, IN, IS, WHILE, DEF, LAMBDA,
    RETURN, BREAK, CONTINUE, PASS, DEL, TRY, EXCEPT, FINALLY, RAISE, ASSERT, GLOBAL, NONLOCAL, AS,
    AND, OR, NOT, TRUE, FALSE, NONE
}

internal data class PyToken(
    val type: PyTokType,
    val lexeme: String,
    val line: Int,
    val numValue: Double = 0.0,
    val isInt: Boolean = false,
    val col: Int = 1
)

internal data class PyParam(
    val name: String,
    val defaultExpr: PyExpr? = null,
    val isVarArg: Boolean = false,
    val isKwArg: Boolean = false,
    val isKwOnly: Boolean = false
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

internal data class CompClause(
    val target: PyTarget,
    val iterable: PyExpr,
    val filters: List<PyExpr> = emptyList()
)

internal data class ExceptHandler(
    val types: List<String>,
    val alias: String?,
    val body: List<PyStmt>,
    val line: Int
)

internal sealed class PyStmt {
    abstract val line: Int

    data class ExprStmt(val expr: PyExpr, override val line: Int) : PyStmt()
    data class Assign(
        val targets: List<PyTarget>,
        val op: String,
        val value: PyExpr,
        override val line: Int
    ) : PyStmt()

    data class IfStmt(
        val branches: List<Pair<PyExpr, List<PyStmt>>>,
        val elseBody: List<PyStmt>,
        override val line: Int
    ) : PyStmt()

    data class ForStmt(
        val target: PyTarget,
        val iterable: PyExpr,
        val body: List<PyStmt>,
        override val line: Int,
        val elseBody: List<PyStmt> = emptyList()
    ) : PyStmt()

    data class WhileStmt(
        val cond: PyExpr,
        val body: List<PyStmt>,
        override val line: Int,
        val elseBody: List<PyStmt> = emptyList()
    ) : PyStmt()

    data class DefStmt(
        val name: String,
        val params: List<PyParam>,
        val body: List<PyStmt>,
        override val line: Int
    ) : PyStmt()

    data class TryStmt(
        val tryBody: List<PyStmt>,
        val handlers: List<ExceptHandler>,
        val elseBody: List<PyStmt>,
        val finallyBody: List<PyStmt>,
        override val line: Int
    ) : PyStmt()

    data class ReturnStmt(val value: PyExpr?, override val line: Int) : PyStmt()
    data class RaiseStmt(val expr: PyExpr?, override val line: Int) : PyStmt()
    data class AssertStmt(val cond: PyExpr, val msg: PyExpr?, override val line: Int) : PyStmt()
    data class DelStmt(val targets: List<PyTarget>, override val line: Int) : PyStmt()
    data class GlobalStmt(val names: List<String>, override val line: Int) : PyStmt()
    data class NonlocalStmt(val names: List<String>, override val line: Int) : PyStmt()
    data class BreakStmt(override val line: Int) : PyStmt()
    data class ContinueStmt(override val line: Int) : PyStmt()
    data class PassStmt(override val line: Int) : PyStmt()
}

internal sealed class SeqElem {
    data class Item(val expr: PyExpr) : SeqElem()
    data class Star(val expr: PyExpr) : SeqElem()
}

internal sealed class DictElem {
    data class Entry(val key: PyExpr, val value: PyExpr) : DictElem()
    data class Unpack(val expr: PyExpr) : DictElem()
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
    data class ListComp(val expr: PyExpr, val clauses: List<CompClause>) : PyExpr()
    data class SetComp(val expr: PyExpr, val clauses: List<CompClause>) : PyExpr()
    data class DictComp(val keyExpr: PyExpr, val valExpr: PyExpr, val clauses: List<CompClause>) : PyExpr()
    data class Lambda(val params: List<PyParam>, val body: PyExpr) : PyExpr()
    data class Unary(val op: String, val operand: PyExpr) : PyExpr()
    data class Binary(val left: PyExpr, val op: String, val right: PyExpr) : PyExpr()
    data class CompareChain(val first: PyExpr, val comparisons: List<Pair<String, PyExpr>>) : PyExpr()
    data class Ternary(val cond: PyExpr, val thenExpr: PyExpr, val elseExpr: PyExpr) : PyExpr()
    data class Call(val callee: PyExpr, val args: List<PyCallArg>) : PyExpr()
    data class Attr(val obj: PyExpr, val name: String) : PyExpr()
    data class Index(val obj: PyExpr, val index: PyExpr) : PyExpr()
    data class Slice(
        val obj: PyExpr,
        val start: PyExpr?,
        val stop: PyExpr?,
        val step: PyExpr? = null
    ) : PyExpr()
}

internal sealed class FStrPart {
    data class Text(val value: String) : FStrPart()
    data class Expr(
        val expr: PyExpr,
        val conversion: Char? = null,
        val formatSpec: String? = null,
        val formatSpecExpr: PyExpr.FStrLit? = null,
        val line: Int = 0
    ) : FStrPart()
}

private val PY_KEYWORDS = mapOf(
    "if" to PyTokType.IF,
    "elif" to PyTokType.ELIF,
    "else" to PyTokType.ELSE,
    "for" to PyTokType.FOR,
    "in" to PyTokType.IN,
    "is" to PyTokType.IS,
    "while" to PyTokType.WHILE,
    "def" to PyTokType.DEF,
    "lambda" to PyTokType.LAMBDA,
    "return" to PyTokType.RETURN,
    "break" to PyTokType.BREAK,
    "continue" to PyTokType.CONTINUE,
    "pass" to PyTokType.PASS,
    "del" to PyTokType.DEL,
    "try" to PyTokType.TRY,
    "except" to PyTokType.EXCEPT,
    "finally" to PyTokType.FINALLY,
    "raise" to PyTokType.RAISE,
    "assert" to PyTokType.ASSERT,
    "global" to PyTokType.GLOBAL,
    "nonlocal" to PyTokType.NONLOCAL,
    "as" to PyTokType.AS,
    "and" to PyTokType.AND,
    "or" to PyTokType.OR,
    "not" to PyTokType.NOT,
    "True" to PyTokType.TRUE,
    "False" to PyTokType.FALSE,
    "None" to PyTokType.NONE
)

internal class PyLexer(private val src: String, private val lineOffset: Int = 0) {
    private val n = src.length
    private var pos = 0
    private var line = 1 + lineOffset
    private var lineStartPos = 0
    private var parenDepth = 0
    private val indentStack = ArrayDeque<Int>().apply { addLast(0) }
    private var atLineStart = true

    private fun currentCol(at: Int = pos): Int = (at - lineStartPos + 1).coerceAtLeast(1)

    private fun isSpaceChar(ch: Char): Boolean =
        ch == ' ' || ch == '\t' || ch == '\u00A0' || ch == '\u2002' || ch == '\u2003' || ch == '\u2009' || ch == '\u3000'

    private fun advanceNewline() {
        val ch = src[pos]
        pos++
        if (ch == '\r' && pos < n && src[pos] == '\n') pos++
        line++
        lineStartPos = pos
    }

    private fun matchStringPrefix(): Triple<Int, Boolean, Boolean>? {
        val c0 = src[pos].lowercaseChar()
        if (pos + 2 < n && (src[pos + 2] == '"' || src[pos + 2] == '\'')) {
            val c1 = src[pos + 1].lowercaseChar()
            if ((c0 == 'r' && c1 == 'f') || (c0 == 'f' && c1 == 'r')) {
                return Triple(2, true, true)
            }
        }
        if (pos + 1 < n && (src[pos + 1] == '"' || src[pos + 1] == '\'')) {
            return when (c0) {
                'f' -> Triple(1, true, false)
                'r' -> Triple(1, false, true)
                'u' -> Triple(1, false, false)
                else -> null
            }
        }
        return null
    }

    fun tokenize(): List<PyToken> {
        val out = ArrayList<PyToken>()
        while (pos < n) {
            if (atLineStart && parenDepth == 0) {
                var spaces = 0
                var tmp = pos
                while (tmp < n && isSpaceChar(src[tmp])) {
                    spaces += if (src[tmp] == '\t') 4 else 1
                    tmp++
                }
                if (tmp >= n) {
                    pos = tmp
                    break
                }
                val ch = src[tmp]
                if (ch == '\r' || ch == '\n') {
                    pos = tmp
                    advanceNewline()
                    continue
                }
                if (ch == '#') {
                    pos = tmp
                    skipComment()
                    continue
                }
                pos = tmp
                val col = currentCol()
                val top = indentStack.last()
                if (spaces > top) {
                    if (out.isEmpty() || out.last().type == PyTokType.EOF) {
                        throw ScriptError(
                            "Shuru ki line me extra $spaces space(s) hain — pehli line left edge se likhein",
                            line,
                            col,
                            "IndentationError"
                        )
                    }
                    indentStack.addLast(spaces)
                    out.add(PyToken(PyTokType.INDENT, "", line, col = col))
                } else if (spaces < top) {
                    while (indentStack.size > 1 && indentStack.last() > spaces) {
                        indentStack.removeLast()
                        out.add(PyToken(PyTokType.DEDENT, "", line, col = col))
                    }
                    if (indentStack.last() != spaces) {
                        throw ScriptError(
                            "Galat indentation — yahan $spaces space(s) hain, expected ${indentStack.toList().joinToString(" ya ")}",
                            line,
                            col,
                            "IndentationError"
                        )
                    }
                }
                atLineStart = false
            }

            val c = src[pos]
            when {
                isSpaceChar(c) -> pos++
                c == '#' -> skipComment()
                c == '\r' || c == '\n' -> {
                    val nlLine = line
                    val nlCol = currentCol()
                    advanceNewline()
                    if (parenDepth == 0 && (out.isEmpty() || out.last().type != PyTokType.NEWLINE)) {
                        out.add(PyToken(PyTokType.NEWLINE, "\n", nlLine, col = nlCol))
                    }
                    atLineStart = true
                }
                c == '\\' && pos + 1 < n && (src[pos + 1] == '\n' || src[pos + 1] == '\r') -> {
                    pos++
                    advanceNewline()
                }
                c == '"' || c == '\'' -> out.add(readString(isFString = false, isRaw = false, prefixLen = 0))
                else -> {
                    val prefix = matchStringPrefix()
                    if (prefix != null) {
                        val (pLen, isF, isR) = prefix
                        out.add(readString(isFString = isF, isRaw = isR, prefixLen = pLen))
                    } else if (c.isDigit() || (c == '.' && pos + 1 < n && src[pos + 1].isDigit())) {
                        out.add(readNumber())
                    } else if (c.isLetter() || c == '_') {
                        out.add(readIdent())
                    } else {
                        out.add(readSymbol())
                    }
                }
            }
        }
        if (out.isNotEmpty() && out.last().type != PyTokType.NEWLINE) {
            out.add(PyToken(PyTokType.NEWLINE, "\n", line, col = currentCol()))
        }
        while (indentStack.size > 1) {
            indentStack.removeLast()
            out.add(PyToken(PyTokType.DEDENT, "", line, col = currentCol()))
        }
        out.add(PyToken(PyTokType.EOF, "", line, col = currentCol()))
        return out
    }

    private fun skipComment() {
        while (pos < n && src[pos] != '\n' && src[pos] != '\r') pos++
    }

    private fun isTripleQuoteAt(idx: Int, q: Char): Boolean =
        idx + 2 < n && src[idx] == q && src[idx + 1] == q && src[idx + 2] == q

    private fun readString(isFString: Boolean, isRaw: Boolean, prefixLen: Int): PyToken {
        val startCol = currentCol()
        val startLine = line
        pos += prefixLen
        val quote = src[pos]
        val isTriple = isTripleQuoteAt(pos, quote)
        pos += if (isTriple) 3 else 1

        data class FExprFrame(
            var inFormatSpec: Boolean = false,
            var bracketDepth: Int = 0,
            var dictBraceDepth: Int = 0
        )

        val sb = StringBuilder()
        val fStack = ArrayDeque<FExprFrame>()
        var innerQuote: Char? = null
        var innerTriple = false
        var inInnerComment = false

        while (pos < n) {
            val ch = src[pos]

            // Inside an f-string `{...}` expression
            if (isFString && fStack.isNotEmpty()) {
                val top = fStack.last()
                if (top.inFormatSpec) {
                    if (ch == '{') {
                        fStack.addLast(FExprFrame())
                        sb.append(ch); pos++; continue
                    }
                    if (ch == '}') {
                        fStack.removeLast()
                        sb.append(ch); pos++; continue
                    }
                    if ((!isTriple && ch == quote) || (isTriple && isTripleQuoteAt(pos, quote))) {
                        throw ScriptError("f-string me '{' band nahi hua (missing '}')", startLine, startCol, "SyntaxError")
                    }
                    if (ch == '\n' || ch == '\r') {
                        if (!isTriple) {
                            throw ScriptError("f-string band nahi hui (quote missing)", startLine, startCol, "SyntaxError")
                        }
                        if (ch == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                            sb.append('\n'); pos += 2
                        } else {
                            sb.append('\n'); pos++
                        }
                        line++; lineStartPos = pos
                        continue
                    }
                    sb.append(ch); pos++
                    continue
                }
                if (inInnerComment) {
                    if (ch == '\n' || ch == '\r') {
                        if (!isTriple) {
                            throw ScriptError("f-string band nahi hui (quote missing)", startLine, startCol, "SyntaxError")
                        }
                        if (ch == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                            sb.append('\n'); pos += 2
                        } else {
                            sb.append('\n'); pos++
                        }
                        line++; lineStartPos = pos
                        inInnerComment = false
                    } else {
                        sb.append(ch); pos++
                    }
                    continue
                }
                if (innerQuote != null) {
                    if (ch == '\n' || ch == '\r') {
                        if (!innerTriple) {
                            throw ScriptError("f-string ke andar string band nahi hui", line, currentCol(), "SyntaxError")
                        }
                        if (ch == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                            sb.append('\n'); pos += 2
                        } else {
                            sb.append('\n'); pos++
                        }
                        line++; lineStartPos = pos
                        continue
                    }
                    if (ch == '\\' && pos + 1 < n) {
                        sb.append(ch)
                        pos++
                        val nxt = src[pos]
                        if (nxt == '\n' || nxt == '\r') {
                            if (nxt == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                                sb.append('\n'); pos += 2
                            } else {
                                sb.append('\n'); pos++
                            }
                            line++; lineStartPos = pos
                        } else {
                            sb.append(nxt)
                            pos++
                        }
                        continue
                    }
                    if (innerTriple && isTripleQuoteAt(pos, innerQuote)) {
                        sb.append(innerQuote).append(innerQuote).append(innerQuote)
                        pos += 3
                        innerQuote = null
                        innerTriple = false
                        continue
                    }
                    if (!innerTriple && ch == innerQuote) {
                        sb.append(ch)
                        pos++
                        innerQuote = null
                        continue
                    }
                    sb.append(ch)
                    pos++
                    continue
                }

                // Not inside inner quote, still inside `{...}` expression part
                if (ch == '#') {
                    inInnerComment = true
                    sb.append(ch); pos++
                    continue
                }
                if (ch == '\'' || ch == '"') {
                    if (isTripleQuoteAt(pos, ch)) {
                        innerQuote = ch
                        innerTriple = true
                        sb.append(ch).append(ch).append(ch)
                        pos += 3
                    } else {
                        innerQuote = ch
                        innerTriple = false
                        sb.append(ch)
                        pos++
                    }
                    continue
                }
                if (ch == '\n' || ch == '\r') {
                    if (!isTriple) {
                        throw ScriptError("f-string band nahi hui (quote missing)", startLine, startCol, "SyntaxError")
                    }
                    if (ch == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                        sb.append('\n'); pos += 2
                    } else {
                        sb.append('\n'); pos++
                    }
                    line++; lineStartPos = pos
                    continue
                }
                when (ch) {
                    '(', '[' -> top.bracketDepth++
                    ')', ']' -> if (top.bracketDepth > 0) top.bracketDepth--
                    '{' -> top.dictBraceDepth++
                    '}' -> {
                        if (top.dictBraceDepth > 0) top.dictBraceDepth--
                        else fStack.removeLast()
                    }
                    ':' -> {
                        if (top.bracketDepth == 0 && top.dictBraceDepth == 0 &&
                            !(pos + 1 < n && src[pos + 1] == '=')
                        ) {
                            top.inFormatSpec = true
                        }
                    }
                }
                sb.append(ch); pos++
                continue
            }

            // Outside f-string `{...}` expression (or regular string)
            val atClose = if (isTriple) isTripleQuoteAt(pos, quote) else ch == quote
            if (atClose) {
                pos += if (isTriple) 3 else 1
                return PyToken(
                    type = if (isFString) PyTokType.FSTRING else PyTokType.STRING,
                    lexeme = sb.toString(),
                    line = startLine,
                    col = startCol
                )
            }

            if (ch == '\n' || ch == '\r') {
                if (!isTriple) {
                    throw ScriptError("String band nahi hui (quote missing)", startLine, startCol, "SyntaxError")
                }
                if (ch == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                    sb.append('\n'); pos += 2
                } else {
                    sb.append('\n'); pos++
                }
                line++; lineStartPos = pos
                continue
            }

            if (isFString) {
                if (ch == '{') {
                    if (pos + 1 < n && src[pos + 1] == '{') {
                        sb.append("{{"); pos += 2; continue
                    }
                    fStack.addLast(FExprFrame())
                    sb.append(ch); pos++; continue
                }
                if (ch == '}') {
                    if (pos + 1 < n && src[pos + 1] == '}') {
                        sb.append("}}"); pos += 2; continue
                    }
                    throw ScriptError(
                        "f-string me single '}' allowed nahi hai (literal ke liye '}}' likhein)",
                        line,
                        currentCol(),
                        "SyntaxError"
                    )
                }
            }

            if (ch == '\\' && pos + 1 < n) {
                if (isRaw) {
                    val nxt = src[pos + 1]
                    if (nxt == '\n' || nxt == '\r') {
                        sb.append('\\')
                        pos++
                        if (nxt == '\r' && pos + 1 < n && src[pos + 1] == '\n') {
                            sb.append('\n'); pos += 2
                        } else {
                            sb.append('\n'); pos++
                        }
                        line++; lineStartPos = pos
                    } else if (nxt == quote || nxt == '\\') {
                        sb.append('\\').append(nxt)
                        pos += 2
                    } else {
                        sb.append('\\')
                        pos++
                    }
                } else {
                    pos++
                    val esc = src[pos]
                    when (esc) {
                        '\n' -> { pos++; line++; lineStartPos = pos }
                        '\r' -> {
                            pos++
                            if (pos < n && src[pos] == '\n') pos++
                            line++; lineStartPos = pos
                        }
                        'n' -> { sb.append('\n'); pos++ }
                        't' -> { sb.append('\t'); pos++ }
                        'r' -> { sb.append('\r'); pos++ }
                        '\\' -> { sb.append('\\'); pos++ }
                        '\'' -> { sb.append('\''); pos++ }
                        '"' -> { sb.append('"'); pos++ }
                        'a' -> { sb.append('\u0007'); pos++ }
                        'b' -> { sb.append('\b'); pos++ }
                        'f' -> { sb.append('\u000C'); pos++ }
                        'v' -> { sb.append('\u000B'); pos++ }
                        in '0'..'7' -> {
                            var octVal = esc - '0'
                            var count = 1
                            pos++
                            while (count < 3 && pos < n && src[pos] in '0'..'7') {
                                octVal = octVal * 8 + (src[pos] - '0')
                                pos++
                                count++
                            }
                            sb.append((octVal and 0xFF).toChar())
                        }
                        'x' -> {
                            if (pos + 2 < n) {
                                val hex = src.substring(pos + 1, pos + 3)
                                val code = hex.toIntOrNull(16)
                                if (code != null) { sb.append(code.toChar()); pos += 3 }
                                else throw ScriptError("Invalid \\x escape '\\x$hex'", line, currentCol(), "SyntaxError")
                            } else throw ScriptError("Incomplete \\x escape", line, currentCol(), "SyntaxError")
                        }
                        'u' -> {
                            if (pos + 4 < n) {
                                val hex = src.substring(pos + 1, pos + 5)
                                val code = hex.toIntOrNull(16)
                                if (code != null) { sb.append(code.toChar()); pos += 5 }
                                else throw ScriptError("Invalid \\u escape '\\u$hex'", line, currentCol(), "SyntaxError")
                            } else throw ScriptError("Incomplete \\u escape", line, currentCol(), "SyntaxError")
                        }
                        'U' -> {
                            if (pos + 8 < n) {
                                val hex = src.substring(pos + 1, pos + 9)
                                val code = hex.toIntOrNull(16)
                                if (code != null && Character.isValidCodePoint(code)) {
                                    sb.appendCodePoint(code); pos += 9
                                } else throw ScriptError("Invalid \\U escape '\\U$hex'", line, currentCol(), "SyntaxError")
                            } else throw ScriptError("Incomplete \\U escape", line, currentCol(), "SyntaxError")
                        }
                        else -> { sb.append('\\').append(esc); pos++ }
                    }
                }
            } else {
                sb.append(ch)
                pos++
            }
        }

        val kind = if (isTriple) "Triple-quoted string ($quote$quote$quote)" else "String"
        throw ScriptError("$kind band nahi hui (quote missing)", startLine, startCol, "SyntaxError")
    }

    private fun readNumber(): PyToken {
        val start = pos
        val startLine = line
        val startCol = currentCol()

        // Hex / Octal / Binary integer literals
        if (src[pos] == '0' && pos + 1 < n) {
            val baseChar = src[pos + 1].lowercaseChar()
            if (baseChar == 'x' || baseChar == 'o' || baseChar == 'b') {
                val radix = when (baseChar) { 'x' -> 16; 'o' -> 8; else -> 2 }
                pos += 2
                while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
                val raw = src.substring(start, pos)
                val body = raw.substring(2)
                if (body.isEmpty() || body.endsWith("_") || body.contains("__") || body.startsWith("__")) {
                    throw ScriptError("Invalid number '$raw'", startLine, startCol, "SyntaxError")
                }
                val digits = body.replace("_", "")
                val parsed = digits.toLongOrNull(radix)
                    ?: throw ScriptError("Invalid number '$raw'", startLine, startCol, "SyntaxError")
                return PyToken(PyTokType.NUMBER, raw, startLine, numValue = parsed.toDouble(), isInt = true, col = startCol)
            }
        }

        var isFloat = false
        while (pos < n && (src[pos].isDigit() || src[pos] == '_')) pos++

        if (pos < n && src[pos] == '.') {
            val next = if (pos + 1 < n) src[pos + 1] else '\u0000'
            if (next.isDigit()) {
                isFloat = true
                pos++
                while (pos < n && (src[pos].isDigit() || src[pos] == '_')) pos++
            } else if (next != '.' && !next.isLetter() && next != '_') {
                isFloat = true
                pos++
            }
        }

        // Reject second decimal point like `1.2.3`
        if (pos < n && src[pos] == '.' && (pos + 1 < n && src[pos + 1].isDigit())) {
            while (pos < n && (src[pos].isDigit() || src[pos] == '.' || src[pos] == '_')) pos++
            val bad = src.substring(start, pos)
            throw ScriptError("Invalid number '$bad' — ek se zyada decimal point '.' nahi ho sakta", startLine, startCol, "SyntaxError")
        }

        // Scientific notation: 1e3, 1.5e-2, 2E+4
        if (pos < n && (src[pos] == 'e' || src[pos] == 'E')) {
            isFloat = true
            pos++
            if (pos < n && (src[pos] == '+' || src[pos] == '-')) pos++
            val expStart = pos
            while (pos < n && (src[pos].isDigit() || src[pos] == '_')) pos++
            if (pos == expStart) {
                val bad = src.substring(start, pos)
                throw ScriptError("Invalid scientific notation '$bad'", startLine, startCol, "SyntaxError")
            }
        }

        // Reject trailing identifier chars like `12abc`
        if (pos < n && (src[pos].isLetter() || src[pos] == '_')) {
            while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
            val bad = src.substring(start, pos)
            throw ScriptError(
                "Invalid number/identifier '$bad' — variable name digit se start nahi ho sakta",
                startLine,
                startCol,
                "SyntaxError"
            )
        }

        val raw = src.substring(start, pos)
        if (raw.contains("__") || raw.endsWith("_") || raw.contains("._") || raw.contains("_.") ||
            raw.contains("_e", ignoreCase = true) || raw.contains("e_", ignoreCase = true) ||
            raw.contains("+_") || raw.contains("-_")
        ) {
            throw ScriptError("Invalid underscore placement in number '$raw'", startLine, startCol, "SyntaxError")
        }
        val clean = raw.replace("_", "")
        val num = clean.toDoubleOrNull() ?: throw ScriptError("Invalid number '$raw'", startLine, startCol, "SyntaxError")
        return PyToken(PyTokType.NUMBER, raw, startLine, numValue = num, isInt = !isFloat, col = startCol)
    }

    private fun readIdent(): PyToken {
        val start = pos
        val startLine = line
        val startCol = currentCol()
        while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
        val word = src.substring(start, pos)
        val type = PY_KEYWORDS[word] ?: PyTokType.IDENT
        return PyToken(type, word, startLine, col = startCol)
    }

    private fun readSymbol(): PyToken {
        val c = src[pos]
        val next = if (pos + 1 < n) src[pos + 1] else '\u0000'
        val next2 = if (pos + 2 < n) src[pos + 2] else '\u0000'
        val startLine = line
        val startCol = currentCol()
        pos++
        return when (c) {
            '(' -> { parenDepth++; PyToken(PyTokType.LPAREN, "(", startLine, col = startCol) }
            ')' -> { if (parenDepth > 0) parenDepth--; PyToken(PyTokType.RPAREN, ")", startLine, col = startCol) }
            '[' -> { parenDepth++; PyToken(PyTokType.LBRACKET, "[", startLine, col = startCol) }
            ']' -> { if (parenDepth > 0) parenDepth--; PyToken(PyTokType.RBRACKET, "]", startLine, col = startCol) }
            '{' -> { parenDepth++; PyToken(PyTokType.LBRACE, "{", startLine, col = startCol) }
            '}' -> { if (parenDepth > 0) parenDepth--; PyToken(PyTokType.RBRACE, "}", startLine, col = startCol) }
            ',' -> PyToken(PyTokType.COMMA, ",", startLine, col = startCol)
            ':' -> PyToken(PyTokType.COLON, ":", startLine, col = startCol)
            ';' -> PyToken(PyTokType.SEMICOLON, ";", startLine, col = startCol)
            '.' -> PyToken(PyTokType.DOT, ".", startLine, col = startCol)
            '~' -> PyToken(PyTokType.TILDE, "~", startLine, col = startCol)
            '&' -> if (next == '=') { pos++; PyToken(PyTokType.AMP_EQ, "&=", startLine, col = startCol) }
            else PyToken(PyTokType.AMP, "&", startLine, col = startCol)
            '|' -> if (next == '=') { pos++; PyToken(PyTokType.PIPE_EQ, "|=", startLine, col = startCol) }
            else PyToken(PyTokType.PIPE, "|", startLine, col = startCol)
            '^' -> if (next == '=') { pos++; PyToken(PyTokType.CARET_EQ, "^=", startLine, col = startCol) }
            else PyToken(PyTokType.CARET, "^", startLine, col = startCol)
            '%' -> if (next == '=') { pos++; PyToken(PyTokType.PERCENT_EQ, "%=", startLine, col = startCol) }
            else PyToken(PyTokType.PERCENT, "%", startLine, col = startCol)
            '+' -> if (next == '=') { pos++; PyToken(PyTokType.PLUS_EQ, "+=", startLine, col = startCol) }
            else PyToken(PyTokType.PLUS, "+", startLine, col = startCol)
            '-' -> if (next == '=') { pos++; PyToken(PyTokType.MINUS_EQ, "-=", startLine, col = startCol) }
            else PyToken(PyTokType.MINUS, "-", startLine, col = startCol)
            '*' -> when {
                next == '*' && next2 == '=' -> { pos += 2; PyToken(PyTokType.DSTAR_EQ, "**=", startLine, col = startCol) }
                next == '*' -> { pos++; PyToken(PyTokType.DSTAR, "**", startLine, col = startCol) }
                next == '=' -> { pos++; PyToken(PyTokType.STAR_EQ, "*=", startLine, col = startCol) }
                else -> PyToken(PyTokType.STAR, "*", startLine, col = startCol)
            }
            '/' -> when {
                next == '/' && next2 == '=' -> { pos += 2; PyToken(PyTokType.DSLASH_EQ, "//=", startLine, col = startCol) }
                next == '/' -> { pos++; PyToken(PyTokType.DSLASH, "//", startLine, col = startCol) }
                next == '=' -> { pos++; PyToken(PyTokType.SLASH_EQ, "/=", startLine, col = startCol) }
                else -> PyToken(PyTokType.SLASH, "/", startLine, col = startCol)
            }
            '=' -> if (next == '=') { pos++; PyToken(PyTokType.EQEQ, "==", startLine, col = startCol) }
            else PyToken(PyTokType.EQ, "=", startLine, col = startCol)
            '!' -> if (next == '=') { pos++; PyToken(PyTokType.NEQ, "!=", startLine, col = startCol) }
            else throw ScriptError("Invalid symbol '!' (kya '!=' ya 'not' chahiye?)", startLine, startCol, "SyntaxError")
            '<' -> when {
                next == '<' && next2 == '=' -> { pos += 2; PyToken(PyTokType.LSHIFT_EQ, "<<=", startLine, col = startCol) }
                next == '<' -> { pos++; PyToken(PyTokType.LSHIFT, "<<", startLine, col = startCol) }
                next == '=' -> { pos++; PyToken(PyTokType.LTE, "<=", startLine, col = startCol) }
                else -> PyToken(PyTokType.LT, "<", startLine, col = startCol)
            }
            '>' -> when {
                next == '>' && next2 == '=' -> { pos += 2; PyToken(PyTokType.RSHIFT_EQ, ">>=", startLine, col = startCol) }
                next == '>' -> { pos++; PyToken(PyTokType.RSHIFT, ">>", startLine, col = startCol) }
                next == '=' -> { pos++; PyToken(PyTokType.GTE, ">=", startLine, col = startCol) }
                else -> PyToken(PyTokType.GT, ">", startLine, col = startCol)
            }
            else -> throw ScriptError("Unknown symbol '$c'", startLine, startCol, "SyntaxError")
        }
    }
}

internal class PyParser(private val tokens: List<PyToken>) {
    private var pos = 0

    private fun peek(offset: Int = 0): PyToken =
        tokens.getOrElse(pos + offset) { tokens.last() }

    private fun match(type: PyTokType): Boolean {
        if (peek().type == type) {
            pos++
            return true
        }
        return false
    }

    private fun expect(type: PyTokType, msg: String): PyToken {
        val t = peek()
        if (t.type != type) throw ScriptError(msg, t.line, t.col, "SyntaxError")
        pos++
        return t
    }

    fun parseProgram(): List<PyStmt> {
        val stmts = ArrayList<PyStmt>()
        while (peek().type != PyTokType.EOF) {
            while (match(PyTokType.NEWLINE) || match(PyTokType.SEMICOLON)) { /* skip */ }
            if (peek().type == PyTokType.EOF) break
            stmts.add(parseStmt())
        }
        return stmts
    }

    fun parseSingleExpr(): PyExpr {
        while (match(PyTokType.NEWLINE)) { /* skip */ }
        val expr = parseExprOrTuple()
        while (match(PyTokType.NEWLINE)) { /* skip */ }
        if (peek().type != PyTokType.EOF) {
            val t = peek()
            throw ScriptError("Unexpected token '${t.lexeme}'", t.line, t.col, "SyntaxError")
        }
        return expr
    }

    private fun parseBlock(): List<PyStmt> {
        if (match(PyTokType.NEWLINE)) {
            while (match(PyTokType.NEWLINE)) { /* skip */ }
            expect(PyTokType.INDENT, "':' ke baad agli line par 4 spaces ka indent chahiye")
            val body = ArrayList<PyStmt>()
            while (peek().type != PyTokType.DEDENT && peek().type != PyTokType.EOF) {
                while (match(PyTokType.NEWLINE) || match(PyTokType.SEMICOLON)) { /* skip */ }
                if (peek().type == PyTokType.DEDENT || peek().type == PyTokType.EOF) break
                body.add(parseStmt())
            }
            match(PyTokType.DEDENT)
            return body
        }
        val body = ArrayList<PyStmt>()
        body.add(parseSimpleStmt(consumeNewline = false))
        while (match(PyTokType.SEMICOLON)) {
            if (peek().type == PyTokType.NEWLINE || peek().type == PyTokType.EOF || peek().type == PyTokType.DEDENT) break
            body.add(parseSimpleStmt(consumeNewline = false))
        }
        while (match(PyTokType.NEWLINE)) { /* skip */ }
        return body
    }

    private fun parseStmt(): PyStmt = when (peek().type) {
        PyTokType.IF -> parseIfStmt()
        PyTokType.FOR -> parseForStmt()
        PyTokType.WHILE -> parseWhileStmt()
        PyTokType.DEF -> parseDefStmt()
        PyTokType.TRY -> parseTryStmt()
        else -> parseSimpleStmt(consumeNewline = true)
    }

    private fun isAssignOp(type: PyTokType): Boolean = type in setOf(
        PyTokType.EQ, PyTokType.PLUS_EQ, PyTokType.MINUS_EQ, PyTokType.STAR_EQ,
        PyTokType.SLASH_EQ, PyTokType.PERCENT_EQ, PyTokType.DSLASH_EQ, PyTokType.DSTAR_EQ,
        PyTokType.AMP_EQ, PyTokType.PIPE_EQ, PyTokType.CARET_EQ, PyTokType.LSHIFT_EQ, PyTokType.RSHIFT_EQ
    )

    private fun parseSimpleStmt(consumeNewline: Boolean = true): PyStmt {
        val tok = peek()
        val stmt = when (tok.type) {
            PyTokType.RETURN -> {
                pos++
                val v = if (isStmtTerminator(peek().type)) null else parseExprOrTuple(allowStar = true)
                PyStmt.ReturnStmt(v, tok.line)
            }
            PyTokType.RAISE -> {
                pos++
                val v = if (isStmtTerminator(peek().type)) null else parseExpr()
                PyStmt.RaiseStmt(v, tok.line)
            }
            PyTokType.ASSERT -> {
                pos++
                val cond = parseExpr()
                val msg = if (match(PyTokType.COMMA)) parseExpr() else null
                PyStmt.AssertStmt(cond, msg, tok.line)
            }
            PyTokType.DEL -> {
                pos++
                val targets = ArrayList<PyTarget>()
                val first = parseExprOrTuple()
                if (first is PyExpr.TupleLit) {
                    first.elements.forEach { el ->
                        if (el !is SeqElem.Item) throw ScriptError("del me '*' allowed nahi hai", tok.line, tok.col, "SyntaxError")
                        targets.add(exprToTarget(el.expr, tok.line, tok.col, allowTuple = true, allowSlice = true))
                    }
                } else {
                    targets.add(exprToTarget(first, tok.line, tok.col, allowTuple = true, allowSlice = true))
                }
                PyStmt.DelStmt(targets, tok.line)
            }
            PyTokType.GLOBAL -> {
                pos++
                val names = mutableListOf(expect(PyTokType.IDENT, "global ke baad variable naam chahiye").lexeme)
                while (match(PyTokType.COMMA)) {
                    names.add(expect(PyTokType.IDENT, "Variable naam chahiye").lexeme)
                }
                PyStmt.GlobalStmt(names, tok.line)
            }
            PyTokType.NONLOCAL -> {
                pos++
                val names = mutableListOf(expect(PyTokType.IDENT, "nonlocal ke baad variable naam chahiye").lexeme)
                while (match(PyTokType.COMMA)) {
                    names.add(expect(PyTokType.IDENT, "Variable naam chahiye").lexeme)
                }
                PyStmt.NonlocalStmt(names, tok.line)
            }
            PyTokType.BREAK -> { pos++; PyStmt.BreakStmt(tok.line) }
            PyTokType.CONTINUE -> { pos++; PyStmt.ContinueStmt(tok.line) }
            PyTokType.PASS -> { pos++; PyStmt.PassStmt(tok.line) }
            else -> {
                val firstExpr = parseStarTargetListExpr()
                val opTok = peek()
                if (isAssignOp(opTok.type)) {
                    if (opTok.type == PyTokType.EQ) {
                        val targets = ArrayList<PyTarget>()
                        targets.add(exprToTarget(firstExpr, tok.line, tok.col, allowTuple = true, allowSlice = true))
                        pos++ // consume '='
                        var rhsExpr = parseStarTargetListExpr()
                        while (peek().type == PyTokType.EQ) {
                            val nextEq = peek()
                            targets.add(exprToTarget(rhsExpr, nextEq.line, nextEq.col, allowTuple = true, allowSlice = true))
                            pos++
                            rhsExpr = parseStarTargetListExpr()
                        }
                        if (isAssignOp(peek().type)) {
                            throw ScriptError("Chained augmented assignment allowed nahi hai", peek().line, peek().col, "SyntaxError")
                        }
                        PyStmt.Assign(targets, "=", stripTopLevelStarCheck(rhsExpr, opTok.line, opTok.col), opTok.line)
                    } else {
                        val singleTarget = exprToTarget(firstExpr, opTok.line, opTok.col, allowTuple = false, allowSlice = false)
                        if (singleTarget !is PyTarget.Var && singleTarget !is PyTarget.Index) {
                            throw ScriptError("Augmented assignment sirf variable ya index par chalta hai", opTok.line, opTok.col, "SyntaxError")
                        }
                        pos++
                        val rhs = parseExprOrTuple()
                        PyStmt.Assign(listOf(singleTarget), opTok.lexeme, rhs, opTok.line)
                    }
                } else {
                    when (opTok.type) {
                        PyTokType.INDENT -> throw ScriptError(
                            "Yahan unexpected indentation hai — is line ke aage extra spaces hataayein",
                            opTok.line,
                            opTok.col,
                            "IndentationError"
                        )
                        PyTokType.ELIF -> throw ScriptError("'elif' ko matching 'if' ke barabar indent par likhein", tok.line, tok.col, "SyntaxError")
                        PyTokType.ELSE -> throw ScriptError("'else' ko matching 'if'/'for'/'while'/'try' ke barabar indent par likhein", tok.line, tok.col, "SyntaxError")
                        PyTokType.EXCEPT, PyTokType.FINALLY -> throw ScriptError(
                            "'${opTok.lexeme}' ke liye matching 'try' block nahi mila",
                            opTok.line,
                            opTok.col,
                            "SyntaxError"
                        )
                        else -> PyStmt.ExprStmt(stripTopLevelStarCheck(firstExpr, tok.line, tok.col), tok.line)
                    }
                }
            }
        }
        if (consumeNewline) {
            while (match(PyTokType.NEWLINE) || match(PyTokType.SEMICOLON)) { /* skip */ }
        }
        return stmt
    }

    private fun isStmtTerminator(type: PyTokType): Boolean =
        type == PyTokType.NEWLINE || type == PyTokType.SEMICOLON || type == PyTokType.EOF || type == PyTokType.DEDENT

    private fun stripTopLevelStarCheck(expr: PyExpr, line: Int, col: Int): PyExpr {
        if (expr is PyExpr.TupleLit && expr.elements.any { it is SeqElem.Star }) {
            throw ScriptError("Starred expression '*x' sirf assignment ya literal/call ke andar use hota hai", line, col, "SyntaxError")
        }
        return expr
    }

    private fun parseStarTargetListExpr(): PyExpr = parseExprOrTuple(allowStar = true)

    private fun exprToTarget(
        expr: PyExpr,
        line: Int,
        col: Int,
        allowTuple: Boolean,
        allowSlice: Boolean
    ): PyTarget = when (expr) {
        is PyExpr.Var -> PyTarget.Var(expr.name)
        is PyExpr.Index -> PyTarget.Index(expr.obj, expr.index)
        is PyExpr.Slice -> {
            if (!allowSlice) throw ScriptError("Slice assignment is operator ke saath allowed nahi hai", line, col, "SyntaxError")
            PyTarget.Slice(expr.obj, expr.start, expr.stop, expr.step)
        }
        is PyExpr.TupleLit -> {
            if (!allowTuple) throw ScriptError("Tuple target yahan allowed nahi hai", line, col, "SyntaxError")
            seqElemsToTupleTarget(expr.elements, line, col)
        }
        is PyExpr.ListLit -> {
            if (!allowTuple) throw ScriptError("List target yahan allowed nahi hai", line, col, "SyntaxError")
            seqElemsToTupleTarget(expr.elements, line, col)
        }
        else -> throw ScriptError("Sirf variable, tuple/list unpack, ya index ko assign/delete kar sakte hain", line, col, "SyntaxError")
    }

    private fun seqElemsToTupleTarget(elems: List<SeqElem>, line: Int, col: Int): PyTarget.TupleTarget {
        val list = ArrayList<PyTarget>(elems.size)
        var starIdx = -1
        elems.forEachIndexed { idx, el ->
            when (el) {
                is SeqElem.Item -> list.add(exprToTarget(el.expr, line, col, allowTuple = true, allowSlice = false))
                is SeqElem.Star -> {
                    if (starIdx >= 0) throw ScriptError("Ek unpacking me ek se zyada '*' target allowed nahi hai", line, col, "SyntaxError")
                    starIdx = idx
                    list.add(exprToTarget(el.expr, line, col, allowTuple = false, allowSlice = false))
                }
            }
        }
        return PyTarget.TupleTarget(list, starIdx)
    }

    private fun parseIfStmt(): PyStmt {
        val line = expect(PyTokType.IF, "'if' expected").line
        val branches = ArrayList<Pair<PyExpr, List<PyStmt>>>()
        val cond = parseExpr()
        expect(PyTokType.COLON, "if condition ke baad ':' chahiye")
        branches.add(cond to parseBlock())
        while (peek().type == PyTokType.ELIF) {
            pos++
            val ec = parseExpr()
            expect(PyTokType.COLON, "elif condition ke baad ':' chahiye")
            branches.add(ec to parseBlock())
        }
        val elseBody = if (match(PyTokType.ELSE)) {
            expect(PyTokType.COLON, "else ke baad ':' chahiye")
            parseBlock()
        } else emptyList()
        return PyStmt.IfStmt(branches, elseBody, line)
    }

    private fun parseForStmt(): PyStmt {
        val line = expect(PyTokType.FOR, "'for' expected").line
        val target = parseForTarget()
        expect(PyTokType.IN, "for loop mein 'in' chahiye")
        val iterable = parseExprOrTuple()
        expect(PyTokType.COLON, "for line ke end mein ':' chahiye")
        val body = parseBlock()
        val elseBody = if (match(PyTokType.ELSE)) {
            expect(PyTokType.COLON, "else ke baad ':' chahiye")
            parseBlock()
        } else emptyList()
        return PyStmt.ForStmt(target, iterable, body, line, elseBody)
    }

    private fun parseWhileStmt(): PyStmt {
        val line = expect(PyTokType.WHILE, "'while' expected").line
        val cond = parseExpr()
        expect(PyTokType.COLON, "while condition ke baad ':' chahiye")
        val body = parseBlock()
        val elseBody = if (match(PyTokType.ELSE)) {
            expect(PyTokType.COLON, "else ke baad ':' chahiye")
            parseBlock()
        } else emptyList()
        return PyStmt.WhileStmt(cond, body, line, elseBody)
    }

    private fun parseTryStmt(): PyStmt {
        val line = expect(PyTokType.TRY, "'try' expected").line
        expect(PyTokType.COLON, "try ke baad ':' chahiye")
        val tryBody = parseBlock()
        val handlers = ArrayList<ExceptHandler>()
        var seenBareExcept = false
        while (peek().type == PyTokType.EXCEPT) {
            val eTok = peek()
            val eLine = eTok.line
            if (seenBareExcept) {
                throw ScriptError("Default 'except:' sabse aakhri 'except' hona chahiye", eLine, eTok.col, "SyntaxError")
            }
            pos++
            val types = ArrayList<String>()
            var alias: String? = null
            if (peek().type != PyTokType.COLON) {
                if (match(PyTokType.LPAREN)) {
                    if (peek().type != PyTokType.RPAREN) {
                        do {
                            types.add(expect(PyTokType.IDENT, "Exception type naam chahiye").lexeme)
                        } while (match(PyTokType.COMMA) && peek().type != PyTokType.RPAREN)
                    }
                    expect(PyTokType.RPAREN, "')' band nahi hua")
                } else {
                    types.add(expect(PyTokType.IDENT, "Exception type naam chahiye").lexeme)
                }
                if (match(PyTokType.AS)) {
                    alias = expect(PyTokType.IDENT, "'as' ke baad variable naam chahiye").lexeme
                }
            } else {
                seenBareExcept = true
            }
            expect(PyTokType.COLON, "except ke baad ':' chahiye")
            handlers.add(ExceptHandler(types, alias, parseBlock(), eLine))
        }
        val elseBody = if (handlers.isNotEmpty() && match(PyTokType.ELSE)) {
            expect(PyTokType.COLON, "else ke baad ':' chahiye")
            parseBlock()
        } else emptyList()
        val finallyBody = if (match(PyTokType.FINALLY)) {
            expect(PyTokType.COLON, "finally ke baad ':' chahiye")
            parseBlock()
        } else emptyList()
        if (handlers.isEmpty() && finallyBody.isEmpty()) {
            throw ScriptError("'try' ke baad kam se kam 'except' ya 'finally' chahiye", line, 1, "SyntaxError")
        }
        return PyStmt.TryStmt(tryBody, handlers, elseBody, finallyBody, line)
    }

    private fun parseDefStmt(): PyStmt {
        val line = expect(PyTokType.DEF, "'def' expected").line
        val name = expect(PyTokType.IDENT, "Function ka naam chahiye").lexeme
        expect(PyTokType.LPAREN, "def $name ke baad '(' chahiye")
        val params = parseParamList(PyTokType.RPAREN)
        expect(PyTokType.RPAREN, "def parameters ke baad ')' chahiye")
        expect(PyTokType.COLON, "def line ke end mein ':' chahiye")
        return PyStmt.DefStmt(name, params, parseBlock(), line)
    }

    private fun parseParamList(stopTok: PyTokType): List<PyParam> {
        val params = ArrayList<PyParam>()
        val seenNames = HashSet<String>()
        if (peek().type == stopTok) return params
        var seenDefault = false
        var kwOnlyMode = false
        var bareStarPendingNamedArg = false
        var seenKwArg = false
        do {
            if (peek().type == stopTok) break
            val t = peek()
            if (seenKwArg) {
                throw ScriptError("'**kwargs' sabse aakhri parameter hona chahiye", t.line, t.col, "SyntaxError")
            }
            when (t.type) {
                PyTokType.DSTAR -> {
                    if (bareStarPendingNamedArg) {
                        throw ScriptError("Bare '*' ke baad kam se kam ek keyword-only parameter chahiye", t.line, t.col, "SyntaxError")
                    }
                    pos++
                    val pTok = expect(PyTokType.IDENT, "** ke baad parameter naam chahiye")
                    if (!seenNames.add(pTok.lexeme)) {
                        throw ScriptError("Duplicate parameter '${pTok.lexeme}'", pTok.line, pTok.col, "SyntaxError")
                    }
                    params.add(PyParam(pTok.lexeme, defaultExpr = null, isVarArg = false, isKwArg = true))
                    seenKwArg = true
                }
                PyTokType.STAR -> {
                    if (kwOnlyMode) {
                        throw ScriptError("Sirf ek '*' / '*args' parameter allowed hai", t.line, t.col, "SyntaxError")
                    }
                    pos++
                    kwOnlyMode = true
                    if (peek().type == PyTokType.IDENT) {
                        val pTok = peek(); pos++
                        if (!seenNames.add(pTok.lexeme)) {
                            throw ScriptError("Duplicate parameter '${pTok.lexeme}'", pTok.line, pTok.col, "SyntaxError")
                        }
                        params.add(PyParam(pTok.lexeme, defaultExpr = null, isVarArg = true, isKwArg = false))
                    } else {
                        bareStarPendingNamedArg = true
                    }
                }
                else -> {
                    val pTok = expect(PyTokType.IDENT, "Parameter naam chahiye")
                    if (!seenNames.add(pTok.lexeme)) {
                        throw ScriptError("Duplicate parameter '${pTok.lexeme}'", pTok.line, pTok.col, "SyntaxError")
                    }
                    val defaultExpr = if (match(PyTokType.EQ)) parseExpr() else null
                    if (kwOnlyMode) {
                        bareStarPendingNamedArg = false
                    } else {
                        if (defaultExpr != null) {
                            seenDefault = true
                        } else if (seenDefault) {
                            throw ScriptError(
                                "Non-default parameter '${pTok.lexeme}' default parameter ke baad nahi aa sakta",
                                pTok.line,
                                pTok.col,
                                "SyntaxError"
                            )
                        }
                    }
                    params.add(PyParam(pTok.lexeme, defaultExpr = defaultExpr, isKwOnly = kwOnlyMode))
                }
            }
        } while (match(PyTokType.COMMA))
        if (bareStarPendingNamedArg) {
            val t = peek()
            throw ScriptError("Bare '*' ke baad kam se kam ek keyword-only parameter chahiye", t.line, t.col, "SyntaxError")
        }
        return params
    }

    private sealed class ParsedTargetItem {
        data class Normal(val target: PyTarget, val line: Int, val col: Int) : ParsedTargetItem()
        data class Starred(val inner: PyTarget, val line: Int, val col: Int) : ParsedTargetItem()
    }

    private fun parseForTarget(): PyTarget {
        val first = parseSingleForTargetItem()
        if (peek().type != PyTokType.COMMA) {
            return when (first) {
                is ParsedTargetItem.Normal -> first.target
                is ParsedTargetItem.Starred -> throw ScriptError(
                    "Starred target '*...' ke liye comma ya brackets (jaise 'for *a, b in ...') chahiye",
                    first.line,
                    first.col,
                    "SyntaxError"
                )
            }
        }
        val items = mutableListOf(first)
        while (match(PyTokType.COMMA)) {
            if (peek().type == PyTokType.IN) break
            items.add(parseSingleForTargetItem())
        }
        return buildTupleTargetFromItems(items)
    }

    private fun buildTupleTargetFromItems(items: List<ParsedTargetItem>): PyTarget.TupleTarget {
        val targets = ArrayList<PyTarget>(items.size)
        var starIdx = -1
        items.forEachIndexed { idx, item ->
            when (item) {
                is ParsedTargetItem.Normal -> targets.add(item.target)
                is ParsedTargetItem.Starred -> {
                    if (starIdx >= 0) {
                        throw ScriptError("Ek unpacking me sirf ek '*' target ho sakta hai", item.line, item.col, "SyntaxError")
                    }
                    starIdx = idx
                    targets.add(item.inner)
                }
            }
        }
        return PyTarget.TupleTarget(targets, starIdx)
    }

    private fun parseSingleForTargetItem(): ParsedTargetItem {
        val tok = peek()
        if (match(PyTokType.STAR)) {
            val inner = parseSingleForTargetItem()
            if (inner is ParsedTargetItem.Starred) {
                throw ScriptError("Double '* *' unpacking allowed nahi hai", tok.line, tok.col, "SyntaxError")
            }
            return ParsedTargetItem.Starred((inner as ParsedTargetItem.Normal).target, tok.line, tok.col)
        }
        if (match(PyTokType.LPAREN) || match(PyTokType.LBRACKET)) {
            val isBracket = tokens[pos - 1].type == PyTokType.LBRACKET
            val closeTok = if (isBracket) PyTokType.RBRACKET else PyTokType.RPAREN
            val items = ArrayList<ParsedTargetItem>()
            var hasComma = false
            if (peek().type != closeTok) {
                do {
                    if (peek().type == closeTok) break
                    items.add(parseSingleForTargetItem())
                    if (peek().type == PyTokType.COMMA) {
                        hasComma = true
                    }
                } while (match(PyTokType.COMMA))
            }
            expect(closeTok, if (isBracket) "']' band nahi hua" else "')' band nahi hua")
            if (items.size == 1 && !hasComma && !isBracket) {
                return when (val single = items[0]) {
                    is ParsedTargetItem.Normal -> single
                    is ParsedTargetItem.Starred -> throw ScriptError(
                        "Starred target '*...' ke liye comma ya list chahiye",
                        single.line,
                        single.col,
                        "SyntaxError"
                    )
                }
            }
            return ParsedTargetItem.Normal(buildTupleTargetFromItems(items), tok.line, tok.col)
        }
        val nameTok = expect(PyTokType.IDENT, "Loop variable naam chahiye")
        return ParsedTargetItem.Normal(PyTarget.Var(nameTok.lexeme), nameTok.line, nameTok.col)
    }

    private fun parseExpr(): PyExpr {
        if (match(PyTokType.LAMBDA)) {
            val params = parseParamList(PyTokType.COLON)
            expect(PyTokType.COLON, "lambda ke baad ':' chahiye")
            return PyExpr.Lambda(params, parseExpr())
        }
        val first = parseOr()
        if (match(PyTokType.IF)) {
            val cond = parseOr()
            expect(PyTokType.ELSE, "Inline 'a if cond else b' mein 'else' chahiye")
            val elseExpr = parseExpr()
            return PyExpr.Ternary(cond, first, elseExpr)
        }
        return first
    }

    private fun parseExprOrTuple(allowStar: Boolean = false): PyExpr {
        val starTok = peek()
        val first = if (allowStar && match(PyTokType.STAR)) {
            SeqElem.Star(parseExpr())
        } else {
            SeqElem.Item(parseExpr())
        }
        if (!match(PyTokType.COMMA)) {
            return when (first) {
                is SeqElem.Item -> first.expr
                is SeqElem.Star -> throw ScriptError(
                    "Starred expression '*x' ke liye comma ya list/tuple chahiye",
                    starTok.line,
                    starTok.col,
                    "SyntaxError"
                )
            }
        }
        val items = mutableListOf(first)
        if (!isExprListStop(peek().type)) {
            do {
                if (isExprListStop(peek().type)) break
                val elem = if (allowStar && match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr())
                items.add(elem)
            } while (match(PyTokType.COMMA))
        }
        return PyExpr.TupleLit(items)
    }

    private fun isExprListStop(t: PyTokType): Boolean = t in setOf(
        PyTokType.NEWLINE, PyTokType.SEMICOLON, PyTokType.EOF, PyTokType.DEDENT,
        PyTokType.COLON, PyTokType.RPAREN, PyTokType.RBRACKET, PyTokType.RBRACE,
        PyTokType.EQ, PyTokType.PLUS_EQ, PyTokType.MINUS_EQ, PyTokType.STAR_EQ,
        PyTokType.SLASH_EQ, PyTokType.PERCENT_EQ, PyTokType.DSLASH_EQ, PyTokType.DSTAR_EQ,
        PyTokType.AMP_EQ, PyTokType.PIPE_EQ, PyTokType.CARET_EQ, PyTokType.LSHIFT_EQ, PyTokType.RSHIFT_EQ
    )

    private fun parseOr(): PyExpr {
        var left = parseAnd()
        while (match(PyTokType.OR)) {
            left = PyExpr.Binary(left, "or", parseAnd())
        }
        return left
    }

    private fun parseAnd(): PyExpr {
        var left = parseNot()
        while (match(PyTokType.AND)) {
            left = PyExpr.Binary(left, "and", parseNot())
        }
        return left
    }

    private fun parseNot(): PyExpr {
        if (match(PyTokType.NOT)) return PyExpr.Unary("not", parseNot())
        return parseCompare()
    }

    private fun parseCompare(): PyExpr {
        val first = parseBitOr()
        val ops = ArrayList<Pair<String, PyExpr>>()
        while (true) {
            val t = peek()
            val op = when (t.type) {
                PyTokType.EQEQ, PyTokType.NEQ, PyTokType.LT, PyTokType.LTE,
                PyTokType.GT, PyTokType.GTE, PyTokType.IN -> {
                    pos++; t.lexeme
                }
                PyTokType.IS -> {
                    if (peek(1).type == PyTokType.NOT) {
                        pos += 2; "is not"
                    } else {
                        pos++; "is"
                    }
                }
                PyTokType.NOT -> {
                    if (peek(1).type == PyTokType.IN) {
                        pos += 2; "not in"
                    } else null
                }
                else -> null
            } ?: break
            ops.add(op to parseBitOr())
        }
        return when (ops.size) {
            0 -> first
            1 -> PyExpr.Binary(first, ops[0].first, ops[0].second)
            else -> PyExpr.CompareChain(first, ops)
        }
    }

    private fun parseBitOr(): PyExpr {
        var left = parseBitXor()
        while (match(PyTokType.PIPE)) {
            left = PyExpr.Binary(left, "|", parseBitXor())
        }
        return left
    }

    private fun parseBitXor(): PyExpr {
        var left = parseBitAnd()
        while (match(PyTokType.CARET)) {
            left = PyExpr.Binary(left, "^", parseBitAnd())
        }
        return left
    }

    private fun parseBitAnd(): PyExpr {
        var left = parseShift()
        while (match(PyTokType.AMP)) {
            left = PyExpr.Binary(left, "&", parseShift())
        }
        return left
    }

    private fun parseShift(): PyExpr {
        var left = parseAdd()
        while (peek().type == PyTokType.LSHIFT || peek().type == PyTokType.RSHIFT) {
            val op = peek().lexeme; pos++
            left = PyExpr.Binary(left, op, parseAdd())
        }
        return left
    }

    private fun parseAdd(): PyExpr {
        var left = parseMul()
        while (peek().type == PyTokType.PLUS || peek().type == PyTokType.MINUS) {
            val op = peek().lexeme; pos++
            left = PyExpr.Binary(left, op, parseMul())
        }
        return left
    }

    private fun parseMul(): PyExpr {
        var left = parseUnary()
        while (peek().type == PyTokType.STAR || peek().type == PyTokType.SLASH ||
            peek().type == PyTokType.DSLASH || peek().type == PyTokType.PERCENT
        ) {
            val op = peek().lexeme; pos++
            left = PyExpr.Binary(left, op, parseUnary())
        }
        return left
    }

    private fun parseUnary(): PyExpr {
        if (peek().type == PyTokType.MINUS || peek().type == PyTokType.PLUS || peek().type == PyTokType.TILDE) {
            val op = peek().lexeme; pos++
            return PyExpr.Unary(op, parseUnary())
        }
        return parsePower()
    }

    private fun parsePower(): PyExpr {
        val base = parsePostfix()
        if (match(PyTokType.DSTAR)) {
            return PyExpr.Binary(base, "**", parseUnary())
        }
        return base
    }

    private fun parsePostfix(): PyExpr {
        var expr = parsePrimary()
        while (true) {
            when (peek().type) {
                PyTokType.DOT -> {
                    pos++
                    val name = expect(PyTokType.IDENT, "'.' ke baad method naam chahiye").lexeme
                    expr = PyExpr.Attr(expr, name)
                }
                PyTokType.LPAREN -> {
                    pos++
                    val args = parseCallArgs()
                    expect(PyTokType.RPAREN, "')' band nahi hua")
                    expr = PyExpr.Call(expr, args)
                }
                PyTokType.LBRACKET -> {
                    pos++
                    if (peek().type == PyTokType.COLON) {
                        pos++
                        val stop = if (peek().type != PyTokType.COLON && peek().type != PyTokType.RBRACKET) parseExpr() else null
                        val step = if (match(PyTokType.COLON) && peek().type != PyTokType.RBRACKET) parseExpr() else null
                        expect(PyTokType.RBRACKET, "']' band nahi hua")
                        expr = PyExpr.Slice(expr, null, stop, step)
                    } else {
                        val first = parseExpr()
                        if (match(PyTokType.COLON)) {
                            val stop = if (peek().type != PyTokType.COLON && peek().type != PyTokType.RBRACKET) parseExpr() else null
                            val step = if (match(PyTokType.COLON) && peek().type != PyTokType.RBRACKET) parseExpr() else null
                            expect(PyTokType.RBRACKET, "']' band nahi hua")
                            expr = PyExpr.Slice(expr, first, stop, step)
                        } else {
                            expect(PyTokType.RBRACKET, "']' band nahi hua")
                            expr = PyExpr.Index(expr, first)
                        }
                    }
                }
                else -> break
            }
        }
        return expr
    }

    private fun parseCallArgs(): List<PyCallArg> {
        val args = ArrayList<PyCallArg>()
        if (peek().type == PyTokType.RPAREN) return args
        var seenKw = false
        var seenDoubleStar = false
        var firstArg = true
        do {
            if (peek().type == PyTokType.RPAREN) break
            val t = peek()
            when {
                t.type == PyTokType.DSTAR -> {
                    seenDoubleStar = true
                    pos++
                    args.add(PyCallArg.DoubleStar(parseExpr()))
                }
                t.type == PyTokType.STAR -> {
                    if (seenDoubleStar) {
                        throw ScriptError("Positional '*args' '**kwargs' ke baad nahi aa sakta", t.line, t.col, "SyntaxError")
                    }
                    pos++
                    args.add(PyCallArg.Star(parseExpr()))
                }
                t.type == PyTokType.IDENT && peek(1).type == PyTokType.EQ -> {
                    seenKw = true
                    val kName = t.lexeme
                    pos += 2
                    args.add(PyCallArg.Keyword(kName, parseExpr()))
                }
                else -> {
                    if (seenKw || seenDoubleStar) {
                        throw ScriptError("Positional argument keyword argument ke baad nahi aa sakta", t.line, t.col, "SyntaxError")
                    }
                    val firstExpr = parseExpr()
                    // Support generator expressions directly inside calls: sum(x * 2 for x in nums)
                    if (firstArg && peek().type == PyTokType.FOR) {
                        val clauses = parseCompClauses(PyTokType.RPAREN)
                        if (peek().type == PyTokType.COMMA) {
                            throw ScriptError("Generator expression par parenthesized (...) lagayein", peek().line, peek().col, "SyntaxError")
                        }
                        args.add(PyCallArg.Positional(PyExpr.ListComp(firstExpr, clauses)))
                        break
                    }
                    args.add(PyCallArg.Positional(firstExpr))
                }
            }
            firstArg = false
        } while (match(PyTokType.COMMA))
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
        val first = peek()
        pos++
        if (peek().type != PyTokType.STRING && peek().type != PyTokType.FSTRING) {
            return if (first.type == PyTokType.STRING) PyExpr.StrLit(first.lexeme)
            else parseFString(first.lexeme, first.line)
        }
        val chunks = mutableListOf(first)
        while (peek().type == PyTokType.STRING || peek().type == PyTokType.FSTRING) {
            chunks.add(peek())
            pos++
        }
        if (chunks.all { it.type == PyTokType.STRING }) {
            return PyExpr.StrLit(chunks.joinToString("") { it.lexeme })
        }
        val mergedParts = ArrayList<FStrPart>()
        for (c in chunks) {
            if (c.type == PyTokType.STRING) {
                if (c.lexeme.isNotEmpty()) mergedParts.add(FStrPart.Text(c.lexeme))
            } else {
                mergedParts.addAll(parseFString(c.lexeme, c.line).parts)
            }
        }
        return PyExpr.FStrLit(mergedParts)
    }

    private fun parseParenOrTupleOrGen(): PyExpr {
        expect(PyTokType.LPAREN, "'(' expected")
        if (match(PyTokType.RPAREN)) return PyExpr.TupleLit(emptyList())
        val first = if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr())
        if (first is SeqElem.Item && peek().type == PyTokType.FOR) {
            val clauses = parseCompClauses(PyTokType.RPAREN)
            expect(PyTokType.RPAREN, "')' band nahi hua")
            return PyExpr.ListComp(first.expr, clauses)
        }
        if (match(PyTokType.COMMA)) {
            val items = mutableListOf(first)
            if (peek().type != PyTokType.RPAREN) {
                do {
                    if (peek().type == PyTokType.RPAREN) break
                    items.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
                } while (match(PyTokType.COMMA))
            }
            expect(PyTokType.RPAREN, "')' band nahi hua")
            return PyExpr.TupleLit(items)
        }
        expect(PyTokType.RPAREN, "')' band nahi hua")
        return when (first) {
            is SeqElem.Item -> first.expr
            is SeqElem.Star -> throw ScriptError("'*x' ke baad ',' chahiye tuple me", peek().line, peek().col, "SyntaxError")
        }
    }

    private fun parseCompClauses(stopTok: PyTokType): List<CompClause> {
        val clauses = ArrayList<CompClause>()
        while (match(PyTokType.FOR)) {
            val target = parseForTarget()
            expect(PyTokType.IN, "Comprehension mein 'in' chahiye")
            val iter = parseOr()
            val filters = ArrayList<PyExpr>()
            while (match(PyTokType.IF)) {
                filters.add(parseOr())
            }
            clauses.add(CompClause(target, iter, filters))
        }
        if (clauses.isEmpty()) {
            throw ScriptError("Comprehension mein 'for' chahiye", peek().line, peek().col, "SyntaxError")
        }
        return clauses
    }

    private fun parseListOrComp(): PyExpr {
        expect(PyTokType.LBRACKET, "'[' expected")
        if (match(PyTokType.RBRACKET)) return PyExpr.ListLit(emptyList())
        val first = if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr())
        if (first is SeqElem.Item && peek().type == PyTokType.FOR) {
            val clauses = parseCompClauses(PyTokType.RBRACKET)
            expect(PyTokType.RBRACKET, "']' band nahi hua")
            return PyExpr.ListComp(first.expr, clauses)
        }
        val items = mutableListOf(first)
        while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACKET) {
            items.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
        }
        expect(PyTokType.RBRACKET, "']' band nahi hua")
        return PyExpr.ListLit(items)
    }

    private fun parseDictOrSetOrComp(): PyExpr {
        expect(PyTokType.LBRACE, "'{' expected")
        if (match(PyTokType.RBRACE)) return PyExpr.DictLit(emptyList())

        // Dict unpacking literal `{**d1, ...}`
        if (match(PyTokType.DSTAR)) {
            val entries = mutableListOf<DictElem>(DictElem.Unpack(parseExpr()))
            while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACE) {
                if (match(PyTokType.DSTAR)) {
                    entries.add(DictElem.Unpack(parseExpr()))
                } else {
                    val k = parseExpr()
                    expect(PyTokType.COLON, "Dict mein key ke baad ':' chahiye")
                    entries.add(DictElem.Entry(k, parseExpr()))
                }
            }
            expect(PyTokType.RBRACE, "'}' band nahi hua")
            return PyExpr.DictLit(entries)
        }

        val firstStarred = match(PyTokType.STAR)
        val first = parseExpr()

        // Set literal starting with `*s`
        if (firstStarred) {
            val elems = mutableListOf<SeqElem>(SeqElem.Star(first))
            while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACE) {
                elems.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
            }
            expect(PyTokType.RBRACE, "'}' band nahi hua")
            return PyExpr.SetLit(elems)
        }

        // Dict or DictComp
        if (match(PyTokType.COLON)) {
            val firstVal = parseExpr()
            if (peek().type == PyTokType.FOR) {
                val clauses = parseCompClauses(PyTokType.RBRACE)
                expect(PyTokType.RBRACE, "'}' band nahi hua")
                return PyExpr.DictComp(first, firstVal, clauses)
            }
            val entries = mutableListOf<DictElem>(DictElem.Entry(first, firstVal))
            while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACE) {
                if (match(PyTokType.DSTAR)) {
                    entries.add(DictElem.Unpack(parseExpr()))
                } else {
                    val k = parseExpr()
                    expect(PyTokType.COLON, "Dict mein key ke baad ':' chahiye")
                    entries.add(DictElem.Entry(k, parseExpr()))
                }
            }
            expect(PyTokType.RBRACE, "'}' band nahi hua")
            return PyExpr.DictLit(entries)
        }

        // Set Comprehension `{expr for x in ...}`
        if (peek().type == PyTokType.FOR) {
            val clauses = parseCompClauses(PyTokType.RBRACE)
            expect(PyTokType.RBRACE, "'}' band nahi hua")
            return PyExpr.SetComp(first, clauses)
        }

        // Set Literal `{a, b, c}`
        val setElems = mutableListOf<SeqElem>(SeqElem.Item(first))
        while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACE) {
            setElems.add(if (match(PyTokType.STAR)) SeqElem.Star(parseExpr()) else SeqElem.Item(parseExpr()))
        }
        expect(PyTokType.RBRACE, "'}' band nahi hua")
        return PyExpr.SetLit(setElems)
    }

    private fun parseFString(raw: String, startLine: Int): PyExpr.FStrLit {
        val parts = ArrayList<FStrPart>()
        val buf = StringBuilder()
        var i = 0
        var curLine = startLine
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\n') {
                buf.append('\n')
                curLine++
                i++
                continue
            }
            if (c == '{') {
                if (i + 1 < raw.length && raw[i + 1] == '{') {
                    buf.append('{'); i += 2; continue
                }
                if (buf.isNotEmpty()) {
                    parts.add(FStrPart.Text(buf.toString()))
                    buf.setLength(0)
                }
                val exprLine = curLine
                val start = i + 1
                data class ParseFStackFrame(
                    var inFormatSpec: Boolean = false,
                    var bracketDepth: Int = 0,
                    var dictBraceDepth: Int = 0
                )
                val fStack = ArrayDeque<ParseFStackFrame>().apply { addLast(ParseFStackFrame()) }
                var j = start
                var inQuote: Char? = null
                var inTriple = false
                var inComment = false
                while (j < raw.length && fStack.isNotEmpty()) {
                    val ch = raw[j]
                    val top = fStack.last()
                    if (top.inFormatSpec) {
                        if (ch == '\n') curLine++
                        when (ch) {
                            '{' -> fStack.addLast(ParseFStackFrame())
                            '}' -> fStack.removeLast()
                        }
                        j++
                        continue
                    }
                    if (ch == '\n') {
                        curLine++
                        inComment = false
                        j++
                        continue
                    }
                    if (inComment) { j++; continue }
                    if (inQuote != null) {
                        if (ch == '\\' && j + 1 < raw.length) {
                            if (raw[j + 1] == '\n') curLine++
                            j += 2
                        } else if (inTriple && j + 2 < raw.length && raw[j] == inQuote && raw[j + 1] == inQuote && raw[j + 2] == inQuote) {
                            inQuote = null
                            inTriple = false
                            j += 3
                        } else if (!inTriple && ch == inQuote) {
                            inQuote = null
                            j++
                        } else {
                            j++
                        }
                    } else {
                        when (ch) {
                            '#' -> { inComment = true; j++ }
                            '\'', '"' -> {
                                if (j + 2 < raw.length && raw[j + 1] == ch && raw[j + 2] == ch) {
                                    inQuote = ch; inTriple = true; j += 3
                                } else {
                                    inQuote = ch; inTriple = false; j++
                                }
                            }
                            '(', '[' -> { top.bracketDepth++; j++ }
                            ')', ']' -> { if (top.bracketDepth > 0) top.bracketDepth--; j++ }
                            '{' -> { top.dictBraceDepth++; j++ }
                            '}' -> {
                                if (top.dictBraceDepth > 0) top.dictBraceDepth--
                                else fStack.removeLast()
                                j++
                            }
                            ':' -> {
                                if (top.bracketDepth == 0 && top.dictBraceDepth == 0 &&
                                    !(j + 1 < raw.length && raw[j + 1] == '=')
                                ) {
                                    top.inFormatSpec = true
                                }
                                j++
                            }
                            else -> j++
                        }
                    }
                }
                if (fStack.isNotEmpty()) throw ScriptError("f-string mein '}' band nahi hua", exprLine, 1, "SyntaxError")
                val fullInside = raw.substring(start, j - 1)
                if (fullInside.isBlank()) throw ScriptError("f-string {} khali hai", exprLine, 1, "SyntaxError")
                val parsed = splitFStringExprSpec(fullInside, exprLine)
                val trimmedExpr = parsed.exprPart.trim()
                if (trimmedExpr.isEmpty()) throw ScriptError("f-string {} khali hai", exprLine, 1, "SyntaxError")
                if (parsed.debugPrefix != null) {
                    buf.append(parsed.debugPrefix)
                    parts.add(FStrPart.Text(buf.toString()))
                    buf.setLength(0)
                }
                val exprTokens = PyLexer(trimmedExpr, lineOffset = exprLine - 1).tokenize()
                val nestedSpecFStr = parsed.formatSpec?.let { fs ->
                    if (fs.contains('{')) parseFString(fs, exprLine) else null
                }
                parts.add(
                    FStrPart.Expr(
                        expr = PyParser(exprTokens).parseSingleExpr(),
                        conversion = parsed.conversion,
                        formatSpec = if (nestedSpecFStr == null) parsed.formatSpec else null,
                        formatSpecExpr = nestedSpecFStr,
                        line = exprLine
                    )
                )
                i = j
            } else if (c == '}') {
                if (i + 1 < raw.length && raw[i + 1] == '}') {
                    buf.append('}'); i += 2
                } else {
                    throw ScriptError("f-string me single '}' allowed nahi hai (literal ke liye '}}' likhein)", curLine, 1, "SyntaxError")
                }
            } else {
                buf.append(c); i++
            }
        }
        if (buf.isNotEmpty()) parts.add(FStrPart.Text(buf.toString()))
        return PyExpr.FStrLit(parts)
    }

    private data class FStringSplit(
        val exprPart: String,
        val debugPrefix: String?,
        val conversion: Char?,
        val formatSpec: String?
    )

    private fun splitFStringExprSpec(inside: String, line: Int): FStringSplit {
        var inQ: Char? = null
        var inTriple = false
        var depth = 0
        var debugEqIdx = -1
        var convIdx = -1
        var colonIdx = -1
        var i = 0
        while (i < inside.length) {
            val ch = inside[i]
            if (inQ != null) {
                if (ch == '\\' && i + 1 < inside.length) { i += 2; continue }
                if (inTriple && i + 2 < inside.length && ch == inQ && inside[i + 1] == inQ && inside[i + 2] == inQ) {
                    inQ = null; inTriple = false; i += 3; continue
                }
                if (!inTriple && ch == inQ) { inQ = null; i++; continue }
                i++; continue
            }
            when (ch) {
                '\'', '"' -> {
                    if (i + 2 < inside.length && inside[i + 1] == ch && inside[i + 2] == ch) {
                        inQ = ch; inTriple = true; i += 3
                    } else {
                        inQ = ch; inTriple = false; i++
                    }
                }
                '(', '[', '{' -> { depth++; i++ }
                ')', ']', '}' -> { if (depth > 0) depth--; i++ }
                '=' -> {
                    if (depth == 0 && colonIdx < 0 && convIdx < 0) {
                        val prev = inside.getOrNull(i - 1)
                        val next = inside.getOrNull(i + 1)
                        val isPartOfOp = prev in listOf('=', '!', '<', '>') || next == '='
                        if (!isPartOfOp) {
                            // Check if everything after optional whitespace is end, '!', or ':' (Python 3.8 f"{x=}")
                            var k = i + 1
                            while (k < inside.length && inside[k].isWhitespace()) k++
                            if (k >= inside.length || inside[k] == '!' || inside[k] == ':') {
                                debugEqIdx = i
                                i = k
                                continue
                            }
                        }
                    }
                    i++
                }
                '!' -> {
                    if (depth == 0 && colonIdx < 0 && i + 1 < inside.length) {
                        val next = inside[i + 1]
                        if (next != '=') {
                            convIdx = i
                            i += 2
                            continue
                        }
                    }
                    i++
                }
                ':' -> {
                    if (depth == 0 && colonIdx < 0) {
                        colonIdx = i
                        break
                    }
                    i++
                }
                else -> i++
            }
        }

        val exprEnd = when {
            debugEqIdx >= 0 -> debugEqIdx
            convIdx >= 0 && (colonIdx < 0 || convIdx < colonIdx) -> convIdx
            colonIdx >= 0 -> colonIdx
            else -> inside.length
        }
        val exprPart = inside.substring(0, exprEnd)
        val debugPrefix = if (debugEqIdx >= 0) {
            var endDbg = debugEqIdx + 1
            while (endDbg < inside.length && inside[endDbg].isWhitespace()) endDbg++
            inside.substring(0, endDbg)
        } else null

        val rawConv: Char? = if (convIdx >= 0 && (colonIdx < 0 || convIdx < colonIdx)) {
            val convChar = inside.getOrNull(convIdx + 1)
            val tail = inside.substring((convIdx + 2).coerceAtMost(inside.length), if (colonIdx >= 0) colonIdx else inside.length).trim()
            if (convChar !in listOf('s', 'r', 'a') || tail.isNotEmpty()) {
                throw ScriptError("f-string me invalid conversion '!${convChar ?: ""}' (sirf !s, !r ya !a supported hai)", line, 1, "SyntaxError")
            }
            convChar
        } else null

        val fmtSpec: String? = if (colonIdx >= 0) inside.substring(colonIdx + 1) else null
        // Python rule for f"{expr=}": if neither conversion nor format spec is given, default conversion is !r
        val effConv = rawConv ?: if (debugEqIdx >= 0 && fmtSpec == null) 'r' else null
        return FStringSplit(exprPart, debugPrefix, effConv, fmtSpec)
    }
}
