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
import androidx.compose.runtime.remember
import com.hallow.nas.core.Chart
import com.hallow.nas.core.GraphsPage
import com.hallow.nas.core.SeriesView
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
    // 1.3: worked out once per answer from your NAS (GraphsPage13.kt), not again on every redraw of the page
    val g = remember(h) { GraphsPage(h) }

    Section("Your NAS", top = 4, icon = "server")
    GraphCard("CPU", "microchip", h, g.cpu, g.cpuChart, main)
    GraphCard("Memory", "memory", h, g.mem, g.memChart, main)
    Card {
        CardHead("wifi", "Network")
        LineChart(listOf(ChartLine(h.rxBps, main, segments = g.rx.segments), ChartLine(h.txBps, second, dashed = true, segments = g.tx.segments)), g.netTop, g.netTopLabel, ago(v.range), "now", g.netDesc)
        FlowRow(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LegendItem("In (received)", main, dashed = false); LegendItem("Out (sent)", second, dashed = true)
        }
        Spacer(Modifier.height(4.dp))
        MutedText(g.rxLine, size = 12)
        MutedText(g.txLine, size = 12)
    }

    Section("Containers", icon = "box-open")
    if (h.containers.isEmpty()) Off("No running containers recorded in ${History.words(v.range)}")
    // the busiest first
    for (c in g.containers) Card {
        // the name as it is (not upper-cased like a card head: container names are long and case matters)
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) { FaIcon("box-open", P.muted, 13.dp); Spacer(Modifier.width(8.dp)); Body(c.name, Modifier.weight(1f), maxLines = 2) }
        MutedText("CPU (of the whole NAS)", size = 12, color = P.soft)
        LineChart(listOf(ChartLine(c.cpu.values, main, segments = c.cpu.segments)), c.cpuChart.top, c.cpuChart.topLabel, ago(v.range), "now", c.cpuChart.desc, height = 70.dp)
        MutedText(c.cpuChart.line, size = 12)
        Spacer(Modifier.height(10.dp))
        MutedText("Memory", size = 12, color = P.soft)
        LineChart(listOf(ChartLine(c.mem.values, main, segments = c.mem.segments)), c.memChart.top, c.memChart.topLabel, ago(v.range), "now", c.memChart.desc, height = 70.dp)
        MutedText(c.memChart.line, size = 12)
    }
    MutedText("Averages of what the agent saw every minute: five-minute ones for 24 hours, hourly ones for 7 days. A gap is a time it saw nothing.", size = 12)
}

@Composable private fun GraphCard(title: String, icon: String, h: History, s: SeriesView, c: Chart, color: androidx.compose.ui.graphics.Color) = Card {
    CardHead(icon, title)
    LineChart(listOf(ChartLine(s.values, color, segments = s.segments)), c.top, c.topLabel, ago(h.range), "now", c.desc)
    MutedText(c.line, size = 12)
}
