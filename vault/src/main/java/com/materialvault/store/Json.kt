package com.materialvault.store

/**
 * A small, strict JSON reader/writer for the vault body. Own code instead of org.json so the exact same parser runs in
 * the JVM tests (android.jar's org.json is only a stub there) and so the plaintext never passes through a library we
 * have not read.
 *
 * Values: Map<String, Any?> (insertion ordered), List<Any?>, String, Long, Double, Boolean, null.
 */
object Json {
    class ParseException(msg: String) : Exception(msg)

    private const val MAX_DEPTH = 64

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.ws()
        val v = p.value(0)
        p.ws()
        if (p.i != text.length) throw ParseException("trailing data at ${p.i}")
        return v
    }

    fun write(v: Any?): String = StringBuilder().also { writeTo(it, v) }.toString()

    fun writeTo(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is String -> str(sb, v)
            is Boolean -> sb.append(if (v) "true" else "false")
            is Int, is Long -> sb.append(v.toString())
            is Double -> { require(!v.isNaN() && !v.isInfinite()) { "NaN/Infinity is not JSON" }; sb.append(v.toString()) }
            is Float -> writeTo(sb, v.toDouble())
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, x) in v) {
                    if (!first) sb.append(',')
                    first = false
                    str(sb, k as String); sb.append(':'); writeTo(sb, x)
                }
                sb.append('}')
            }
            is Iterable<*> -> {
                sb.append('[')
                var first = true
                for (x in v) { if (!first) sb.append(','); first = false; writeTo(sb, x) }
                sb.append(']')
            }
            else -> throw IllegalArgumentException("not a JSON value: ${v::class.java.simpleName}")
        }
    }

    private fun str(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) {
            when (c) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (c < ' ' || c == ' ' || c == ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        sb.append('"')
    }

    private class Parser(val s: String) {
        var i = 0

        fun ws() { while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++ }

        fun fail(m: String): Nothing = throw ParseException("$m at $i")

        fun value(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail("too deep")
            if (i >= s.length) fail("unexpected end")
            return when (s[i]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> string()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> number()
            }
        }

        fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) fail("bad literal"); i += w.length; return v }

        fun obj(depth: Int): Map<String, Any?> {
            i++
            val m = LinkedHashMap<String, Any?>()
            ws()
            if (i < s.length && s[i] == '}') { i++; return m }
            while (true) {
                ws()
                if (i >= s.length || s[i] != '"') fail("expected key")
                val k = string()
                ws()
                if (i >= s.length || s[i] != ':') fail("expected :")
                i++; ws()
                if (m.containsKey(k)) fail("duplicate key")
                m[k] = value(depth + 1)
                ws()
                if (i >= s.length) fail("unexpected end")
                when (s[i]) { ',' -> i++; '}' -> { i++; return m }; else -> fail("expected , or }") }
            }
        }

        fun arr(depth: Int): List<Any?> {
            i++
            val l = ArrayList<Any?>()
            ws()
            if (i < s.length && s[i] == ']') { i++; return l }
            while (true) {
                ws()
                l.add(value(depth + 1))
                ws()
                if (i >= s.length) fail("unexpected end")
                when (s[i]) { ',' -> i++; ']' -> { i++; return l }; else -> fail("expected , or ]") }
            }
        }

        fun string(): String {
            i++
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) fail("unterminated string")
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (i >= s.length) fail("bad escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("bad \\u")
                                val h = s.substring(i, i + 4)
                                if (!h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) fail("bad \\u")
                                sb.append(h.toInt(16).toChar()); i += 4
                            }
                            else -> fail("bad escape \\$e")
                        }
                    }
                    c < ' ' -> fail("control character in string")
                    else -> sb.append(c)
                }
            }
        }

        fun number(): Any {
            val st = i
            if (i < s.length && s[i] == '-') i++
            if (i >= s.length) fail("bad number")
            if (s[i] == '0') i++ else if (s[i] in '1'..'9') { while (i < s.length && s[i].isDigit()) i++ } else fail("unexpected '${s[i]}'")
            var frac = false
            if (i < s.length && s[i] == '.') { frac = true; i++; val d = i; while (i < s.length && s[i].isDigit()) i++; if (i == d) fail("bad number") }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                frac = true; i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                val d = i; while (i < s.length && s[i].isDigit()) i++; if (i == d) fail("bad number")
            }
            val t = s.substring(st, i)
            return if (frac) t.toDouble() else t.toLongOrNull() ?: t.toDouble()
        }
    }
}

// ---- typed accessors for reading the vault body leniently (missing fields get defaults, so old files still load)

@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.obj(k: String): Map<String, Any?>? = this[k] as? Map<String, Any?>
internal fun Map<String, Any?>.list(k: String): List<Any?> = this[k] as? List<Any?> ?: emptyList()
internal fun Map<String, Any?>.str(k: String, d: String = ""): String = this[k] as? String ?: d
internal fun Map<String, Any?>.strOrNull(k: String): String? = this[k] as? String
internal fun Map<String, Any?>.long(k: String, d: Long = 0): Long = (this[k] as? Number)?.toLong() ?: d
internal fun Map<String, Any?>.int(k: String, d: Int = 0): Int = (this[k] as? Number)?.toInt() ?: d
internal fun Map<String, Any?>.bool(k: String, d: Boolean = false): Boolean = this[k] as? Boolean ?: d
internal fun Map<String, Any?>.strings(k: String): List<String> = list(k).filterIsInstance<String>()
