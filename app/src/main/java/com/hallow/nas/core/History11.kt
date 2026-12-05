// Hallow NAS for Android 1.1 - the graphs' data: GET /api/history?range=24h|7d (agent 1.1) - 288 five-minute or 168 one-hour averages,
// oldest first, one value per time, null where the agent saw nothing (drawn as a gap, never as zero). The NAS's CPU and memory in percent,
// its network in bytes a second, each running container's CPU (percent of the whole NAS) and memory (bytes).
// Also what a graph says in words (for TalkBack, and under each graph): lowest, average, highest and latest.
package com.hallow.nas.core

data class ContainerHistory(val name: String, val cpu: List<Double?>, val memBytes: List<Double?>)

data class History(
    val range: String, val stepSeconds: Long, val times: List<Long>,
    val cpu: List<Double?>, val mem: List<Double?>, val rxBps: List<Double?>, val txBps: List<Double?>,
    val containers: List<ContainerHistory>,
) {
    /** nothing seen yet in this window (a freshly updated agent) */
    val empty: Boolean get() = listOf(cpu, mem, rxBps, txBps).all { s -> s.all { it == null } }

    companion object {
        const val DAY = "24h"; const val WEEK = "7d"
        val RANGES = listOf(DAY, WEEK)

        fun parse(text: String): History {
            val m = Json.obj(text)
            val times = m.list("times").map { (it as? Number)?.toLong() ?: 0L }
            fun series(x: Map<String, Any?>?, k: String): List<Double?> {
                val l = x.list(k).map { (it as? Number)?.toDouble()?.takeIf { v -> !v.isNaN() && !v.isInfinite() } }
                // one value per time: pad or cut so a short or long series never shifts the graph
                return if (l.size == times.size) l else List(times.size) { i -> l.getOrNull(i) }
            }
            val h = m.obj("host")
            return History(m.str("range") ?: DAY, m.num("stepSeconds")?.toLong() ?: 300, times,
                series(h, "cpu"), series(h, "mem"), series(h, "rxBps"), series(h, "txBps"),
                m.objs("containers").mapNotNull { c -> c.str("name")?.let { ContainerHistory(it, series(c, "cpu"), series(c, "memBytes")) } })
        }

        /** "the last 24 hours" / "the last 7 days" */
        fun words(range: String) = if (range == WEEK) "the last 7 days" else "the last 24 hours"
    }
}

/** a series in four numbers (nulls skipped); null when it has no value at all */
data class Stats(val min: Double, val avg: Double, val max: Double, val latest: Double, val count: Int)

object Graph {
    fun stats(values: List<Double?>): Stats? {
        val v = values.filterNotNull()
        if (v.isEmpty()) return null
        return Stats(v.min(), v.average(), v.max(), v.last(), v.size)
    }

    /** the runs of values without a gap: each a list of (index, value) - a null breaks the line */
    fun segments(values: List<Double?>): List<List<Pair<Int, Double>>> {
        val out = ArrayList<List<Pair<Int, Double>>>()
        var cur = ArrayList<Pair<Int, Double>>()
        values.forEachIndexed { i, v ->
            if (v == null) { if (cur.isNotEmpty()) { out += cur; cur = ArrayList() } }
            else cur += i to v
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    /** the top of a graph's scale: a round number at or above [max] (1, 2, 2.5, 5 x 10^n); percentages at most 100 */
    fun top(max: Double, percent: Boolean): Double {
        if (max <= 0 || max.isNaN()) return if (percent) 10.0 else 1.0
        var p = 1.0
        while (p * 10 < max) p *= 10
        while (p > max) p /= 10
        val t = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.first { it >= max - 1e-9 }
        return if (percent) t.coerceIn(1.0, 100.0) else t
    }

    /** the top of a bytes scale in the units Format.bytes shows (5 MB, 500 MB - not 4.8 MB) */
    fun topBytes(max: Double): Double {
        if (max <= 0 || max.isNaN()) return 1024.0
        var unit = 1.0
        while (max / unit >= 1024 && unit < 1024.0 * 1024 * 1024 * 1024) unit *= 1024
        val t = top(max / unit, percent = false)
        return if (t >= 1000) 1024 * unit else t * unit   // "1.0 GB", not "1000 MB"
    }

    /** what the graph shows, in words: "CPU, the last 24 hours: lowest 3%, average 20%, highest 51%, latest 18%" */
    fun describe(label: String, range: String, values: List<Double?>, fmt: (Double) -> String): String {
        val s = stats(values) ?: return "$label, ${History.words(range)}: nothing recorded yet"
        val gaps = segments(values).size > 1
        return "$label, ${History.words(range)}: lowest ${fmt(s.min)}, average ${fmt(s.avg)}, highest ${fmt(s.max)}, latest ${fmt(s.latest)}" + (if (gaps) " (with gaps where nothing was recorded)" else "")
    }

    /** the short line under a graph: "Low 3% · Avg 20% · High 51% · Now 18%" */
    fun line(values: List<Double?>, fmt: (Double) -> String): String =
        stats(values)?.let { "Low ${fmt(it.min)} · Avg ${fmt(it.avg)} · High ${fmt(it.max)} · Latest ${fmt(it.latest)}" } ?: "Nothing recorded yet"
}
