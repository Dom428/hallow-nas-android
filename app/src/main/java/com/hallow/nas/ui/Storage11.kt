// Hallow NAS for Android 1.1 - Storage: each volume and shared folder (agent 1.1's /api/storage) - how full, a small line of the last 30
// days, "Full around 12 Mar" (or "Not filling up" / "Not enough history yet"), "Warning at 85% around 3 Feb" - and the warning threshold
// itself, shared with the PC app and every phone: changed with - / +, then Save asks first.
package com.hallow.nas.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hallow.nas.core.Format
import com.hallow.nas.core.StorageInfo
import com.hallow.nas.core.StorageItem
import com.hallow.nas.core.StorageWords
import com.hallow.nas.core.Threshold

/** [draft] the threshold being changed (null: not changing it); [saving] the PUT is on its way */
data class StorageView(val info: StorageInfo? = null, val busy: Boolean = false, val error: String? = null, val draft: Int? = null, val saving: Boolean = false, val old: Boolean = false)

@Composable
fun StorageScreen(v: StorageView, now: Long, onDraft: (Int?) -> Unit, onSave: (Int) -> Unit, onRetry: () -> Unit) = Page {
    if (v.old) { UpdateAgentCard(); return@Page }
    if (v.error != null) Card(alert = true) {
        Row(verticalAlignment = Alignment.CenterVertically) { FaIcon("triangle-exclamation", P.warn, 15.dp); Spacer(Modifier.width(10.dp)); Body(v.error, Modifier.weight(1f)) }
        Ghost("Try again", onRetry, icon = "arrows-rotate", color = P.accentText)
    }
    val info = v.info ?: run { if (v.error == null) Off(if (v.busy) "Loading storage..." else "No storage details yet", icon = "hard-drive"); return@Page }

    // the warning threshold
    Card {
        CardHead("bell", "Warning threshold")
        val d = v.draft
        if (d == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Body("Warn at ${info.fullPercent}% full")
                    MutedText("And when a volume will be full within ${info.soonDays} days at its growth. Shared with the PC app and your other phones.", size = 12)
                }
                Spacer(Modifier.width(8.dp))
                SoftButton("Change", { onDraft(info.fullPercent) }, icon = "gear", modifier = Modifier.semantics { contentDescription = "Change the warning threshold" })
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Body("Warn at", Modifier.weight(1f))
                Stepper("$d%", { onDraft(Threshold.step(d, -1)) }, { onDraft(Threshold.step(d, 1)) }, "warning threshold", minusOn = d > Threshold.MIN, plusOn = d < Threshold.MAX)
            }
            MutedText("A whole percent from ${Threshold.MIN} to ${Threshold.MAX}. Your NAS, the PC app and your other phones all use it.", size = 12)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Ghost("Cancel", { onDraft(null) })
                Spacer(Modifier.width(6.dp))
                SoftButton(if (v.saving) "Saving..." else "Save", { onSave(d) }, icon = "floppy-disk", enabled = !v.saving && d != info.fullPercent, color = if (d != info.fullPercent) P.accentText else null)
            }
        }
    }

    val (vols, folders) = info.items.partition { !it.folder }
    if (info.items.isEmpty()) Off("Your NAS's agent hasn't measured any volumes yet")
    if (vols.isNotEmpty()) { Section("Volumes", top = 8, icon = "hard-drive"); for (i in vols) StorageCard(i, info.fullPercent, now) }
    if (folders.isNotEmpty()) {
        Section("Shared folders", icon = "folder")
        for (i in folders) StorageCard(i, info.fullPercent, now)
        info.foldersMeasuredAt?.let { MutedText("Folders measured " + Format.ago(it, now) + " (sizes only - no file is opened)", size = 12) }
    }
    MutedText("\"Full around\" is a straight line through the last 30 days - a guess, not a promise.", size = 12)
}

@Composable fun StorageCard(i: StorageItem, fullPercent: Int, now: Long) = Card(Modifier.clearAndSetSemantics { contentDescription = StorageWords.describe(i, fullPercent, now) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Lead(if (i.folder) "folder" else "hard-drive", P.soft)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Body(i.name, maxLines = 2)
            MutedText(if (i.totalBytes != null && i.totalBytes > 0) "${Format.bytes(i.usedBytes)} of ${Format.bytes(i.totalBytes)}" + (if (i.folder) " (its volume)" else "") else "${Format.bytes(i.usedBytes)} used", maxLines = 2)
        }
        if (i.totalBytes != null && i.totalBytes > 0) { Spacer(Modifier.width(8.dp)); Big("${Math.round(i.fraction * 100)}%", size = 18) }
    }
    if (i.totalBytes != null && i.totalBytes > 0) {
        Spacer(Modifier.height(8.dp))
        val f = i.fraction
        Bar(f.toFloat(), color = when { f * 100 >= fullPercent -> P.bad; f * 100 >= fullPercent - 10 -> P.warn; else -> P.accent })
    }
    if (i.points.size >= 2) { Spacer(Modifier.height(10.dp)); Sparkline(i.points, i.totalBytes); MutedText("The last 30 days", size = 11) }
    Spacer(Modifier.height(8.dp))
    val full = StorageWords.full(i, now)
    val soon = i.fullAt != null
    Row(verticalAlignment = Alignment.CenterVertically) {
        FaIcon(if (soon) "arrow-trend-up" else "chart-line", if (soon) P.warn else P.muted, 13.dp); Spacer(Modifier.width(8.dp))
        Body(full, color = if (soon) P.text else P.soft)
    }
    StorageWords.growth(i)?.let { MutedText(it, Modifier.padding(start = 21.dp)) }
    StorageWords.warn(i, fullPercent, now)?.let { MutedText(it, Modifier.padding(start = 21.dp), color = if (it.startsWith("Over")) P.warn else P.muted) }
    if (i.partial) MutedText("Measured in part - it has very many files", Modifier.padding(start = 21.dp, top = 2.dp))
}

/** used space over the last 30 days, from its lowest; the height is at least 5% of the volume, so a few megabytes never look like a climb */
@Composable fun Sparkline(points: List<Pair<Long, Long>>, totalBytes: Long?) {
    val color = chartColor(); val base = P.line
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val t0 = points.first().first; val t1 = points.last().first
        val lo = points.minOf { it.second }.toDouble(); val hi = maxOf(points.maxOf { it.second }.toDouble(), lo + (totalBytes ?: 0) * 0.05)
        val w = size.width; val h = size.height; val pad = 3.dp.toPx()
        fun x(t: Long) = if (t1 == t0) w / 2 else (w * (t - t0) / (t1 - t0).toDouble()).toFloat()
        fun y(u: Long) = if (hi == lo) h / 2 else (h - pad - (u - lo) / (hi - lo) * (h - 2 * pad)).toFloat()
        drawLine(base, Offset(0f, h - 0.5f), Offset(w, h - 0.5f), strokeWidth = 1f)
        val p = Path()
        points.forEachIndexed { k, (t, u) -> if (k == 0) p.moveTo(x(t), y(u)) else p.lineTo(x(t), y(u)) }
        drawPath(p, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
