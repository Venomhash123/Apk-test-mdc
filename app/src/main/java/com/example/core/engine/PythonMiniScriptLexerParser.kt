package com.example.core.engine

class ScriptError(message: String, val line: Int = 0) : RuntimeException(
    if (line > 0) "Line $line: $message" else message
)

internal enum class PyTokType {
    IDENT, NUMBER, STRING, FSTRING,
    NEWLINE, INDENT, DEDENT, EOF,
    LPAREN, RPAREN, LBRACKET, RBRACKET, LBRACE, RBRACE,
    COMMA, COLON, DOT,
    PLUS, MINUS, STAR, SLASH, DSLASH, PERCENT, DSTAR,
    EQ, PLUS_EQ, MINUS_EQ, STAR_EQ, SLASH_EQ,
    EQEQ, NEQ, LT, LTE, GT, GTE,
    IF, ELIF, ELSE, FOR, IN, WHILE, DEF, RETURN, BREAK, CONTINUE, PASS,
    AND, OR, NOT, TRUE, FALSE, NONE
}

internal data class PyToken(
    val type: PyTokType,
    val lexeme: String,
    val line: Int,
    val numValue: Double = 0.0,
    val isInt: Boolean = false
)

internal sealed class PyStmt {
    abstract val line: Int

    data class ExprStmt(val expr: PyExpr, override val line: Int) : PyStmt()
    data class Assign(val target: PyExpr, val op: String, val value: PyExpr, override val line: Int) : PyStmt()
    data class IfStmt(
        val branches: List<Pair<PyExpr, List<PyStmt>>>,
        val elseBody: List<PyStmt>,
        override val line: Int
    ) : PyStmt()

    data class ForStmt(
        val targets: List<String>,
        val iterable: PyExpr,
        val body: List<PyStmt>,
        override val line: Int
    ) : PyStmt()

    data class WhileStmt(val cond: PyExpr, val body: List<PyStmt>, override val line: Int) : PyStmt()
    data class DefStmt(
        val name: String,
        val params: List<Pair<String, PyExpr?>>,
        val body: List<PyStmt>,
        override val line: Int
    ) : PyStmt()

    data class ReturnStmt(val value: PyExpr?, override val line: Int) : PyStmt()
    data class BreakStmt(override val line: Int) : PyStmt()
    data class ContinueStmt(override val line: Int) : PyStmt()
    data class PassStmt(override val line: Int) : PyStmt()
}

internal sealed class PyExpr {
    data class NumLit(val value: Double, val isInt: Boolean) : PyExpr()
    data class StrLit(val value: String) : PyExpr()
    data class FStrLit(val parts: List<FStrPart>) : PyExpr()
    data class BoolLit(val value: Boolean) : PyExpr()
    data object NoneLit : PyExpr()
    data class Var(val name: String) : PyExpr()
    data class ListLit(val items: List<PyExpr>) : PyExpr()
    data class DictLit(val entries: List<Pair<PyExpr, PyExpr>>) : PyExpr()
    data class ListComp(
        val expr: PyExpr,
        val targets: List<String>,
        val iterable: PyExpr,
        val filter: PyExpr?
    ) : PyExpr()

    data class DictComp(
        val keyExpr: PyExpr,
        val valExpr: PyExpr,
        val targets: List<String>,
        val iterable: PyExpr,
        val filter: PyExpr?
    ) : PyExpr()

    data class Unary(val op: String, val operand: PyExpr) : PyExpr()
    data class Binary(val left: PyExpr, val op: String, val right: PyExpr) : PyExpr()
    data class Ternary(val cond: PyExpr, val thenExpr: PyExpr, val elseExpr: PyExpr) : PyExpr()
    data class Call(val callee: PyExpr, val args: List<PyExpr>) : PyExpr()
    data class Attr(val obj: PyExpr, val name: String) : PyExpr()
    data class Index(val obj: PyExpr, val index: PyExpr) : PyExpr()
    data class Slice(val obj: PyExpr, val start: PyExpr?, val stop: PyExpr?) : PyExpr()
}

internal sealed class FStrPart {
    data class Text(val value: String) : FStrPart()
    data class Expr(val expr: PyExpr) : FStrPart()
}

