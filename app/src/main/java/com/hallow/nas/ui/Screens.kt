// Hallow NAS for Android - the screens: pairing, the lock, Overview (storage, drives, the NAS itself, Hallow services), Containers and a
// container's details (actions, each confirmed, and its logs), Alerts, Backups and Settings. Plain composables over plain data.
package com.hallow.nas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hallow.nas.core.Actions
import com.hallow.nas.core.Address
import com.hallow.nas.core.Alert
import com.hallow.nas.core.Container
import com.hallow.nas.core.Format
import com.hallow.nas.core.Status
import com.hallow.nas.core.Allowed
import com.hallow.nas.core.Find
import com.hallow.nas.core.StopWords

// ------------------------------------------------------------------ pairing
data class PairForm(val home: String = "", val tunnel: String = "", val name: String = "", val code: String = "", val error: String? = null, val busy: Boolean = false, val again: Boolean = false,
                    /** 1.5: what forgetting the NAS came to (shown at the top) */
                    val note: String? = null, val noteOk: Boolean = true)

@Composable
fun PairScreen(f: PairForm, onChange: (PairForm) -> Unit, onPair: () -> Unit, onCancel: (() -> Unit)? = null) =
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        if (onCancel != null) Row(Modifier.padding(start = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) { IconAction("arrow-left", "Back", onCancel, tint = P.text); Title("Pair again", size = 20) }
        Page {
            if (onCancel == null) {
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Lead("server", P.onAccent, P.accent, 44); Spacer(Modifier.width(14.dp))
                    Column { Row { Text("HALLOW", color = P.accentText, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text(" NAS", color = P.text, fontSize = 20.sp) }; MutedText("Your NAS, on your phone") }
                }
                Spacer(Modifier.height(4.dp))
            }
            if (f.note != null) Card { Row(verticalAlignment = Alignment.Top) { FaIcon(if (f.noteOk) "circle-check" else "triangle-exclamation", if (f.noteOk) P.good else P.warn, 15.dp, Modifier.padding(top = 2.dp)); Spacer(Modifier.width(10.dp)); Body(f.note, Modifier.weight(1f)) } }   // 1.5
            Title("Pair with your NAS", size = 22)
            MutedText("Open Hallow NAS on your PC - its phone access shows an 8-digit pairing code for 10 minutes (or read it in the agent's log: docker logs hallow-nas-agent).", size = 13)
            Section("Address", top = 4, icon = "link")
            Field(f.home, { onChange(f.copy(home = it, error = null)) }, "Home address (like 192.168.1.20:8095)", keyboard = KeyboardType.Uri)
            Field(f.tunnel, { onChange(f.copy(tunnel = it, error = null)) }, "Tunnel address (like nas.example.com)", keyboard = KeyboardType.Uri)
            MutedText("One is enough; with both, the phone uses whichever answers - home on your Wi-Fi, the tunnel when you're out.", size = 12)
            if (Address.normalize(f.home)?.let { Address.isPlainHttp(it) } == true)
                MutedText("The home address is plain http - fine on your own network: every request is signed with a key that never leaves this phone, and nothing secret is sent.", size = 12, color = P.soft)
            Section("This phone", top = 8, icon = "mobile-screen")
            Field(f.name, { onChange(f.copy(name = it, error = null)) }, "Phone name (shown on your PC)")
            Field(f.code, { onChange(f.copy(code = it.filter { c -> c.isDigit() || c == ' ' || c == '-' }.take(10), error = null)) }, "8-digit code", keyboard = KeyboardType.Number)
            if (f.error != null) Card(alert = true) { Row(verticalAlignment = Alignment.CenterVertically) { FaIcon("triangle-exclamation", P.warn, 15.dp); Spacer(Modifier.width(10.dp)); Body(f.error, color = P.text) } }
            AccentButton(if (f.busy) "Pairing..." else "Pair", onPair, Modifier.fillMaxWidth(), enabled = !f.busy, icon = "key")
            MutedText("A new key is made in this phone's secure hardware for your NAS. It can't be copied off the phone; your NAS only gets its public half.", size = 12)
        }
    }

