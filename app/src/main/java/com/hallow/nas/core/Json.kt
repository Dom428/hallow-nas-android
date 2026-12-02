// Hallow NAS for Android - a small JSON reader and writer (no reflection, works the same in unit tests on the JVM).
// Objects are LinkedHashMap<String, Any?>, arrays List<Any?>, numbers Double, plus String / Boolean / null.
package com.hallow.nas.core

object Json {
    fun parse(text: String): Any? { val p = P(text); p.ws(); val v = p.value(); p.ws(); if (p.i != text.length) throw IllegalArgumentException("trailing text"); return v }
    @Suppress("UNCHECKED_CAST") fun obj(text: String): Map<String, Any?> = parse(text) as? Map<String, Any?> ?: throw IllegalArgumentException("not an object")

    private class P(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            if (i >= s.length) throw IllegalArgumentException("end of text")
            return when (s[i]) {
                '{' -> objValue()
                '[' -> arrValue()
                '"' -> str()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> num()
            }
        }
        fun objValue(): Map<String, Any?> {
            i++; val m = LinkedHashMap<String, Any?>(); ws()
            if (s[i] == '}') { i++; return m }
            while (true) { ws(); val k = str(); ws(); expect(':'); ws(); m[k] = value(); ws(); if (s[i] == ',') { i++; continue }; expect('}'); return m }
        }
        fun arrValue(): List<Any?> {
            i++; val l = ArrayList<Any?>(); ws()
            if (s[i] == ']') { i++; return l }
            while (true) { ws(); l.add(value()); ws(); if (s[i] == ',') { i++; continue }; expect(']'); return l }
        }
        fun expect(c: Char) { if (i >= s.length || s[i] != c) throw IllegalArgumentException("expected $c at $i"); i++ }
        fun word(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) throw IllegalArgumentException("bad word at $i"); i += w.length; return v }
        fun num(): Double { val st = i; while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++; return s.substring(st, i).toDoubleOrNull() ?: throw IllegalArgumentException("bad number at $st") }
        fun str(): String {
            expect('"'); val b = StringBuilder()
            while (true) {
                if (i >= s.length) throw IllegalArgumentException("open string")
                val c = s[i++]
                if (c == '"') return b.toString()
                if (c != '\\') { b.append(c); continue }
                if (i >= s.length) throw IllegalArgumentException("open escape")
                when (val e = s[i++]) {
                    'n' -> b.append('\n')
                    't' -> b.append('\t')
                    'r' -> b.append('\r')
                    'b' -> b.append('\b')
                    'f' -> b.append('\u000c')
                    'u' -> { if (i + 4 > s.length) throw IllegalArgumentException("bad escape"); b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                    else -> b.append(e)
                }
            }
        }
    }

    fun write(v: Any?): String = StringBuilder().also { w(it, v) }.toString()
    private fun w(b: StringBuilder, v: Any?) {
        when (v) {
            null -> b.append("null")
            is String -> quote(b, v)
            is Boolean -> b.append(v)
            is Double -> if (v == Math.floor(v) && !v.isInfinite() && Math.abs(v) < 1e15) b.append(v.toLong()) else b.append(v)
            is Number -> b.append(v)
            is Map<*, *> -> { b.append('{'); var first = true; for ((k, x) in v) { if (!first) b.append(','); first = false; quote(b, k.toString()); b.append(':'); w(b, x) }; b.append('}') }
            is Iterable<*> -> { b.append('['); var first = true; for (x in v) { if (!first) b.append(','); first = false; w(b, x) }; b.append(']') }
            else -> quote(b, v.toString())
        }
    }
    private fun quote(b: StringBuilder, s: String) {
        b.append('"')
        for (c in s) when {
            c == '"' -> b.append("\\\"")
            c == '\\' -> b.append("\\\\")
            c == '\n' -> b.append("\\n")
            c == '\r' -> b.append("\\r")
            c == '\t' -> b.append("\\t")
            c < ' ' || c == ' ' || c == ' ' -> b.append(String.format("\\u%04x", c.code))
            else -> b.append(c)
        }
        b.append('"')
    }
}

/** read helpers on a parsed object: s.obj("mixer")?.obj("mic")?.bool("muted") */
@Suppress("UNCHECKED_CAST") fun Map<String, Any?>?.obj(k: String): Map<String, Any?>? = this?.get(k) as? Map<String, Any?>
@Suppress("UNCHECKED_CAST") fun Map<String, Any?>?.list(k: String): List<Any?> = (this?.get(k) as? List<Any?>) ?: emptyList()
@Suppress("UNCHECKED_CAST") fun Map<String, Any?>?.objs(k: String): List<Map<String, Any?>> = list(k).mapNotNull { it as? Map<String, Any?> }
fun Map<String, Any?>?.str(k: String): String? = this?.get(k) as? String
fun Map<String, Any?>?.num(k: String): Double? = (this?.get(k) as? Number)?.toDouble()
fun Map<String, Any?>?.int(k: String): Int? = num(k)?.let { Math.round(it).toInt() }
fun Map<String, Any?>?.bool(k: String): Boolean = this?.get(k) == true
fun Map<String, Any?>?.has(k: String): Boolean = this != null && this[k] != null
