// Hallow NAS for Android 1.1 - the activity's new screens and what they do (agent 1.1): Graphs, Storage with the warning threshold (asked
// before it's sent), the alerts centre (acknowledge one or all, mute an alert or its kind for 1 hour / 1 day / 1 week / until unmuted,
// unmute) and a container's live log - polled every 4 seconds only while that screen is shown, unlocked and in front, paused on request;
// Copy puts the lines shown on the clipboard marked as sensitive (Android 13+ keeps them out of the clipboard preview).
// An agent 1.0 (no "features") gets "update the agent" on these screens instead; nothing here is called on it.
package com.hallow.nas

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleCoroutineScope
import androidx.lifecycle.repeatOnLifecycle
import com.hallow.nas.core.Actions
import com.hallow.nas.core.AgentClient
import com.hallow.nas.core.LogTail
import com.hallow.nas.core.Mutes
import com.hallow.nas.core.NotPaired
import com.hallow.nas.core.Occurrence
import com.hallow.nas.core.Refused
import com.hallow.nas.core.ackAll
import com.hallow.nas.core.ackKey
import com.hallow.nas.core.ackId
import com.hallow.nas.core.alertsCentre
import com.hallow.nas.core.history
import com.hallow.nas.core.logsSince
import com.hallow.nas.core.mute
import com.hallow.nas.core.setFullPercent
import com.hallow.nas.core.storage
import com.hallow.nas.core.unmute
import com.hallow.nas.ui.Ask
import com.hallow.nas.ui.Choice
import com.hallow.nas.ui.GraphsScreen
import com.hallow.nas.ui.LogView
import com.hallow.nas.ui.LogsActions
import com.hallow.nas.ui.LogsScreen
import com.hallow.nas.ui.Main
import com.hallow.nas.ui.Option
import com.hallow.nas.ui.Shell
import com.hallow.nas.ui.StorageScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

/** a problem in words for the new screens */
internal fun problemWords(e: Exception): String = when (e) {
    is NotPaired -> "Your NAS doesn't know this phone any more - pair it again"
    is Refused -> e.message ?: "Your NAS said no"
    else -> "Can't reach your NAS - check the phone's connection, or that the agent is running"
}

private val MainActivity.old: Boolean get() = status?.needsAgentUpdate == true

@Composable
internal fun MainActivity.Ui11(m: Main, now: Long) {
    when (screen) {
        MainActivity.Screen.GRAPHS -> {
            BackHandler { screen = MainActivity.Screen.MAIN }
            Shell(tab, m.server, link, {}, toast, nav = false, title = "Graphs", onBack = { screen = MainActivity.Screen.MAIN }, ask = ask, onAskDone = { ask = null }) {
                GraphsScreen(graphs.copy(old = old), onRange = { loadGraphs(it) }, onRetry = { loadGraphs(graphs.range) })
            }
        }
        MainActivity.Screen.STORAGE -> {
            BackHandler { screen = MainActivity.Screen.MAIN }
            Shell(tab, m.server, link, {}, toast, nav = false, title = "Storage", onBack = { screen = MainActivity.Screen.MAIN }, ask = ask, onAskDone = { ask = null }) {
                StorageScreen(storage.copy(old = old), now, onDraft = { storage = storage.copy(draft = it) }, onSave = { askThreshold(it) }, onRetry = { loadStorage() })
            }
        }
        else -> {
            val v = logs
            if (v == null) { LaunchedEffect(Unit) { screen = MainActivity.Screen.MAIN }; return }
            val back = { logs = null; screen = if (detail != null) MainActivity.Screen.DETAIL else MainActivity.Screen.MAIN }
            BackHandler { back() }
            Shell(tab, m.server, link, {}, toast, nav = false, title = v.name, onBack = back, ask = ask, onAskDone = { ask = null },
                right = { LogsActions(v, onPause = { pauseLogs() }, onCopy = { copyLogs() }) }) {
                LogsScreen(v, onQuery = { q -> logs = logs?.copy(query = q) }, onRestart = { askLogsRestart(v.name) }, onResume = { pauseLogs() })
            }
        }
    }
}

// ------------------------------------------------------------------ graphs and storage
internal fun MainActivity.openGraphs() { screen = MainActivity.Screen.GRAPHS; if (!old) loadGraphs(graphs.range) }
internal fun MainActivity.openStorage() { storage = storage.copy(draft = null); screen = MainActivity.Screen.STORAGE; if (!old) loadStorage() }

/** one call on a worker thread: [work] with the paired client, then [done] on the UI thread with its answer or the problem in words */
private fun <T> MainActivity.work(work: (AgentClient) -> T, done: (T?, String?) -> Unit) {
    thread {
        val (r, err) = try { (Nas.client(applicationContext)?.let(work) ?: throw NotPaired()) to null } catch (e: Exception) { null to problemWords(e) }
        runOnUiThread { done(r, err) }
    }
}

internal fun MainActivity.loadGraphs(range: String) {
    graphs = graphs.copy(range = range, busy = true, error = null)
    work({ it.history(range) }) { h, err -> if (graphs.range == range) graphs = graphs.copy(history = h ?: graphs.history?.takeIf { x -> x.range == range }, busy = false, error = err) }
}

internal fun MainActivity.loadStorage() {
    storage = storage.copy(busy = true, error = null)
    work({ it.storage() }) { s, err -> storage = storage.copy(info = s ?: storage.info, busy = false, error = err) }
}

private fun MainActivity.askThreshold(n: Int) {
    ask = Ask("Warn at $n% full?", "Your NAS warns when a volume is $n% full or more. The Hallow NAS PC app and your other phones use the same threshold.", "Save") { saveThreshold(n) }
}