// ------------------------------------------------------------------ lock
@Composable
fun LockScreen(canAuth: Boolean, error: String?, onUnlock: () -> Unit, onSettings: () -> Unit) =
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Lead("lock", P.accentText, P.panelHi, 72)
        Spacer(Modifier.height(18.dp))
        Title("Hallow NAS is locked", size = 22)
        Spacer(Modifier.height(6.dp))
        Text(if (canAuth) "Unlock with your fingerprint, face or the phone's screen lock." else "Set a screen lock on this phone (PIN, pattern or password) to use Hallow NAS - it keeps your NAS's details behind it.",
            color = P.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp))
        if (error != null) { Spacer(Modifier.height(12.dp)); Text(error, color = P.warn, fontSize = 14.sp, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(22.dp))
        if (canAuth) AccentButton("Unlock", onUnlock, icon = "fingerprint") else AccentButton("Open security settings", onSettings, icon = "shield-halved")
    }

// ------------------------------------------------------------------ overview
/** [link] "connected" / "trying" / "offline" / "unpaired" */
data class Main(val status: Status?, val link: String, val lastOk: Long?, val now: Long, val server: String)

private fun levelColor(level: String, p: Palette) = when (level) { "info" -> p.blue; "warning" -> p.warn; else -> p.bad }

@Composable
fun Headline(m: Main, onRetry: () -> Unit, onRepair: () -> Unit) {
    val s = m.status
    val (icon, color, words) = when {
        m.link == "unpaired" -> Triple("link-slash", P.bad, "Pair this phone again")
        m.link == "offline" && s == null -> Triple("plug", P.bad, "Can't reach your NAS")
        s == null -> Triple("hourglass-half", P.muted, "Checking...")
        s.attention.isNotEmpty() -> Triple("triangle-exclamation", P.warn, if (s.attention.size == 1) "1 alert" else "${s.attention.size} alerts")
        else -> Triple("circle-check", P.good, "Healthy")
    }
    Card(alert = m.link == "offline" || m.link == "unpaired") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Lead(icon, color, color.copy(alpha = 0.16f), 44); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Title(words, size = 22)
                MutedText(when (m.link) {
                    "offline" -> "Last answered " + Format.ago(m.lastOk, m.now) + " - check the phone's connection, or that the agent is running"
                    "unpaired" -> "Your NAS doesn't know this phone any more (removed on your PC?)"
                    else -> "Checked " + Format.ago(m.lastOk, m.now) + (s?.version?.takeIf { it.isNotEmpty() }?.let { " · agent $it" } ?: "")
                }, maxLines = 3)
            }
        }
        if (m.link == "offline") Row(Modifier.padding(top = 8.dp)) { SoftButton("Try again", onRetry, icon = "arrows-rotate") }
        if (m.link == "unpaired") Row(Modifier.padding(top = 8.dp)) { SoftButton("Pair again", onRepair, icon = "key") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(m: Main, onRetry: () -> Unit = {}, onRepair: () -> Unit = {}, onAlerts: () -> Unit = {}, onStorage: (() -> Unit)? = null, onGraphs: (() -> Unit)? = null) = Page {
    Headline(m, onRetry, onRepair)
    val s = m.status ?: return@Page
    if (s.attention.isNotEmpty()) Card {
        for (a in s.attention.take(3)) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            FaIcon("circle-exclamation", levelColor(a.level, P), 14.dp); Spacer(Modifier.width(10.dp)); Body(a.text, Modifier.weight(1f), maxLines = 2)
        }
        Ghost("See all alerts", onAlerts, icon = "bell", color = P.accentText)
    }
    Section("Storage", icon = "hard-drive")
    if (s.volumes.isEmpty()) Off("Your NAS didn't list any volumes")
    else Card {
        s.volumes.forEachIndexed { i, v ->
            if (i > 0) Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Body(v.name, Modifier.weight(1f), maxLines = 1)
                MutedText("${Format.bytes(v.usedBytes)} of ${Format.bytes(v.totalBytes)}", maxLines = 1)
            }
            Spacer(Modifier.height(6.dp))
            Bar(v.fraction.toFloat(), color = when { v.fraction >= 0.9 -> P.bad; v.fraction >= 0.8 -> P.warn; else -> P.accent })
            Spacer(Modifier.height(4.dp))
            MutedText("${Math.round(v.fraction * 100)}% used · ${Format.bytes(v.totalBytes - v.usedBytes)} free" +
                (v.fullAt?.takeIf { it > m.now }?.let { " · full around " + com.hallow.nas.core.Format11.day(it, m.now) } ?: ""), size = 11)
        }
        if (onStorage != null) Ghost("Storage trends and warning", onStorage, icon = "chart-line", color = P.accentText)
    }
    if (s.drives.isNotEmpty()) {
        Section("Drives", icon = "hard-drive")
        Card {
            for (d in s.drives) ListRow("hard-drive", d.name, listOfNotNull(d.model, d.temp?.let { Format.temp(it) }).joinToString(" · ").ifEmpty { null }) {
                val (t, c) = when (d.health) { "ok" -> "OK" to P.good; "warning" -> "Warning" to P.warn; "failing" -> "Failing" to P.bad; else -> "Unknown" to P.muted }
                Badge(t, c)
            }
        }
    }
    Section("Your NAS", icon = "server")
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 2) {
        Stat("microchip", "CPU", Format.percent(s.host.cpu), s.host.cpu?.let { Format.fraction(it).toFloat() }, Modifier.weight(1f))
        Stat("memory", "Memory", Format.percent(s.host.mem), s.host.mem?.let { Format.fraction(it).toFloat() }, Modifier.weight(1f))
        Stat("temperature-half", "Temperature", Format.temp(s.host.temp), null, Modifier.weight(1f))
        Stat("clock", "Up for", Format.uptime(s.host.uptimeSec), null, Modifier.weight(1f))
    }
    if (onGraphs != null) SoftButton("Graphs: 24 hours, 7 days", onGraphs, Modifier.fillMaxWidth(), icon = "chart-line")
    Section("Hallow services", icon = "server")
    if (s.services.isEmpty()) Off("No Hallow services on this NAS")
    else Card {
        for (v in s.services) ListRow("server", v.name, when {
            v.version == null -> "Version unknown"
            v.updateAvailable -> "${v.version} · ${v.latest} is out (update it from your PC)"
            else -> "${v.version} · up to date"
        }, tint = if (v.healthy == false) P.bad else P.soft) {
            when (v.healthy) { true -> Badge("Healthy", P.good); false -> Badge("Down", P.bad); null -> Badge("Unknown", P.muted) }
        }
    }
}

