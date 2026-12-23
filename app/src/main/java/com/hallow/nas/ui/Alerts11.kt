// Hallow NAS for Android 1.1 - the alerts centre (agent 1.1's /api/alerts, shared with the PC app and every phone): the open alerts - new
// ones marked, acknowledged ones with who saw them, muted ones - with Acknowledge and Mute on each (and Acknowledge all), the mutes in
// force with Unmute, the last 7 days' history (when each was raised and cleared, who acknowledged it), and this phone's own "agent
// unreachable" times. For an agent 1.0: its alerts as before, with "update the agent".
package com.hallow.nas.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hallow.nas.core.Centre
import com.hallow.nas.core.CentreDays
import com.hallow.nas.core.Format
import com.hallow.nas.core.Format11
import com.hallow.nas.core.MuteRule
import com.hallow.nas.core.Mutes
import com.hallow.nas.core.Occurrence
import com.hallow.nas.core.Reach
import com.hallow.nas.core.Reachability

/** [centre] null until the first answer; [reach] this phone's own unreachable state and history */
data class CentreView(val centre: Centre? = null, val busy: Boolean = false, val error: String? = null, val reach: Reach = Reach(), val working: Boolean = false,
                      /** 1.5: the history shown - the last 7 or 30 days */
                      val days: Int = 7)

private fun levelColorOf(level: String, p: Palette) = when (level) { "info" -> p.blue; "warning" -> p.warn; else -> p.bad }
private fun levelIcon(level: String) = when (level) { "info" -> "circle-info"; "warning" -> "triangle-exclamation"; else -> "circle-exclamation" }

@Composable
fun AlertsCentreScreen(m: Main, v: CentreView, notifyOn: Boolean, notifyBlocked: Boolean, onRetry: () -> Unit, onSettings: () -> Unit,
                       onAlert: (Occurrence) -> Unit, onAckAll: () -> Unit, onUnmute: (MuteRule) -> Unit, onDays: (Int) -> Unit = {}) = Page {
    if (notifyBlocked && notifyOn) Card(alert = true) {
        Row(verticalAlignment = Alignment.CenterVertically) { FaIcon("bell-slash", P.warn, 15.dp); Spacer(Modifier.width(10.dp)); Body("Notifications are off for Hallow NAS in Android's settings", Modifier.weight(1f)) }
        Ghost("Allow notifications", onSettings, color = P.accentText)
    }
    if (v.error != null) Card(alert = true) {
        Row(verticalAlignment = Alignment.CenterVertically) { FaIcon("triangle-exclamation", P.warn, 15.dp); Spacer(Modifier.width(10.dp)); Body(v.error, Modifier.weight(1f)) }
        Ghost("Try again", onRetry, icon = "arrows-rotate", color = P.accentText)
    }
    LocalReachOpen(v.reach, m.now)
    val c = v.centre
    if (c == null) { if (v.error == null) Off(if (v.busy) "Loading alerts..." else "No alerts loaded yet", icon = "bell"); return@Page }

    if (c.open.isEmpty()) {
        Card { Row(verticalAlignment = Alignment.CenterVertically) { Lead("circle-check", P.good, P.good.copy(alpha = 0.16f)); Spacer(Modifier.width(14.dp)); Column { Body("No open alerts"); MutedText("Everything on your NAS looks fine") } } }
    } else {
        val fresh = c.fresh.size
        Section("Open now · " + (if (fresh == 0) "all seen" else "$fresh new"), top = 4, icon = "triangle-exclamation")
        if (c.open.any { it.ack == null }) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SoftButton(if (v.working) "Working..." else "Acknowledge all", onAckAll, icon = "list-check", enabled = !v.working)
        }
        Card { for (o in c.open.sortedWith(compareBy({ rank(it.level) }, { -(it.since ?: 0L) }))) OccurrenceRow(o, c, m.now, onClick = { onAlert(o) }) }
        MutedText("Tap an alert to acknowledge or mute it. Acknowledged and muted alerts don't notify - on any phone.", size = 12)
    }

    if (c.mutes.isNotEmpty()) {
        Section("Muted", icon = "bell-slash")
        Card {
            for (mu in c.mutes) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Lead("bell-slash", P.muted); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Body(muteTitle(mu, c), maxLines = 2)
                    MutedText("Muted " + Mutes.untilWords(mu, m.now) + (mu.by?.let { " · by $it" } ?: ""), maxLines = 2)
                }
                Spacer(Modifier.width(8.dp))
                SoftButton("Unmute", { onUnmute(mu) }, enabled = !v.working)
            }
        }
    }

    val past = c.history.filter { !it.open }
    Section("The last ${v.days} days", icon = "clock-rotate-left")
    Toggle(CentreDays.CHOICES, v.days.toString(), { onDays(CentreDays.of(it)) })   // 1.5
    if (past.isEmpty()) Off(if (v.busy) "Loading..." else "Nothing cleared in the last ${v.days} days")
    else Card { for (o in past.take(CentreDays.shownMax(v.days))) OccurrenceRow(o, c, m.now, onClick = null) }
    LocalReachHistory(v.reach, m.now)
    MutedText(if (notifyOn) "New alerts come as notifications (\"NAS alerts\") - checked about every 30 minutes, and at once while the app is open." else "Notifications are off (Settings).", size = 12)
}