private fun MainActivity.saveThreshold(n: Int) {
    storage = storage.copy(saving = true, error = null)
    work({ it.setFullPercent(n); it.storage() }) { s, err ->
        storage = storage.copy(info = s ?: storage.info, saving = false, draft = if (err == null) null else storage.draft, error = err)
        if (err == null) { show("Warning threshold set to $n%"); refresh() }
    }
}

// ------------------------------------------------------------------ the alerts centre
internal fun MainActivity.loadCentre() {
    if (status?.can("alerts-centre") != true) return
    centreAt = System.currentTimeMillis()
    centre = centre.copy(busy = true, error = null)
    val days = centre.days
    work({ it.alertsCentre(days) }) { c, err -> if (centre.days == days) centre = centre.copy(centre = c ?: centre.centre, busy = false, error = err) }
}

/** acknowledge / mute / unmute: then the centre and the status again (the badge, Hallow Hub's line) */
private fun MainActivity.change(done: String, call: (AgentClient) -> Unit) {
    centre = centre.copy(working = true, error = null)
    val days = centre.days
    work({ call(it); it.alertsCentre(days) }) { c, err ->
        centre = centre.copy(centre = c ?: centre.centre, working = false, error = err)
        if (err == null) { show(done); refresh() }
    }
}

internal fun MainActivity.alertChoice(o: Occurrence) {
    val c = centre.centre ?: return
    val rule = c.muteFor(o.id, o.kind)
    val opts = ArrayList<Option>()
    if (o.ack == null) opts += Option("Acknowledge", "check") { change("Acknowledged") { cl -> if (o.key != null) cl.ackKey(o.key) else cl.ackId(o.id) } }
    if (rule != null) opts += Option(if (rule.target.startsWith("kind:")) "Unmute all ${Mutes.kindWords(o.kind)} alerts" else "Unmute", "bell") { unmute(rule.target) }
    else {
        opts += Option("Mute this alert...", "bell-slash") { muteChoice(o.id, "Mute this alert") }
        if (Mutes.canMuteKind(o.kind)) opts += Option("Mute all ${Mutes.kindWords(o.kind)} alerts...", "bell-slash") { muteChoice(Mutes.kindTarget(o.kind), "Mute all ${Mutes.kindWords(o.kind)} alerts") }
    }
    choice = Choice("This alert", o.text.ifBlank { "Alert" } + (if (o.ack == null) "" else "\nAcknowledged by ${o.ack.by}."), opts)
}

private fun MainActivity.muteChoice(target: String, title: String) {
    choice = Choice(title, "A muted alert is still listed here, but no phone notifies it.", Mutes.CHOICES.map { (hours, words) ->
        Option(words, "clock") { change(if (hours == null) "Muted until you unmute it" else "Muted ${words.lowercase()}") { it.mute(target, hours) } }
    })
}

internal fun MainActivity.unmute(target: String) = change("Unmuted") { it.unmute(target) }

internal fun MainActivity.askAckAll() {
    ask = Ask("Acknowledge all open alerts?", "They stay listed until they're resolved, but stop counting as new - in the PC app and on your other phones too.", "Acknowledge all") {
        change("Acknowledged") { it.ackAll() }
    }
}

// ------------------------------------------------------------------ the live log
internal fun MainActivity.openLogs(name: String) {
    logs = LogView(name); logsDue = 0L; screen = MainActivity.Screen.LOGS
}

private fun MainActivity.pauseLogs() {
    val v = logs ?: return
    logs = v.copy(paused = !v.paused)
    if (v.paused) logsDue = 0L
}

private fun MainActivity.copyLogs() {
    val v = logs ?: return
    val shown = LogTail.search(v.lines, v.query)
    if (shown.isEmpty()) { show("Nothing to copy"); return }
    val clip = ClipData.newPlainText("Container log", LogTail.copyText(shown))
    // Android 13+: kept out of the clipboard's on-screen preview (logs can hold things you'd rather not show)
    clip.description.extras = PersistableBundle().apply { putBoolean(if (android.os.Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE", true) }
    getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
    show(if (shown.size == 1) "Copied 1 line" else "Copied ${shown.size} lines")
}

private fun MainActivity.askLogsRestart(name: String) {
    ask = Ask(Actions.question("restart", name), Actions.detail("restart"), Actions.label("restart")) {
        logs = logs?.copy(busy = "restart", message = null, refused = false)
        thread {
            val (msg, refused) = actionResult(name, "restart")
            runOnUiThread { if (logs?.name == name) { logs = logs?.copy(busy = null, message = msg, refused = refused); logsDue = 0L } }
            Nas.refresh(applicationContext, quiet = true)
        }
    }
}

/** the live tail: while the log screen is shown, unlocked, not paused and the app is in front - every 4 seconds */
internal fun LifecycleCoroutineScope.launchLogTail(a: MainActivity) = launch {
    a.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (isActive) {
            val v = a.logs
            if (a.screen == MainActivity.Screen.LOGS && v != null && !v.paused && Session.unlocked && System.currentTimeMillis() >= a.logsDue) {
                a.logsDue = System.currentTimeMillis() + LogTail.EVERY_MS
                val since = LogTail.newest(v.lines)
                val (fresh, err) = withContext(Dispatchers.IO) {
                    try { (Nas.client(a.applicationContext)?.logsSince(v.name, since) ?: throw NotPaired()) to null } catch (e: Exception) { null to problemWords(e) }
                }
                val now = a.logs
                if (now != null && now.name == v.name) a.logs = now.copy(lines = if (fresh != null) LogTail.merge(now.lines, fresh) else now.lines, loaded = true, error = err)
            }
            delay(250)
        }
    }
}
