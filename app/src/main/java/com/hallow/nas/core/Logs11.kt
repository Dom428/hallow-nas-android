// Hallow NAS for Android 1.1 - a container's live log: the first look asks for the last 200 lines with their times
// (GET /api/containers/<name>/logs?tail=200&timestamps=1), then every few seconds only the lines newer than the newest time seen
// (&since=<unix seconds.fraction>). Lines are merged in, deduplicated by their time (and text - two lines can share a time), capped at
// 2000, searched without caring about case, and shown without the time prefix (kept for the dedupe and the next "since").
// The agent masks tokens and keys before a line leaves the NAS; the phone never stores a log line.
package com.hallow.nas.core

import java.time.OffsetDateTime

/** [stamp] the RFC 3339 time Docker put in front (null when there was none); [text] the line as shown */
data class LogLine(val stamp: String?, val text: String) {
    /** the time as "<unix seconds>.<nanoseconds>" - what since= takes; null without a time */
    val since: String? get() = stamp?.let { LogTail.seconds(it) }
}

object LogTail {
    const val CAP = 2000
    const val TAIL = 200
    const val EVERY_MS = 4000L
    private val TS = Regex("""^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?(?:Z|[+-]\d{2}:\d{2}))(?: (.*))?$""")

    /** the agent's text -> lines (a trailing empty line dropped) */
    fun parse(text: String): List<LogLine> {
        val raw = text.replace("\r\n", "\n").split('\n').let { if (it.lastOrNull()?.isEmpty() == true) it.dropLast(1) else it }
        return raw.map { l -> TS.matchEntire(l)?.let { m -> LogLine(m.groupValues[1], m.groupValues[2]) } ?: LogLine(null, l) }
    }

    /** "2026-12-01T10:00:02.5Z" -> "1764583202.500000000" */
    fun seconds(stamp: String): String? = try {
        val t = OffsetDateTime.parse(stamp).toInstant()
        "${t.epochSecond}." + t.nano.toString().padStart(9, '0')
    } catch (e: Exception) { null }

    /** [old] then the [fresh] lines it doesn't have yet (same time and text = the same line), the newest [cap] */
    fun merge(old: List<LogLine>, fresh: List<LogLine>, cap: Int = CAP): List<LogLine> {
        if (fresh.isEmpty()) return old
        val seen = HashSet<String>()
        for (l in old) if (l.stamp != null) seen += l.stamp + "\u0000" + l.text
        val add = fresh.filter { l -> l.stamp == null || seen.add(l.stamp + "\u0000" + l.text) }
        val all = if (add.isEmpty()) old else old + add
        return if (all.size > cap) all.takeLast(cap) else all
    }

    /** the since= for the next look: the newest time seen (null before any stamped line) */
    fun newest(lines: List<LogLine>): String? {
        var best: java.math.BigDecimal? = null; var out: String? = null
        for (l in lines) { val s = l.since ?: continue; val b = s.toBigDecimal(); if (best == null || b > best) { best = b; out = s } }
        return out
    }

    /** the lines that hold [query] (any case); all of them for an empty query */
    fun search(lines: List<LogLine>, query: String): List<LogLine> {
        val q = query.trim()
        return if (q.isEmpty()) lines else lines.filter { it.text.contains(q, ignoreCase = true) }
    }

    /** the path for one look: the first ([since] null) or only the newer lines */
    fun path(name: String, since: String?): String =
        "/api/containers/${AgentClient.enc(name)}/logs?tail=$TAIL&timestamps=1" + (since?.let { "&since=$it" } ?: "")

    /** what Copy puts on the clipboard: the lines shown, without their times */
    fun copyText(lines: List<LogLine>): String = lines.joinToString("\n") { it.text }

    /** "12 matches" / "1 match" / "No matches" */
    fun matches(n: Int) = when (n) { 0 -> "No matches"; 1 -> "1 match"; else -> "$n matches" }
}
