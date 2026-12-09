// Hallow NAS for Android 1.1 - small parts the new screens share: a choice sheet (several answers, e.g. how long to mute), a two-way
// toggle (24 hours / 7 days), a -/+ stepper (the warning threshold), the "update the agent" card for an agent 1.0, and a line chart drawn
// with Compose Canvas (nulls are gaps, a second line is dashed so it never depends on colour alone, the words for TalkBack on it).
package com.hallow.nas.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hallow.nas.core.Graph

// ------------------------------------------------------------------ a sheet with several answers
data class Option(val label: String, val icon: String? = null, val danger: Boolean = false, val run: () -> Unit)
data class Choice(val title: String, val text: String?, val options: List<Option>)

/** drawn in the window like AskSheet (so the screenshot tests see it); every answer is a full-width 48 dp row */
@Composable fun ChoiceSheet(c: Choice, done: () -> Unit) =
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null) { done() }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.panel).clickable(remember { MutableInteractionSource() }, null) { }
            .padding(start = 12.dp, end = 12.dp, top = 20.dp, bottom = 10.dp)) {
            Title(c.title, Modifier.padding(horizontal = 8.dp), size = 18)
            if (c.text != null) { Spacer(Modifier.height(6.dp)); Body(c.text, Modifier.padding(horizontal = 8.dp), color = P.soft) }
            Spacer(Modifier.height(10.dp))
            for (o in c.options) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = o.label) { done(); o.run() }.padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val tint = if (o.danger) P.bad else P.text
                if (o.icon != null) { FaIcon(o.icon, if (o.danger) P.bad else P.muted, 15.dp); Spacer(Modifier.width(12.dp)) }
                Text(o.label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Ghost("Cancel", done) }
        }
    }

// ------------------------------------------------------------------ a two-way toggle, 48 dp tall
@Composable fun Toggle(options: List<Pair<String, String>>, value: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.panel).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((id, label) in options) {
            val on = id == value
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(9.dp)).background(if (on) P.accent.copy(alpha = 0.18f) else Color.Transparent)
                .semantics { selected = on; role = Role.Tab }.clickable { onSelect(id) }.padding(horizontal = 8.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (on) P.accentText else P.soft, fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

// ------------------------------------------------------------------ - value +
@Composable fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit, label: String, minusOn: Boolean = true, plusOn: Boolean = true) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("minus", "Lower the $label", onMinus, minusOn)
        Text(value, color = P.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1,
            modifier = Modifier.widthIn(min = 64.dp).semantics { stateDescription = value })
        StepButton("plus", "Raise the $label", onPlus, plusOn)
    }

@Composable private fun StepButton(icon: String, desc: String, onClick: () -> Unit, enabled: Boolean) =
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(P.panelHi).clickable(enabled = enabled, onClickLabel = desc, onClick = onClick), contentAlignment = Alignment.Center) {
        FaIcon(icon, if (enabled) P.text else P.muted, 16.dp, desc = desc)
    }

// ------------------------------------------------------------------ an agent 1.0
const val UPDATE_AGENT = "Update the agent from the Hallow NAS PC app (Phone access) for graphs, storage trends and the alerts centre"

@Composable fun UpdateAgentCard() = Card {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Lead("download", P.blue, P.blue.copy(alpha = 0.16f)); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Body("Your NAS's agent is 1.0"); MutedText(UPDATE_AGENT, size = 13) }
    }
}

// ------------------------------------------------------------------ a line chart
/** one line: its values (null = a gap), colour, and dashed (the second line of a chart, so the two differ by more than colour) */
// 1.3: [segments] worked out once with the page (GraphsPage13.kt), not on every draw
data class ChartLine(val values: List<Double?>, val color: Color, val dashed: Boolean = false, val segments: List<List<Pair<Int, Double>>>? = null)

/** the line colour that reads on the panel in both looks (the orange as text in light: 3:1 and more on white) */
@Composable fun chartColor(): Color = if (P.dark) P.accent else P.accentText

/**
 * [top] the top of the scale (Graph.top), [topLabel] its words; [left] / [right] the time under each end ("24 h ago", "now");
 * [desc] what TalkBack says for the whole chart (Graph.describe) - the drawing itself is decoration.
 */
@Composable fun LineChart(lines: List<ChartLine>, top: Double, topLabel: String, left: String, right: String, desc: String, modifier: Modifier = Modifier, height: Dp = 110.dp) =
    Column(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = desc }) {
        val grid = P.line
        Text(topLabel, color = P.muted, fontSize = 11.sp, maxLines = 1)
        Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 4.dp)) {
            val w = size.width; val h = size.height
            // the scale: top, half way and zero
            for (f in listOf(0f, 0.5f, 1f)) drawLine(grid, Offset(0f, h * f), Offset(w, h * f), strokeWidth = if (f == 1f) 1.5f else 1f,
                pathEffect = if (f == 1f) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            for (l in lines) {
                val n = l.values.size
                if (n == 0) continue
                fun x(i: Int) = if (n == 1) w / 2 else w * i / (n - 1)
                fun y(v: Double) = (h - (v / top).coerceIn(0.0, 1.0) * h).toFloat()
                val stroke = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (l.dashed) PathEffect.dashPathEffect(floatArrayOf(10f, 7f)) else null)
                for (seg in l.segments ?: Graph.segments(l.values)) {
                    if (seg.size == 1) { drawCircle(l.color, radius = 2.4.dp.toPx(), center = Offset(x(seg[0].first), y(seg[0].second))); continue }
                    val p = Path()
                    seg.forEachIndexed { k, (i, v) -> if (k == 0) p.moveTo(x(i), y(v)) else p.lineTo(x(i), y(v)) }
                    drawPath(p, l.color, style = stroke)
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(left, color = P.muted, fontSize = 11.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(right, color = P.muted, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.End)
        }
    }

/** a legend entry: a short solid or dashed line, then its words */
@Composable fun LegendItem(text: String, color: Color, dashed: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.width(22.dp).height(10.dp)) {
        drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(7f, 5f)) else null)
    }
    Spacer(Modifier.width(6.dp))
    Text(text, color = P.soft, fontSize = 12.sp)
}