private fun rank(level: String) = when (level) { "critical", "error", "failing" -> 0; "warning" -> 1; else -> 2 }

/** "All container alerts" / the alert's own words when it's listed, else "One alert" */
fun muteTitle(mu: MuteRule, c: Centre): String = if (mu.target.startsWith("kind:")) Mutes.targetWords(mu.target)
    else (c.open + c.history).firstOrNull { it.id == mu.target }?.text?.takeIf { it.isNotBlank() } ?: Mutes.targetWords(mu.target)

@OptIn(ExperimentalLayoutApi::class)
@Composable fun OccurrenceRow(o: Occurrence, c: Centre, now: Long, onClick: (() -> Unit)?) {
    val col = levelColorOf(o.level, P)
    val mod = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).let { if (onClick != null) it.clickable(onClickLabel = "Acknowledge or mute", onClick = onClick) else it }
    Row(mod.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        Lead(levelIcon(o.level), if (o.open) col else P.muted, (if (o.open) col else P.muted).copy(alpha = 0.16f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Body(o.text.ifBlank { "Alert" }, color = if (o.open) P.text else P.soft)
            val times = if (o.open) "Since " + Format.ago(o.since, now)
                else "Raised " + (o.since?.let { Format11.dayClock(it, now) } ?: "-") + (o.cleared?.let { " · cleared " + Format11.dayClock(it, now) } ?: "")
            MutedText(times)
            o.ack?.let { MutedText("Acknowledged by ${it.by}" + (it.at?.let { t -> " " + Format.ago(t, now) } ?: ""), maxLines = 2) }
            if (o.muted || o.open && o.fresh) FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (o.fresh) Badge("New", P.accentText)
                if (o.muted) Badge(c.muteFor(o.id, o.kind)?.let { "Muted " + Mutes.untilWords(it, now) } ?: "Muted", P.muted)
            }
        }
        if (onClick != null) { Spacer(Modifier.width(6.dp)); FaIcon("chevron-right", P.muted, 13.dp, Modifier.padding(top = 12.dp)) }
    }
}

/** this phone's own alert, open now: the agent isn't answering (at the top) */
@Composable fun LocalReachOpen(r: Reach, now: Long) {
    val o = r.open ?: return
    Card(alert = true) {
        Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Lead("plug-circle-xmark", P.bad, P.bad.copy(alpha = 0.16f)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Body("Your NAS's agent isn't answering this phone"); MutedText(Reachability.words(o, now)); MutedText("Clears by itself when it answers again.", size = 12) }
        }
    }
}

/** the times the agent didn't answer this phone in the last 30 days (at the bottom) */
@Composable fun LocalReachHistory(r: Reach, now: Long) {
    if (r.history.isEmpty()) return
    Section("This phone couldn't reach your NAS", icon = "mobile-screen")
    Card {
        for (o in r.history.take(10)) Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Lead("plug-circle-xmark", P.muted, P.muted.copy(alpha = 0.16f)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Body("The agent didn't answer", color = P.soft); MutedText(Format11.dayClock(o.from, now) + " · " + Reachability.words(o, now)) }
        }
    }
}
