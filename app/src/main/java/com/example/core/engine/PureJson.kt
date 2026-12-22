package com.example.core.engine

/**
 * Minimal pure-Kotlin RFC 8259 JSON AST + parser + serializer.
 * Zero Android imports and zero reflection — guarantees exact round-trip preservation
 * of unknown keys in web-app backup JSON files and runs instantaneously in JVM tests.
 */
sealed class JsonVal {
    data class Obj(val entries: LinkedHashMap<String, JsonVal>) : JsonVal()
    data class Arr(val items: ArrayList<JsonVal>) : JsonVal()
    data class Str(val value: String) : JsonVal()
    data class Num(val raw: String) : JsonVal() {
        fun toIntOrDefault(default: Int): Int = raw.toDoubleOrNull()?.toInt() ?: default
        fun toFloatOrDefault(default: Float): Float = raw.toFloatOrNull() ?: default
    }
    data class Bool(val value: Boolean) : JsonVal()
    data object Null : JsonVal()

    fun asObj(): Obj? = this as? Obj
    fun asArr(): Arr? = this as? Arr
    fun asStr(): String? = (this as? Str)?.value
    fun asBool(): Boolean? = (this as? Bool)?.value
    fun asInt(): Int? = (this as? Num)?.raw?.toDoubleOrNull()?.toInt()
}

object PureJson {
    fun parse(input: String): JsonVal {
        val cleaned = input.removePrefix("\uFEFF")
        val parser = Parser(cleaned)
        parser.skipWhitespace()
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing content at position ${parser.pos}")
        }
        return value
    }

    fun stringify(value: JsonVal): String {
        val sb = StringBuilder(256)
        writeValue(value, sb)
        return sb.toString()
    }

    private fun writeValue(value: JsonVal, sb: StringBuilder) {
        when (value) {
            is JsonVal.Null -> sb.append("null")
            is JsonVal.Bool -> sb.append(if (value.value) "true" else "false")
            is JsonVal.Num -> sb.append(value.raw)
            is JsonVal.Str -> writeString(value.value, sb)
            is JsonVal.Arr -> {
                sb.append('[')
                value.items.forEachIndexed { idx, item ->
                    if (idx > 0) sb.append(',')
                    writeValue(item, sb)
                }
                sb.append(']')
            }
            is JsonVal.Obj -> {
                sb.append('{')
                var first = true
                for ((k, v) in value.entries) {
                    if (!first) sb.append(',')
                    first = false
                    writeString(k, sb)
                    sb.append(':')
                    writeValue(v, sb)
                }
                sb.append('}')
            }
        }
    }

    private fun writeString(s: String, sb: StringBuilder) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u")
                    sb.append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(ch)
                }
            }
        }
        sb.append('"')
    }

    private class Parser(private val src: String) {
        var pos: Int = 0
        private val len: Int = src.length

        fun isAtEnd(): Boolean = pos >= len

        fun skipWhitespace() {
            while (pos < len) {
                when (src[pos]) {
                    ' ', '\t', '\r', '\n' -> pos++
                    else -> return
                }
            }
        }

        fun parseValue(): JsonVal {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON input")
            return when (val ch = src[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonVal.Str(parseString())
                't' -> parseLiteral("true", JsonVal.Bool(true))
                'f' -> parseLiteral("false", JsonVal.Bool(false))
                'n' -> parseLiteral("null", JsonVal.Null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at position $pos")
            }
        }

        private fun parseLiteral(expected: String, result: JsonVal): JsonVal {
            if (!src.startsWith(expected, pos)) {
                throw IllegalArgumentException("Expected '$expected' at position $pos")
            }
            pos += expected.length
            return result
        }

        private fun parseObject(): JsonVal.Obj {
            pos++ // '{'
            val map = LinkedHashMap<String, JsonVal>()
            skipWhitespace()
            if (pos < len && src[pos] == '}') {
                pos++
                return JsonVal.Obj(map)
            }
            while (true) {
                skipWhitespace()
                if (pos >= len || src[pos] != '"') {
                    throw IllegalArgumentException("Expected object key string at position $pos")
                }
                val key = parseString()
                skipWhitespace()
                if (pos >= len || src[pos] != ':') {
                    throw IllegalArgumentException("Expected ':' after key at position $pos")
                }
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (pos >= len) throw IllegalArgumentException("Unterminated JSON object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return JsonVal.Obj(map)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' in object at position $pos")
                }
            }
        }

        private fun parseArray(): JsonVal.Arr {
            pos++ // '['
            val list = ArrayList<JsonVal>()
            skipWhitespace()
            if (pos < len && src[pos] == ']') {
                pos++
                return JsonVal.Arr(list)
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (pos >= len) throw IllegalArgumentException("Unterminated JSON array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return JsonVal.Arr(list)
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' in array at position $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // opening '"'
            val sb = StringBuilder()
            while (pos < len) {
                val ch = src[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    if (pos >= len) throw IllegalArgumentException("Unterminated escape sequence")
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > len) throw IllegalArgumentException("Invalid unicode escape")
                            val hex = src.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                } else {
                    sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): JsonVal.Num {
            val start = pos
            if (src[pos] == '-') pos++
            if (pos >= len || !src[pos].isDigit()) {
                throw IllegalArgumentException("Invalid number at position $start")
            }
            if (src[pos] == '0') {
                pos++
            } else {
                while (pos < len && src[pos].isDigit()) pos++
            }
            if (pos < len && src[pos] == '.') {
                pos++
                if (pos >= len || !src[pos].isDigit()) {
                    throw IllegalArgumentException("Invalid fraction in number at position $pos")
                }
                while (pos < len && src[pos].isDigit()) pos++
            }
            if (pos < len && (src[pos] == 'e' || src[pos] == 'E')) {
                pos++
                if (pos < len && (src[pos] == '+' || src[pos] == '-')) pos++
                if (pos >= len || !src[pos].isDigit()) {
                    throw IllegalArgumentException("Invalid exponent in number at position $pos")
                }
                while (pos < len && src[pos].isDigit()) pos++
            }
            return JsonVal.Num(src.substring(start, pos))
        }
    }
}