private val PY_KEYWORDS = mapOf(
    "if" to PyTokType.IF,
    "elif" to PyTokType.ELIF,
    "else" to PyTokType.ELSE,
    "for" to PyTokType.FOR,
    "in" to PyTokType.IN,
    "while" to PyTokType.WHILE,
    "def" to PyTokType.DEF,
    "return" to PyTokType.RETURN,
    "break" to PyTokType.BREAK,
    "continue" to PyTokType.CONTINUE,
    "pass" to PyTokType.PASS,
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
    private var parenDepth = 0
    private val indentStack = ArrayDeque<Int>().apply { addLast(0) }
    private var atLineStart = true

    private fun isSpaceChar(ch: Char): Boolean =
        ch == ' ' || ch == '\t' || ch == '\u00A0' || ch == '\u2002' || ch == '\u2003' || ch == '\u2009' || ch == '\u3000'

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
                    pos = tmp + 1
                    if (ch == '\r' && pos < n && src[pos] == '\n') pos++
                    line++
                    continue
                }
                if (ch == '#') {
                    pos = tmp
                    skipComment()
                    continue
                }
                pos = tmp
                val top = indentStack.last()
                if (spaces > top) {
                    if (out.isEmpty() || out.last().type == PyTokType.EOF) {
                        throw ScriptError("Shuru ki line me extra $spaces space(s) hain — pehli line left edge se likhein", line)
                    }
                    indentStack.addLast(spaces)
                    out.add(PyToken(PyTokType.INDENT, "", line))
                } else if (spaces < top) {
                    while (indentStack.size > 1 && indentStack.last() > spaces) {
                        indentStack.removeLast()
                        out.add(PyToken(PyTokType.DEDENT, "", line))
                    }
                    if (indentStack.last() != spaces) {
                        throw ScriptError("Galat indentation — yahan $spaces space(s) hain, expected ${indentStack.toList().joinToString(" ya ")}", line)
                    }
                }
                atLineStart = false
            }

            val c = src[pos]
            when {
                isSpaceChar(c) -> pos++
                c == '#' -> skipComment()
                c == '\r' || c == '\n' -> {
                    pos++
                    if (c == '\r' && pos < n && src[pos] == '\n') pos++
                    if (parenDepth == 0 && (out.isEmpty() || out.last().type != PyTokType.NEWLINE)) {
                        out.add(PyToken(PyTokType.NEWLINE, "\n", line))
                    }
                    line++
                    atLineStart = true
                }
                c == '\\' && pos + 1 < n && (src[pos + 1] == '\n' || src[pos + 1] == '\r') -> {
                    pos += 2
                    if (pos < n && src[pos - 1] == '\r' && src[pos] == '\n') pos++
                    line++
                }
                (c == 'r' || c == 'R') && pos + 1 < n && (src[pos + 1] == '"' || src[pos + 1] == '\'') -> {
                    pos++
                    out.add(readString(isFString = false, isRaw = true))
                }
                (c == 'f' || c == 'F') && pos + 1 < n && (src[pos + 1] == '"' || src[pos + 1] == '\'') -> {
                    pos++
                    out.add(readString(isFString = true, isRaw = false))
                }
                c == '"' || c == '\'' -> out.add(readString(isFString = false, isRaw = false))
                c.isDigit() -> out.add(readNumber())
                c.isLetter() || c == '_' -> out.add(readIdent())
                else -> out.add(readSymbol())
            }
        }
        if (out.isNotEmpty() && out.last().type != PyTokType.NEWLINE) {
            out.add(PyToken(PyTokType.NEWLINE, "\n", line))
        }
        while (indentStack.size > 1) {
            indentStack.removeLast()
            out.add(PyToken(PyTokType.DEDENT, "", line))
        }
        out.add(PyToken(PyTokType.EOF, "", line))
        return out
    }

    private fun skipComment() {
        while (pos < n && src[pos] != '\n' && src[pos] != '\r') pos++
    }

    private fun readString(isFString: Boolean, isRaw: Boolean): PyToken {
        val quote = src[pos]
        val startLine = line
        pos++
        val sb = StringBuilder()
        var exprDepth = 0
        while (pos < n && (src[pos] != quote || exprDepth > 0)) {
            val ch = src[pos]
            if (ch == '\n' || ch == '\r') {
                throw ScriptError("String band nahi hui (quote missing)", startLine)
            }
            if (isFString) {
                if (ch == '{') {
                    if (pos + 1 < n && src[pos + 1] == '{') {
                        sb.append("{{"); pos += 2; continue
                    }
                    exprDepth++
                } else if (ch == '}') {
                    if (exprDepth > 0) exprDepth--
                }
            }
            if (!isRaw && ch == '\\' && pos + 1 < n) {
                pos++
                val esc = src[pos]
                if (isFString && exprDepth > 0) {
                    sb.append('\\').append(esc)
                } else {
                    when (esc) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        '\\' -> sb.append('\\')
                        '\'' -> sb.append('\'')
                        '"' -> sb.append('"')
                        else -> {
                            sb.append('\\').append(esc)
                        }
                    }
                }
                pos++
            } else {
                sb.append(ch)
                pos++
            }
        }
        if (pos >= n) throw ScriptError("String band nahi hui (quote missing)", startLine)
        pos++
        return PyToken(
            if (isFString) PyTokType.FSTRING else PyTokType.STRING,
            sb.toString(),
            startLine
        )
    }

    private fun readNumber(): PyToken {
        val start = pos
        val startLine = line
        var isFloat = false
        while (pos < n && src[pos].isDigit()) pos++
        if (pos + 1 < n && src[pos] == '.' && src[pos + 1].isDigit()) {
            isFloat = true
            pos++
            while (pos < n && src[pos].isDigit()) pos++
        }
        val raw = src.substring(start, pos)
        val num = raw.toDoubleOrNull() ?: throw ScriptError("Invalid number '$raw'", startLine)
        return PyToken(PyTokType.NUMBER, raw, startLine, numValue = num, isInt = !isFloat)
    }

    private fun readIdent(): PyToken {
        val start = pos
        val startLine = line
        while (pos < n && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
        val word = src.substring(start, pos)
        val type = PY_KEYWORDS[word] ?: PyTokType.IDENT
        return PyToken(type, word, startLine)
    }

    private fun readSymbol(): PyToken {
        val c = src[pos]
        val next = if (pos + 1 < n) src[pos + 1] else '\u0000'
        val startLine = line
        pos++
        return when (c) {
            '(' -> { parenDepth++; PyToken(PyTokType.LPAREN, "(", startLine) }
            ')' -> { if (parenDepth > 0) parenDepth--; PyToken(PyTokType.RPAREN, ")", startLine) }
            '[' -> { parenDepth++; PyToken(PyTokType.LBRACKET, "[", startLine) }
            ']' -> { if (parenDepth > 0) parenDepth--; PyToken(PyTokType.RBRACKET, "]", startLine) }
            '{' -> { parenDepth++; PyToken(PyTokType.LBRACE, "{", startLine) }
            '}' -> { if (parenDepth > 0) parenDepth--; PyToken(PyTokType.RBRACE, "}", startLine) }
            ',' -> PyToken(PyTokType.COMMA, ",", startLine)
            ':' -> PyToken(PyTokType.COLON, ":", startLine)
            '.' -> PyToken(PyTokType.DOT, ".", startLine)
            '%' -> PyToken(PyTokType.PERCENT, "%", startLine)
            '+' -> if (next == '=') { pos++; PyToken(PyTokType.PLUS_EQ, "+=", startLine) }
            else PyToken(PyTokType.PLUS, "+", startLine)
            '-' -> if (next == '=') { pos++; PyToken(PyTokType.MINUS_EQ, "-=", startLine) }
            else PyToken(PyTokType.MINUS, "-", startLine)
            '*' -> when (next) {
                '*' -> { pos++; PyToken(PyTokType.DSTAR, "**", startLine) }
                '=' -> { pos++; PyToken(PyTokType.STAR_EQ, "*=", startLine) }
                else -> PyToken(PyTokType.STAR, "*", startLine)
            }
            '/' -> when (next) {
                '/' -> { pos++; PyToken(PyTokType.DSLASH, "//", startLine) }
                '=' -> { pos++; PyToken(PyTokType.SLASH_EQ, "/=", startLine) }
                else -> PyToken(PyTokType.SLASH, "/", startLine)
            }
            '=' -> if (next == '=') { pos++; PyToken(PyTokType.EQEQ, "==", startLine) }
            else PyToken(PyTokType.EQ, "=", startLine)
            '!' -> if (next == '=') { pos++; PyToken(PyTokType.NEQ, "!=", startLine) }
            else throw ScriptError("Invalid symbol '!' (kya '!=' ya 'not' chahiye?)", startLine)
            '<' -> if (next == '=') { pos++; PyToken(PyTokType.LTE, "<=", startLine) }
            else PyToken(PyTokType.LT, "<", startLine)
            '>' -> if (next == '=') { pos++; PyToken(PyTokType.GTE, ">=", startLine) }
            else PyToken(PyTokType.GT, ">", startLine)
            else -> throw ScriptError("Unknown symbol '$c'", startLine)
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
        if (t.type != type) throw ScriptError(msg, t.line)
        pos++
        return t
    }

    fun parseProgram(): List<PyStmt> {
        val stmts = ArrayList<PyStmt>()
        while (peek().type != PyTokType.EOF) {
            while (match(PyTokType.NEWLINE)) { /* skip */ }
            if (peek().type == PyTokType.EOF) break
            stmts.add(parseStmt())
        }
        return stmts
    }

    fun parseSingleExpr(): PyExpr {
        while (match(PyTokType.NEWLINE)) { /* skip */ }
        val expr = parseExpr()
        while (match(PyTokType.NEWLINE)) { /* skip */ }
        if (peek().type != PyTokType.EOF) {
            throw ScriptError("Unexpected token '${peek().lexeme}'", peek().line)
        }
        return expr
    }

    private fun parseBlock(): List<PyStmt> {
        if (match(PyTokType.NEWLINE)) {
            while (match(PyTokType.NEWLINE)) { /* skip */ }
            expect(PyTokType.INDENT, "':' ke baad agli line par 4 spaces ka indent chahiye")
            val body = ArrayList<PyStmt>()
            while (peek().type != PyTokType.DEDENT && peek().type != PyTokType.EOF) {
                while (match(PyTokType.NEWLINE)) { /* skip */ }
                if (peek().type == PyTokType.DEDENT || peek().type == PyTokType.EOF) break
                body.add(parseStmt())
            }
            match(PyTokType.DEDENT)
            return body
        }
        return listOf(parseSimpleStmt())
    }

    private fun parseStmt(): PyStmt = when (peek().type) {
        PyTokType.IF -> parseIfStmt()
        PyTokType.FOR -> parseForStmt()
        PyTokType.WHILE -> parseWhileStmt()
        PyTokType.DEF -> parseDefStmt()
        else -> parseSimpleStmt()
    }

    private fun parseSimpleStmt(): PyStmt {
        val tok = peek()
        val stmt = when (tok.type) {
            PyTokType.RETURN -> {
                pos++
                val v = if (peek().type == PyTokType.NEWLINE || peek().type == PyTokType.EOF || peek().type == PyTokType.DEDENT) {
                    null
                } else parseExpr()
                PyStmt.ReturnStmt(v, tok.line)
            }
            PyTokType.BREAK -> { pos++; PyStmt.BreakStmt(tok.line) }
            PyTokType.CONTINUE -> { pos++; PyStmt.ContinueStmt(tok.line) }
            PyTokType.PASS -> { pos++; PyStmt.PassStmt(tok.line) }
            else -> {
                val expr = parseExpr()
                val opTok = peek()
                when (opTok.type) {
                    PyTokType.EQ, PyTokType.PLUS_EQ, PyTokType.MINUS_EQ, PyTokType.STAR_EQ, PyTokType.SLASH_EQ -> {
                        pos++
                        if (expr !is PyExpr.Var && expr !is PyExpr.Index) {
                            throw ScriptError("Sirf variable ya list/dict index ko assign kar sakte hain", opTok.line)
                        }
                        PyStmt.Assign(expr, opTok.lexeme, parseExpr(), opTok.line)
                    }
                    PyTokType.INDENT -> throw ScriptError("Yahan unexpected indentation hai — is line ke aage extra spaces hataayein", opTok.line)
                    PyTokType.ELIF -> throw ScriptError("'elif' ko matching 'if' ke barabar indent par likhein", tok.line)
                    PyTokType.ELSE -> throw ScriptError("'else' ko matching 'if'/'for' ke barabar indent par likhein", tok.line)
                    else -> PyStmt.ExprStmt(expr, tok.line)
                }
            }
        }
        if (peek().type == PyTokType.NEWLINE) {
            while (match(PyTokType.NEWLINE)) { /* skip */ }
        }
        return stmt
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
        val targets = parseTargetNames()
        expect(PyTokType.IN, "for loop mein 'in' chahiye")
        val iterable = parseExpr()
        expect(PyTokType.COLON, "for line ke end mein ':' chahiye")
        return PyStmt.ForStmt(targets, iterable, parseBlock(), line)
    }

    private fun parseWhileStmt(): PyStmt {
        val line = expect(PyTokType.WHILE, "'while' expected").line
        val cond = parseExpr()
        expect(PyTokType.COLON, "while condition ke baad ':' chahiye")
        return PyStmt.WhileStmt(cond, parseBlock(), line)
    }

    private fun parseDefStmt(): PyStmt {
        val line = expect(PyTokType.DEF, "'def' expected").line
        val name = expect(PyTokType.IDENT, "Function ka naam chahiye").lexeme
        expect(PyTokType.LPAREN, "def $name ke baad '(' chahiye")
        val params = ArrayList<Pair<String, PyExpr?>>()
        if (peek().type != PyTokType.RPAREN) {
            do {
                val pName = expect(PyTokType.IDENT, "Parameter naam chahiye").lexeme
                val defaultExpr = if (match(PyTokType.EQ)) parseExpr() else null
                params.add(pName to defaultExpr)
            } while (match(PyTokType.COMMA) && peek().type != PyTokType.RPAREN)
        }
        expect(PyTokType.RPAREN, "def parameters ke baad ')' chahiye")
        expect(PyTokType.COLON, "def line ke end mein ':' chahiye")
        return PyStmt.DefStmt(name, params, parseBlock(), line)
    }

    private fun parseTargetNames(): List<String> {
        val names = ArrayList<String>()
        names.add(expect(PyTokType.IDENT, "Loop variable naam chahiye").lexeme)
        while (match(PyTokType.COMMA)) {
            names.add(expect(PyTokType.IDENT, "Loop variable naam chahiye").lexeme)
        }
        return names
    }

    private fun parseExpr(): PyExpr {
        val first = parseOr()
        if (match(PyTokType.IF)) {
            val cond = parseOr()
            expect(PyTokType.ELSE, "Inline 'a if cond else b' mein 'else' chahiye")
            val elseExpr = parseExpr()
            return PyExpr.Ternary(cond, first, elseExpr)
        }
        return first
    }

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
        var left = parseAdd()
        while (true) {
            val t = peek()
            val op = when (t.type) {
                PyTokType.EQEQ, PyTokType.NEQ, PyTokType.LT, PyTokType.LTE, PyTokType.GT, PyTokType.GTE, PyTokType.IN -> {
                    pos++; t.lexeme
                }
                PyTokType.NOT -> {
                    if (peek(1).type == PyTokType.IN) {
                        pos += 2; "not in"
                    } else null
                }
                else -> null
            } ?: break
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
        if (peek().type == PyTokType.MINUS || peek().type == PyTokType.PLUS) {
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
                    val args = ArrayList<PyExpr>()
                    if (peek().type != PyTokType.RPAREN) {
                        do {
                            args.add(parseExpr())
                        } while (match(PyTokType.COMMA) && peek().type != PyTokType.RPAREN)
                    }
                    expect(PyTokType.RPAREN, "')' band nahi hua")
                    expr = PyExpr.Call(expr, args)
                }
                PyTokType.LBRACKET -> {
                    pos++
                    if (peek().type == PyTokType.COLON) {
                        pos++
                        val stop = if (peek().type != PyTokType.RBRACKET) parseExpr() else null
                        expect(PyTokType.RBRACKET, "']' band nahi hua")
                        expr = PyExpr.Slice(expr, null, stop)
                    } else {
                        val first = parseExpr()
                        if (match(PyTokType.COLON)) {
                            val stop = if (peek().type != PyTokType.RBRACKET) parseExpr() else null
                            expect(PyTokType.RBRACKET, "']' band nahi hua")
                            expr = PyExpr.Slice(expr, first, stop)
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

    private fun parsePrimary(): PyExpr {
        val t = peek()
        return when (t.type) {
            PyTokType.NUMBER -> { pos++; PyExpr.NumLit(t.numValue, t.isInt) }
            PyTokType.STRING -> { pos++; PyExpr.StrLit(t.lexeme) }
            PyTokType.FSTRING -> { pos++; parseFString(t.lexeme, t.line) }
            PyTokType.TRUE -> { pos++; PyExpr.BoolLit(true) }
            PyTokType.FALSE -> { pos++; PyExpr.BoolLit(false) }
            PyTokType.NONE -> { pos++; PyExpr.NoneLit }
            PyTokType.IDENT -> { pos++; PyExpr.Var(t.lexeme) }
            PyTokType.LPAREN -> {
                pos++
                val inner = parseExpr()
                if (match(PyTokType.COMMA)) {
                    val items = mutableListOf(inner)
                    if (peek().type != PyTokType.RPAREN) {
                        do {
                            items.add(parseExpr())
                        } while (match(PyTokType.COMMA) && peek().type != PyTokType.RPAREN)
                    }
                    expect(PyTokType.RPAREN, "')' band nahi hua")
                    PyExpr.ListLit(items)
                } else {
                    expect(PyTokType.RPAREN, "')' band nahi hua")
                    inner
                }
            }
            PyTokType.LBRACKET -> parseListOrComp()
            PyTokType.LBRACE -> parseDictOrComp()
            else -> throw ScriptError("Unexpected '${t.lexeme}'", t.line)
        }
    }

    private fun parseListOrComp(): PyExpr {
        expect(PyTokType.LBRACKET, "'[' expected")
        if (match(PyTokType.RBRACKET)) return PyExpr.ListLit(emptyList())
        val first = parseExpr()
        if (match(PyTokType.FOR)) {
            val targets = parseTargetNames()
            expect(PyTokType.IN, "List comprehension mein 'in' chahiye")
            val iter = parseOr()
            val filter = if (match(PyTokType.IF)) parseOr() else null
            expect(PyTokType.RBRACKET, "']' band nahi hua")
            return PyExpr.ListComp(first, targets, iter, filter)
        }
        val items = mutableListOf(first)
        while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACKET) {
            items.add(parseExpr())
        }
        expect(PyTokType.RBRACKET, "']' band nahi hua")
        return PyExpr.ListLit(items)
    }

    private fun parseDictOrComp(): PyExpr {
        expect(PyTokType.LBRACE, "'{' expected")
        if (match(PyTokType.RBRACE)) return PyExpr.DictLit(emptyList())
        val firstKey = parseExpr()
        expect(PyTokType.COLON, "Dict mein key ke baad ':' chahiye")
        val firstVal = parseExpr()
        if (match(PyTokType.FOR)) {
            val targets = parseTargetNames()
            expect(PyTokType.IN, "Dict comprehension mein 'in' chahiye")
            val iter = parseOr()
            val filter = if (match(PyTokType.IF)) parseOr() else null
            expect(PyTokType.RBRACE, "'}' band nahi hua")
            return PyExpr.DictComp(firstKey, firstVal, targets, iter, filter)
        }
        val entries = mutableListOf(firstKey to firstVal)
        while (match(PyTokType.COMMA) && peek().type != PyTokType.RBRACE) {
            val k = parseExpr()
            expect(PyTokType.COLON, "Dict mein key ke baad ':' chahiye")
            val v = parseExpr()
            entries.add(k to v)
        }
        expect(PyTokType.RBRACE, "'}' band nahi hua")
        return PyExpr.DictLit(entries)
    }

    private fun parseFString(raw: String, line: Int): PyExpr.FStrLit {
        val parts = ArrayList<FStrPart>()
        val buf = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '{') {
                if (i + 1 < raw.length && raw[i + 1] == '{') {
                    buf.append('{'); i += 2; continue
                }
                if (buf.isNotEmpty()) {
                    parts.add(FStrPart.Text(buf.toString()))
                    buf.setLength(0)
                }
                val start = i + 1
                var depth = 1
                var j = start
                var inQuote: Char? = null
                while (j < raw.length && depth > 0) {
                    val ch = raw[j]
                    if (inQuote != null) {
                        if (ch == '\\' && j + 1 < raw.length) j += 2
                        else {
                            if (ch == inQuote) inQuote = null
                            j++
                        }
                    } else {
                        when (ch) {
                            '\'', '"' -> { inQuote = ch; j++ }
                            '{' -> { depth++; j++ }
                            '}' -> { depth--; j++ }
                            else -> j++
                        }
                    }
                }
                if (depth != 0) throw ScriptError("f-string mein '}' band nahi hua", line)
                val exprSrc = raw.substring(start, j - 1)
                if (exprSrc.isBlank()) throw ScriptError("f-string {} khali hai", line)
                val exprTokens = PyLexer(exprSrc, lineOffset = line - 1).tokenize()
                parts.add(FStrPart.Expr(PyParser(exprTokens).parseSingleExpr()))
                i = j
            } else if (c == '}' && i + 1 < raw.length && raw[i + 1] == '}') {
                buf.append('}'); i += 2
            } else {
                buf.append(c); i++
            }
        }
        if (buf.isNotEmpty()) parts.add(FStrPart.Text(buf.toString()))
        return PyExpr.FStrLit(parts)
    }
}