@Composable fun Stat(icon: String, label: String, value: String, fraction: Float?, modifier: Modifier = Modifier) =
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(P.panel).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { FaIcon(icon, P.muted, 12.dp); Spacer(Modifier.width(7.dp)); MutedText(label.uppercase(), size = 11, maxLines = 1) }
        Spacer(Modifier.height(4.dp))
        Big(value, size = 20)
        if (fraction != null) { Spacer(Modifier.height(6.dp)); Bar(fraction, color = if (fraction >= 0.9f) P.bad else if (fraction >= 0.8f) P.warn else P.accent) }
    }

// ------------------------------------------------------------------ containers
@Composable fun stateBadge(c: Container) {
    val h = c.health?.lowercase()
    when {
        c.running && h == "unhealthy" -> Badge("Unhealthy", P.bad)
        c.running && h == "starting" -> Badge("Starting", P.warn)
        c.running -> Badge("Running", P.good)
        c.state.equals("restarting", true) -> Badge("Restarting", P.warn)
        c.state.equals("paused", true) -> Badge("Paused", P.muted)
        c.state.equals("exited", true) || c.state.equals("dead", true) -> Badge("Stopped", P.bad)
        else -> Badge(c.state.replaceFirstChar { it.uppercase() }, P.muted)
    }
}

