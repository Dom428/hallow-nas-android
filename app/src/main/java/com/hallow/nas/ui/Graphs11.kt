// Hallow NAS for Android 1.1 - Graphs: the NAS's CPU, memory and network and each running container's CPU and memory over the last
// 24 hours or 7 days (agent 1.1's /api/history). Each graph also says its lowest, average, highest and latest value in words, under it
// and for TalkBack; a gap in a line is a time the agent saw nothing.
package com.hallow.nas.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hallow.nas.core.Format
import com.hallow.nas.core.Format11
import com.hallow.nas.core.Graph
import com.hallow.nas.core.History

/** [history] null until the first answer; [error] the last try's problem in words; [old] an agent 1.0 (no history) */
data class GraphsView(val range: String = History.DAY, val history: History? = null, val busy: Boolean = false, val error: String? = null, val old: Boolean = false)

private fun ago(range: String) = if (range == History.WEEK) "7 days ago" else "24 h ago"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GraphsScreen(v: GraphsView, onRange: (String) -> Unit, onRetry: () -> Unit) = Page {
    if (v.old) { UpdateAgentCard(); return@Page }
    Toggle(listOf(History.DAY to "24 hours", History.WEEK to "7 days"), v.range, onRange)
    val h = v.history
    if (v.error != null) Card(alert = true) {
        Row(verticalAlignment = Alignment.CenterVertically) { FaIcon("triangle-exclamation", P.warn, 15.dp); Spacer(Modifier.width(10.dp)); Body(v.error, Modifier.weight(1f)) }
        Ghost("Try again", onRetry, icon = "arrows-rotate", color = P.accentText)
    }
    if (h == null || h.range != v.range) { if (v.error == null) Off(if (v.busy) "Loading the graphs..." else "No graphs yet", icon = "chart-line"); return@Page }
    if (h.empty) Off("Your NAS's agent started keeping these recently - the graphs fill in over the next hours.", icon = "hourglass-half")
    val main = chartColor(); val second = P.blue
    val pct: (Double) -> String = { Format11.pct(it) }

    Section("Your NAS", top = 4, icon = "server")
    GraphCard("CPU", "microchip", h, listOf(ChartLine(h.cpu, main)), percent = true, fmt = pct, label = "CPU use")
    GraphCard("Memory", "memory", h, listOf(ChartLine(h.mem, main)), percent = true, fmt = pct, label = "Memory use")
    Card {
        CardHead("wifi", "Network")
        val top = Graph.topBytes(maxOf(h.rxBps.filterNotNull().maxOrNull() ?: 0.0, h.txBps.filterNotNull().maxOrNull() ?: 0.0))
        val rate: (Double) -> String = { Format11.rate(it) }
        LineChart(listOf(ChartLine(h.rxBps, main), ChartLine(h.txBps, second, dashed = true)), top, Format11.rate(top), ago(v.range), "now",
            Graph.describe("Network in (received)", v.range, h.rxBps, rate) + ". " + Graph.describe("Network out (sent)", v.range, h.txBps, rate))
        FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LegendItem("In (received)", main, dashed = false); LegendItem("Out (sent)", second, dashed = true)
        }
        Spacer(Modifier.height(4.dp))
        MutedText("In: " + Graph.line(h.rxBps, rate), size = 12)
        MutedText("Out: " + Graph.line(h.txBps, rate), size = 12)
    }

    Section("Containers", icon = "box-open")
    if (h.containers.isEmpty()) Off("No running containers recorded in ${History.words(v.range)}")
    // the busiest first
    for (c in h.containers.sortedByDescending { Graph.stats(it.cpu)?.avg ?: -1.0 }) Card {
        // the name as it is (not upper-cased like a card head: container names are long and case matters)
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { FaIcon("box-open", P.muted, 13.dp); Spacer(Modifier.width(8.dp)); Body(c.name, Modifier.weight(1f), maxLines = 2) }
        val cpuTop = Graph.top(c.cpu.filterNotNull().maxOrNull() ?: 0.0, percent = true)
        MutedText("CPU (of the whole NAS)", size = 12, color = P.soft)
        LineChart(listOf(ChartLine(c.cpu, main)), cpuTop, Format11.pct(cpuTop), ago(v.range), "now", Graph.describe("${c.name} CPU", v.range, c.cpu, pct), height = 70.dp)
        MutedText(Graph.line(c.cpu, pct), size = 12)
        Spacer(Modifier.height(10.dp))
        val memTop = Graph.topBytes(c.memBytes.filterNotNull().maxOrNull() ?: 0.0)
        val bytes: (Double) -> String = { Format.bytes(Math.round(it)) }
        MutedText("Memory", size = 12, color = P.soft)
        LineChart(listOf(ChartLine(c.memBytes, main)), memTop, bytes(memTop), ago(v.range), "now", Graph.describe("${c.name} memory", v.range, c.memBytes, bytes), height = 70.dp)
        MutedText(Graph.line(c.memBytes, bytes), size = 12)
    }
    MutedText("Averages of what the agent saw every minute: five-minute ones for 24 hours, hourly ones for 7 days. A gap is a time it saw nothing.", size = 12)
}

@Composable private fun GraphCard(title: String, icon: String, h: History, lines: List<ChartLine>, percent: Boolean, fmt: (Double) -> String, label: String) = Card {
    CardHead(icon, title)
    val values = lines.first().values
    val top = Graph.top(values.filterNotNull().maxOrNull() ?: 0.0, percent)
    LineChart(lines, top, fmt(top), ago(h.range), "now", Graph.describe(label, h.range, values, fmt))
    MutedText(Graph.line(values, fmt), size = 12)
}
