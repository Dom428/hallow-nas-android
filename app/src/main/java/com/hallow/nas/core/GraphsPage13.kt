// Hallow NAS for Android 1.3 - everything the Graphs page shows, worked out once per answer from your NAS instead of on every redraw:
// each graph's scale, its words (under it and for TalkBack), its unbroken runs of values, and the containers busiest first. Before 1.3
// the page worked all of this out again whenever anything on it changed, and sorting the containers worked out each one's average
// again for every comparison. Same numbers, same words - only when they're worked out changed.
package com.hallow.nas.core

/** one graph's line: its values, the runs without a gap (what is drawn) and the four numbers in words */
class SeriesView(val values: List<Double?>, val stats: Stats?, val segments: List<List<Pair<Int, Double>>>) {
    val max: Double get() = stats?.max ?: 0.0
    fun describe(label: String, range: String, fmt: (Double) -> String): String =
        if (stats == null) "$label, ${History.words(range)}: nothing recorded yet"
        else "$label, ${History.words(range)}: lowest ${fmt(stats.min)}, average ${fmt(stats.avg)}, highest ${fmt(stats.max)}, latest ${fmt(stats.latest)}" +
            (if (segments.size > 1) " (with gaps where nothing was recorded)" else "")
    fun line(fmt: (Double) -> String): String =
        stats?.let { "Low ${fmt(it.min)} · Avg ${fmt(it.avg)} · High ${fmt(it.max)} · Latest ${fmt(it.latest)}" } ?: "Nothing recorded yet"

    companion object { fun of(values: List<Double?>) = SeriesView(values, Graph.stats(values), Graph.segments(values)) }
}

/** one graph as the page draws it: its top, the label of the top, the line under it and what TalkBack reads */
class Chart(val top: Double, val topLabel: String, val line: String, val desc: String)

class ContainerGraphs(val name: String, val cpu: SeriesView, val mem: SeriesView, val cpuChart: Chart, val memChart: Chart)

class GraphsPage(val h: History) {
    private val pct: (Double) -> String = { Format11.pct(it) }
    private val rate: (Double) -> String = { Format11.rate(it) }
    private val bytes: (Double) -> String = { Format.bytes(Math.round(it)) }

    val cpu = SeriesView.of(h.cpu)
    val mem = SeriesView.of(h.mem)
    val rx = SeriesView.of(h.rxBps)
    val tx = SeriesView.of(h.txBps)
    val cpuChart = percentChart(cpu, "CPU use")
    val memChart = percentChart(mem, "Memory use")
    val netTop = Graph.topBytes(maxOf(rx.max, tx.max))
    val netTopLabel = Format11.rate(netTop)
    val netDesc = rx.describe("Network in (received)", h.range, rate) + ". " + tx.describe("Network out (sent)", h.range, rate)
    val rxLine = "In: " + rx.line(rate)
    val txLine = "Out: " + tx.line(rate)

    /** the busiest first (by average CPU; a container with nothing recorded last) */
    val containers: List<ContainerGraphs> = h.containers.map { c ->
        val cs = SeriesView.of(c.cpu); val ms = SeriesView.of(c.memBytes)
        val cpuTop = Graph.top(cs.max, percent = true); val memTop = Graph.topBytes(ms.max)
        ContainerGraphs(c.name, cs, ms, Chart(cpuTop, Format11.pct(cpuTop), cs.line(pct), cs.describe("${c.name} CPU", h.range, pct)),
            Chart(memTop, bytes(memTop), ms.line(bytes), ms.describe("${c.name} memory", h.range, bytes)))
    }.sortedByDescending { it.cpu.stats?.avg ?: -1.0 }

    private fun percentChart(s: SeriesView, label: String): Chart {
        val top = Graph.top(s.max, true)
        return Chart(top, pct(top), s.line(pct), s.describe(label, h.range, pct))
    }
}
