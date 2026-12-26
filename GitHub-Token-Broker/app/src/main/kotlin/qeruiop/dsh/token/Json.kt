package qeruiop.dsh.token

import java.math.BigDecimal

/**
 * 极简 JSON 解析/序列化（零第三方依赖）。
 * 与 Python 的 json 模块行为对齐：
 *  - 解析结果映射为 LinkedHashMap / ArrayList / String / Long / Double / Boolean / null
 *  - dumps(indent = 2) 等价于 json.dumps(obj, indent=2, ensure_ascii=False)
 *  - dumps() 无缩进时等价于 json.dump 的默认分隔符 (", ", ": ")
 */
object Json {

    class ParseException(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val p = Parser(text)
        val v = p.parseValue()
        p.skipWs()
        if (!p.atEnd()) throw ParseException("Extra data at position ${p.pos}")
        return v
    }

    private class Parser(val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun skipWs() { while (pos < s.length && s[pos].isWhitespace()) pos++ }

        fun parseValue(): Any? {
            skipWs()
            if (atEnd()) throw ParseException("Unexpected end of JSON input")
            return when (val c = s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { expect("true"); true }
                'f' -> { expect("false"); false }
                'n' -> { expect("null"); null }
                else -> {
                    if (c == '-' || c.isDigit()) parseNumber()
                    else throw ParseException("Unexpected character '$c' at $pos")
                }
            }
        }

        fun expect(word: String) {
            if (pos + word.length > s.length || s.substring(pos, pos + word.length) != word)
                throw ParseException("Invalid token at $pos")
            pos += word.length
        }

        fun parseObject(): MutableMap<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            pos++ // {
            skipWs()
            if (!atEnd() && s[pos] == '}') { pos++; return m }
            while (true) {
                skipWs()
                if (atEnd() || s[pos] != '"') throw ParseException("Expected string key at $pos")
                val k = parseString()
                skipWs()
                if (atEnd() || s[pos] != ':') throw ParseException("Expected ':' at $pos")
                pos++
                m[k] = parseValue()
                skipWs()
                if (atEnd()) throw ParseException("Unterminated object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; return m }
                    else -> throw ParseException("Expected ',' or '}' at $pos")
                }
            }
        }

        fun parseArray(): MutableList<Any?> {
            val list = ArrayList<Any?>()
            pos++ // [
            skipWs()
            if (!atEnd() && s[pos] == ']') { pos++; return list }
            while (true) {
                list.add(parseValue())
                skipWs()
                if (atEnd()) throw ParseException("Unterminated array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; return list }
                    else -> throw ParseException("Expected ',' or ']' at $pos")
                }
            }
        }

        fun parseString(): String {
            // 调用时 s[pos] == '"'
            pos++
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw ParseException("Unterminated string")
                val c = s[pos]
                if (c == '"') { pos++; return sb.toString() }
                if (c == '\\') {
                    pos++
                    if (atEnd()) throw ParseException("Unterminated escape")
                    when (val e = s[pos]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 >= s.length) throw ParseException("Bad \\u escape")
                            val hex = s.substring(pos + 1, pos + 5)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw ParseException("Bad escape \\$e")
                    }
                    pos++
                } else {
                    sb.append(c); pos++
                }
            }
        }

        fun parseNumber(): Any {
            val start = pos
            if (!atEnd() && s[pos] == '-') pos++
            while (!atEnd() && s[pos].isDigit()) pos++
            var isFloat = false
            if (!atEnd() && s[pos] == '.') {
                isFloat = true; pos++
                while (!atEnd() && s[pos].isDigit()) pos++
            }
            if (!atEnd() && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true; pos++
                if (!atEnd() && (s[pos] == '+' || s[pos] == '-')) pos++
                while (!atEnd() && s[pos].isDigit()) pos++
            }
            val text = s.substring(start, pos)
            return if (isFloat) text.toDouble() else text.toLong()
        }
    }

    fun dumps(value: Any?, indent: Int? = null): String {
        val sb = StringBuilder()
        write(sb, value, indent, 0)
        return sb.toString()
    }

    private fun write(sb: StringBuilder, value: Any?, indent: Int?, level: Int) {
        when (value) {
            null -> sb.append("null")
            is Boolean -> sb.append(if (value) "true" else "false")
            is String -> writeString(sb, value)
            is Int -> sb.append(value.toString())
            is Long -> sb.append(value.toString())
            is Double -> sb.append(formatDouble(value))
            is Float -> sb.append(formatDouble(value.toDouble()))
            is BigDecimal -> sb.append(value.toPlainString())
            is Map<*, *> -> writeObject(sb, value, indent, level)
            is Iterable<*> -> writeArray(sb, value, indent, level)
            is Array<*> -> writeArray(sb, value.toList(), indent, level)
            else -> writeString(sb, value.toString())
        }
    }

    private fun writeObject(sb: StringBuilder, map: Map<*, *>, indent: Int?, level: Int) {
        if (map.isEmpty()) { sb.append("{}"); return }
        sb.append('{')
        val entries = map.entries.toList()
        for ((idx, e) in entries.withIndex()) {
            if (idx > 0) { if (indent != null) sb.append(',') else sb.append(", ") }
            if (indent != null) { sb.append('\n'); appendIndent(sb, indent, level + 1) }
            writeString(sb, e.key.toString())
            sb.append(": ")
            write(sb, e.value, indent, level + 1)
        }
        if (indent != null) { sb.append('\n'); appendIndent(sb, indent, level) }
        sb.append('}')
    }

    private fun writeArray(sb: StringBuilder, iterable: Iterable<*>, indent: Int?, level: Int) {
        val items = iterable.toList()
        if (items.isEmpty()) { sb.append("[]"); return }
        sb.append('[')
        for ((idx, v) in items.withIndex()) {
            if (idx > 0) { if (indent != null) sb.append(',') else sb.append(", ") }
            if (indent != null) { sb.append('\n'); appendIndent(sb, indent, level + 1) }
            write(sb, v, indent, level + 1)
        }
        if (indent != null) { sb.append('\n'); appendIndent(sb, indent, level) }
        sb.append(']')
    }

    private fun appendIndent(sb: StringBuilder, indent: Int, level: Int) {
        for (i in 0 until indent * level) sb.append(' ')
    }

    private fun writeString(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch < ' ') sb.append(String.format("\\u%04x", ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
    }

    fun formatDouble(d: Double): String {
        if (d.isNaN() || d.isInfinite()) return "null"
        val s = d.toString()
        return if (s.contains('E') || s.contains('e')) BigDecimal.valueOf(d).toPlainString() else s
    }
}