/** 1.5: the Containers tab's search and filter */
data class FindView(val filter: String = Find.ALL, val query: String = "")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContainersScreen(m: Main, onOpen: (String) -> Unit, onRetry: () -> Unit = {}, find: FindView = FindView(), onFind: (FindView) -> Unit = {}) = Page {
    val s = m.status
    if (s == null) { Headline(m, onRetry, {}); return@Page }
    val all = s.containers
    val updates = all.count { it.updateAvailable == true }
    MutedText("${all.size} containers · ${all.count { it.running }} running" + (if (updates > 0) " · $updates with an update" else ""), size = 13)
    if (all.isEmpty()) { Off("Your NAS didn't list any containers"); return@Page }
    // 1.5: search (from 6 containers) and the quiet filters with their counts
    if (all.size >= Find.SEARCH_FROM) Field(find.query, { onFind(find.copy(query = it)) }, "Search by name or image", imeSearch = {})
    val counts = Find.counts(all)
    if (all.size >= 2) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((id, label) in Find.shown(counts, find.filter)) Pill(if (id == Find.ALL) label else "$label ${counts[id] ?: 0}", find.filter == id) { onFind(find.copy(filter = id)) }
    }
    val list = Find.apply(all, find.filter, find.query)
    if (list.size != all.size) Row(verticalAlignment = Alignment.CenterVertically) {
        MutedText(Find.summary(list.size, all.size, find.filter, find.query), Modifier.weight(1f), size = 13)
        Ghost("Show all", { onFind(FindView()) }, icon = "xmark", color = P.accentText)
    }
    if (list.isEmpty()) return@Page
    val (hallow, other) = list.partition { it.hallow }
    for ((label, part) in listOf("Hallow" to hallow, "Other containers" to other)) {
        if (part.isEmpty()) continue
        Section(label, top = 8, icon = "box-open")
        Card {
            for (c in part) ListRow("box-open", c.name, listOfNotNull(c.image, if (c.updateAvailable == true) "Update available" else null, StopWords.short(c)).joinToString("\n"),
                onClick = { onOpen(c.name) }, tint = if (c.running) P.soft else P.muted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (c.protected || c.self) { FaIcon("lock", P.muted, 12.dp, desc = "Protected"); Spacer(Modifier.width(6.dp)) }
                    stateBadge(c)
                }
            }
        }
    }
}

/** [readOnly] the agent said its .env keeps it read-only (it refuses every action but checking for an update) */
data class Detail(val name: String, val container: Container?, val logs: String?, val logsBusy: Boolean = false, val busy: String? = null, val message: String? = null, val refused: Boolean = false,
                  val readOnly: Boolean = false)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContainerScreen(d: Detail, now: Long, onAction: (String) -> Unit, onLogs: () -> Unit, onLive: (() -> Unit)? = null) = Page {
    val c = d.container
    if (c == null) { Off("Your NAS doesn't list this container any more"); return@Page }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Lead("box-open", P.soft); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) { Body(c.image, maxLines = 3); MutedText(listOfNotNull(if (c.hallow) "Hallow" else null, c.health?.let { "health: $it" }).joinToString(" · ").ifEmpty { "No health check" }) }
            stateBadge(c)
        }
        val started = c.startedAt?.let { com.hallow.nas.core.Status.time(it) }
        if (started != null && c.running) MutedText("Started " + Format.ago(started, now), Modifier.padding(top = 6.dp))
        when (c.updateAvailable) {
            true -> MutedText("An update is available for its image", Modifier.padding(top = 4.dp), color = P.accentText)
            false -> MutedText("Its image is up to date", Modifier.padding(top = 4.dp))
            null -> {}
        }
        // 1.5: why it isn't running, from its exit code and the out-of-memory flag the agent sends
        StopWords.of(c)?.let { MutedText(it, Modifier.padding(top = 6.dp), color = if (StopWords.short(c) != null) P.warn else P.muted) }
    }
    if (d.message != null) Card(alert = d.refused) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FaIcon(if (d.refused) "ban" else "circle-check", if (d.refused) P.warn else P.good, 15.dp); Spacer(Modifier.width(10.dp)); Body(d.message, Modifier.weight(1f))
        }
    }
    Section("Actions", top = 8, icon = "power-off")
    // 1.5: only what your NAS will do - the rest isn't offered, with one line on why
    val acts = Allowed.actions(c, d.readOnly)
    Allowed.why(c, d.readOnly)?.let { why -> Row(verticalAlignment = Alignment.Top) {
        FaIcon(if (c.protected || c.self) "lock" else "shield-halved", P.muted, 13.dp, Modifier.padding(top = 2.dp)); Spacer(Modifier.width(8.dp))
        MutedText(why, Modifier.weight(1f))
    } }
    val main = Allowed.canUpdate(c, d.readOnly)
    if (main) AccentButton(if (d.busy == "update") "Updating..." else "Update", { onAction("update") }, Modifier.fillMaxWidth(), enabled = d.busy == null, icon = "download")
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (a in acts) {
            if (main && a == "update") continue
            val icon = when (a) { "restart" -> "rotate"; "stop" -> "circle-stop"; "start" -> "circle-play"; "check-update" -> "magnifying-glass"; "update" -> "download"; else -> "rotate-left" }
            SoftButton(if (d.busy == a) "Working..." else Actions.label(a), { onAction(a) }, icon = icon, enabled = d.busy == null)
        }
    }
    Section("Logs", top = 8, icon = "file-lines")
    if (onLive != null) Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MutedText("New lines as they come, search and copy (tokens and keys are masked by your NAS)", Modifier.weight(1f), size = 12)
        }
        SoftButton("Open the live log", onLive, Modifier.fillMaxWidth().padding(top = 8.dp), icon = "terminal")
    } else Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MutedText("The last 200 lines (tokens and keys are masked by your NAS)", Modifier.weight(1f), size = 12)
            IconAction("arrows-rotate", "Load the logs again", onLogs)
        }
        when {
            d.logsBusy -> MutedText("Loading...")
            d.logs == null -> Ghost("Show the logs", onLogs, icon = "terminal", color = P.accentText)
            d.logs.isBlank() -> MutedText("No log lines")
            else -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(P.panelHi).horizontalScroll(rememberScrollState()).padding(10.dp)) {
                Text(d.logs.lines().takeLast(200).joinToString("\n"), color = P.text, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace, softWrap = false)
            }
        }
    }
}

// ------------------------------------------------------------------ alerts
@Composable
fun AlertsScreen(m: Main, notifyOn: Boolean, notifyBlocked: Boolean, onRetry: () -> Unit = {}, onSettings: () -> Unit = {},
                 /** 1.1 with an agent 1.0: "update the agent", and this phone's own unreachable times */ old: Boolean = false, reach: com.hallow.nas.core.Reach? = null) = Page {
    if (reach != null) LocalReachOpen(reach, m.now)
    val s = m.status
    if (s == null) { Headline(m, onRetry, {}); return@Page }
    if (old) UpdateAgentCard()
    if (notifyBlocked && notifyOn) Card(alert = true) {
        Row(verticalAlignment = Alignment.CenterVertically) { FaIcon("bell-slash", P.warn, 15.dp); Spacer(Modifier.width(10.dp)); Body("Notifications are off for Hallow NAS in Android's settings", Modifier.weight(1f)) }
        Ghost("Allow notifications", onSettings, color = P.accentText)
    }
    if (s.alerts.isEmpty()) {
        Card { Row(verticalAlignment = Alignment.CenterVertically) { Lead("circle-check", P.good, P.good.copy(alpha = 0.16f)); Spacer(Modifier.width(14.dp)); Column { Body("No alerts"); MutedText("Everything on your NAS looks fine") } } }
    } else {
        val (need, info) = s.alerts.partition { it.level != "info" }
        if (need.isNotEmpty()) { Section("Needs a look", top = 4, icon = "triangle-exclamation"); Card { for (a in need) AlertRow(a, m.now) } }
        if (info.isNotEmpty()) { Section("For your information", top = 8, icon = "circle-info"); Card { for (a in info) AlertRow(a, m.now) } }
    }
    if (reach != null) LocalReachHistory(reach, m.now)
    MutedText(if (notifyOn) "New alerts come as notifications (\"NAS alerts\") - checked about every 30 minutes, and at once while the app is open." else "Notifications are off (Settings).", size = 12)
}

@Composable fun AlertRow(a: Alert, now: Long) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
        val c = levelColor(a.level, P)
        Lead(when (a.level) { "info" -> "circle-info"; "warning" -> "triangle-exclamation"; else -> "circle-exclamation" }, c, c.copy(alpha = 0.16f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Body(a.text.ifBlank { "Alert" }); MutedText("Since " + Format.ago(a.since, now)) }
    }

// ------------------------------------------------------------------ backups
@Composable
fun BackupsScreen(m: Main, onRetry: () -> Unit = {}) = Page {
    val s = m.status
    if (s == null) { Headline(m, onRetry, {}); return@Page }
    if (s.backups.isEmpty()) { Off("No backup folders are set up in the agent's settings (.env) - add them on the NAS to see them here"); return@Page }
    val overdue = s.alerts.filter { it.kind.contains("backup", true) }
    if (overdue.isNotEmpty()) Card(alert = true) { for (a in overdue) Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) { FaIcon("triangle-exclamation", P.warn, 14.dp); Spacer(Modifier.width(10.dp)); Body(a.text, Modifier.weight(1f)) } }
    Card {
        for (b in s.backups) ListRow("box-archive", b.kind.replaceFirstChar { it.uppercase() }, "Last written " + Format.ago(b.lastWrite, m.now)) {
            Text(Format.bytes(b.sizeBytes), color = P.soft, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, textAlign = TextAlign.End)
        }
    }
    MutedText("Your NAS reports only when each backup folder was last written and its size - never what's in it.", size = 12)
}

// ------------------------------------------------------------------ settings
data class SettingsView(val home: String, val tunnel: String, val answered: String?, val deviceName: String, val pairedAt: Long?, val notify: Boolean, val notifyInfo: Boolean,
                        val notifyBlocked: Boolean, val version: String, val now: Long, val error: String? = null,
                        /** 1.2: Tell me when an update is ready (Hallow Hub) */
                        val updatePopup: Boolean = true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(v: SettingsView, onHome: (String) -> Unit, onTunnel: (String) -> Unit, onSave: () -> Unit, onNotify: (Boolean) -> Unit, onNotifyInfo: (Boolean) -> Unit,
                   onAllow: () -> Unit, onRepair: () -> Unit, onForget: () -> Unit, onUpdatePopup: (Boolean) -> Unit = {}) = Page {
    Section("Addresses", top = 4, icon = "link")
    Card {
        Field(v.home, onHome, "Home address", keyboard = KeyboardType.Uri)
        Spacer(Modifier.height(8.dp))
        Field(v.tunnel, onTunnel, "Tunnel address", keyboard = KeyboardType.Uri)
        if (v.error != null) MutedText(v.error, Modifier.padding(top = 6.dp), color = P.warn)
        MutedText(if (v.answered != null) "Answered last: " + (if (v.answered == "home") "the home address" else "the tunnel address") else "Not reached yet", Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 8.dp)) { SoftButton("Save addresses", onSave, icon = "floppy-disk") }
    }
    Section("Notifications", icon = "bell")
    Card {
        SwitchRow("NAS alerts", "A volume nearly full, a drive warning, a container down, a backup overdue. Never a file, folder or container name.", v.notify, icon = "bell") { onNotify(it) }
        SwitchRow("Updates too", "When an image update is available", v.notifyInfo, icon = "download", enabled = v.notify) { onNotifyInfo(it) }
        if (v.notifyBlocked && v.notify) Row(verticalAlignment = Alignment.CenterVertically) { MutedText("Android has notifications off for this app", Modifier.weight(1f), color = P.warn); Ghost("Allow", onAllow, color = P.accentText) }
    }
    Section("Updates", icon = "download")   // 1.2
    Card { SwitchRow(com.hallow.hubupdate.HubUpdate.SETTING, com.hallow.hubupdate.HubUpdate.SETTING_DETAIL, v.updatePopup, icon = "download") { onUpdatePopup(it) } }
    Section("This phone", icon = "mobile-screen")
    Card {
        ListRow("key", v.deviceName.ifEmpty { "This phone" }, "Paired " + Format.ago(v.pairedAt, v.now) + " · its key stays in this phone's secure hardware")
        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("Pair again", onRepair, icon = "key")
            SoftButton("Forget this NAS", onForget, icon = "trash-can", color = P.bad)
        }
    }
    Section("About", icon = "circle-info")
    Card {
        Body("Hallow NAS for Android ${v.version}")
        MutedText("Talks only to the Hallow NAS agent on your own NAS. Locks after a minute in the background. Icons: Font Awesome Free 7.3.1 by Fonticons, Inc. (CC BY 4.0).", size = 12)
    }
}

