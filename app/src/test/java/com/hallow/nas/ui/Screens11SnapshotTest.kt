// 1.1: screenshots of every new screen (Paparazzi) in dark and light, on a 1080x2400 phone and a small 720x1280 one, both again at 1.3x
// text - Graphs (with gaps), Storage (trends, the threshold being changed), the alerts centre (new / acknowledged / muted, the mute
// choice, this phone's "agent unreachable"), the live log (searching, paused) and the agent 1.0 screens. Made-up data only.
package com.hallow.nas.ui

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.hallow.nas.core.Centre
import com.hallow.nas.core.History
import com.hallow.nas.core.LogTail
import com.hallow.nas.core.Outage
import com.hallow.nas.core.Reach
import com.hallow.nas.core.Status
import com.hallow.nas.core.StorageInfo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

object Samples11 {
    const val NOW = Samples.NOW
    private fun iso(minAgo: Long) = java.time.Instant.ofEpochMilli(NOW - minAgo * 60_000).toString()
    private fun isoAhead(days: Long) = java.time.Instant.ofEpochMilli(NOW + days * 86_400_000L).toString()

    /** a made-up day: a working-hours bump, a gap where the agent was updated, nothing at all before it started keeping history */
    fun history(range: String = History.DAY): History {
        val n = if (range == History.WEEK) 168 else 288
        val step = if (range == History.WEEK) 3600L else 300L
        fun wave(i: Int, base: Double, amp: Double, seed: Int) = base + amp * Math.sin((i + seed) / (n / 6.0)) + amp * 0.18 * Math.sin((i + seed) / (n / 40.0))
        fun gap(i: Int) = i < n / 10 || i in (n * 55 / 100) until (n * 60 / 100)
        fun s(base: Double, amp: Double, seed: Int, min: Double = 0.0) = (0 until n).joinToString(",") { i -> if (gap(i)) "null" else "%.1f".format(java.util.Locale.UK, maxOf(min, wave(i, base, amp, seed))) }
        val times = (0 until n).joinToString(",") { (NOW - (n - 1 - it) * step * 1000).toString() }
        return History.parse("""{"range":"$range","stepSeconds":$step,"times":[$times],
            "host":{"cpu":[${s(18.0, 12.0, 3)}],"mem":[${s(58.0, 6.0, 11)}],"rxBps":[${s(1_400_000.0, 1_100_000.0, 5)}],"txBps":[${s(400_000.0, 300_000.0, 17)}]},
            "containers":[{"name":"media-server","cpu":[${s(9.0, 7.0, 2)}],"memBytes":[${s(620_000_000.0, 90_000_000.0, 9)}]},
                          {"name":"home-dashboard-with-a-very-long-container-name","cpu":[${s(1.2, 0.8, 4)}],"memBytes":[${s(80_000_000.0, 10_000_000.0, 1)}]},
                          {"name":"hallow-places","cpu":[${s(0.6, 0.4, 7)}],"memBytes":[${s(140_000_000.0, 8_000_000.0, 3)}]}]}""")
    }
    val historyEmpty: History = History.parse("""{"range":"24h","stepSeconds":300,"times":[${(0 until 288).joinToString(",") { (NOW - (287 - it) * 300_000L).toString() }}],"host":{},"containers":[]}""")

    private fun points(start: Long, perDay: Long, days: Int) = (0..days * 8).joinToString(",") { i -> "[${NOW - (days * 8 - i) * 3 * 3_600_000L},${start + perDay * i / 8 + (if (i % 5 == 0) perDay / 3 else 0)}]" }
    val storage: StorageInfo = StorageInfo.parse("""{"fullPercent":90,"soonDays":30,"foldersMeasuredAt":"${iso(150)}","items":[
        {"name":"volume1","kind":"volume","usedBytes":9200000000000,"totalBytes":10000000000000,"percent":92,"growthBytesPerDay":21000000000,"fullAt":"${isoAhead(38)}","warnAt":"${iso(600)}","partial":false,"measuredAt":"${iso(2)}","points":[${points(8_570_000_000_000, 21_000_000_000, 30)}]},
        {"name":"volume2 (SSD)","kind":"volume","usedBytes":310000000000,"totalBytes":1000000000000,"percent":31,"growthBytesPerDay":2000000,"fullAt":null,"warnAt":null,"partial":false,"measuredAt":"${iso(2)}","points":[${points(310_000_000_000, 2_000_000, 30)}]},
        {"name":"volume3","kind":"volume","usedBytes":120000000000,"totalBytes":4000000000000,"percent":3,"growthBytesPerDay":null,"fullAt":null,"warnAt":null,"partial":false,"measuredAt":"${iso(2)}","points":[[${NOW - 3_600_000},120000000000]]},
        {"name":"Photos","kind":"folder","usedBytes":2400000000000,"totalBytes":10000000000000,"percent":24,"growthBytesPerDay":3200000000,"fullAt":"${isoAhead(800)}","warnAt":"${isoAhead(700)}","partial":false,"measuredAt":"${iso(150)}","points":[${points(2_300_000_000_000, 3_200_000_000, 30)}]},
        {"name":"Shared Documents With A Long Name","kind":"folder","usedBytes":48000000000,"totalBytes":10000000000000,"percent":0.5,"growthBytesPerDay":-40000000,"fullAt":null,"warnAt":null,"partial":true,"measuredAt":"${iso(150)}","points":[${points(49_000_000_000, -40_000_000, 30)}]}]}""")

    val centre: Centre = Centre.parse("""{"open":[
        {"id":"service:assist:down","level":"critical","kind":"service","text":"Hallow Assist relay is down - it doesn't answer at /healthz.","since":"${iso(25)}","key":31,"ack":null,"muted":false},
        {"id":"volume:volume1","level":"warning","kind":"volume","text":"volume1 is 92% full (745.1 GB free).","since":"${iso(180)}","key":27,"ack":{"at":"${iso(170)}","by":"Pixel 9"},"muted":false},
        {"id":"container:home-dashboard:unhealthy","level":"warning","kind":"container","text":"home-dashboard is unhealthy (its own health check fails).","since":"${iso(40)}","key":30,"ack":null,"muted":false},
        {"id":"storage:volume1:soon","level":"warning","kind":"storage","text":"volume1 will be full in about 38 days at its current growth (745.1 GB free).","since":"${iso(900)}","key":22,"ack":null,"muted":true},
        {"id":"container:photo-sync:exited","level":"warning","kind":"container","text":"photo-sync stopped unexpectedly (exit code 1).","since":"${iso(95)}","key":29,"ack":null,"muted":true},
        {"id":"update:service:places","level":"info","kind":"update","text":"Hallow Places 1.3 is available (the NAS runs 1.2) - the Hallow NAS PC app updates it.","since":"${iso(600)}","key":20,"ack":{"at":"${iso(500)}","by":"the PC app"},"muted":false}],
      "history":[
        {"key":31,"id":"service:assist:down","level":"critical","kind":"service","text":"Hallow Assist relay is down - it doesn't answer at /healthz.","since":"${iso(25)}","cleared":null,"ack":null,"open":true,"muted":false},
        {"key":18,"id":"container:media-server:unhealthy","level":"warning","kind":"container","text":"media-server is unhealthy (its own health check fails).","since":"${iso(1500)}","cleared":"${iso(1440)}","ack":{"at":"${iso(1490)}","by":"Pixel 9"},"open":false,"muted":false},
        {"key":12,"id":"backup:documents:stale","level":"warning","kind":"backup","text":"The documents backup hasn't been written for 9 days (expected every 8).","since":"${iso(4 * 1440)}","cleared":"${iso(3 * 1440)}","ack":null,"open":false,"muted":false},
        {"key":9,"id":"drive:sdb:warning","level":"warning","kind":"drive","text":"Drive Made Up HDD 4TB (sdb) reports problems in its health data.","since":"${iso(6 * 1440)}","cleared":"${iso(5 * 1440 + 200)}","ack":{"at":"${iso(6 * 1440 - 30)}","by":"the PC app"},"open":false,"muted":false}],
      "mutes":[{"target":"kind:storage","until":"${isoAhead(7)}","by":"Pixel 9","at":"${iso(30)}"},{"target":"container:photo-sync:exited","until":null,"by":"the PC app","at":"${iso(60)}"}]}""")
    val centreCalm: Centre = Centre.parse("""{"open":[],"history":[],"mutes":[]}""")
    val reachOpen = Reach(3, NOW - 75 * 60_000, Outage(NOW - 75 * 60_000, null), listOf(Outage(NOW - 2 * 86_400_000L, NOW - 2 * 86_400_000L + 50 * 60_000)))
    val reachPast = Reach(0, null, null, listOf(Outage(NOW - 5 * 3_600_000L, NOW - 4 * 3_600_000L), Outage(NOW - 3 * 86_400_000L, NOW - 3 * 86_400_000L + 40 * 60_000)))

    val status11: Status = Status.parse(Samples.statusJson.replace("\"version\":\"1.0\"", "\"version\":\"1.1\",\"features\":[\"history\",\"storage\",\"alerts-centre\",\"logs-since\"],\"fullPercent\":90")
        .replace("""{"name":"volume1","usedBytes":9200000000000,"totalBytes":10000000000000}""", """{"name":"volume1","usedBytes":9200000000000,"totalBytes":10000000000000,"fullAt":"${isoAhead(38)}","growthBytesPerDay":21000000000}"""))

    private val logText = (0 until 60).joinToString("\n") { i ->
        val t = java.time.Instant.ofEpochMilli(NOW - (60 - i) * 4_000L).toString()
        "$t " + when (i % 6) {
            0 -> "[info] GET /library/items 200 in ${12 + i}ms"
            1 -> "[info] transcode job ${4100 + i} finished (1080p -> 720p)"
            2 -> "[warn] transcode: hardware acceleration not available, using software"
            3 -> "[info] api key ******** accepted from 192.0.2.31"
            4 -> "[info] scanning library folder 'Movies' (12,431 items)"
            else -> "[debug] cache hit ratio 0.${70 + i % 20} - a long line that wraps on a small phone so the layout has to cope with it"
        }
    }
    val logs = LogView("media-server", LogTail.parse(logText), loaded = true)
}

@RunWith(Parameterized::class)
class Screens11SnapshotTest(private val device: String, private val dark: Boolean) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}-{1}")
        fun params() = listOf("phone", "small", "phone13", "small13").flatMap { d -> listOf(arrayOf<Any>(d, true), arrayOf<Any>(d, false)) }
    }
    init { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val config = (if (device.startsWith("phone")) DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2400, xdpi = 480, ydpi = 480, density = Density.XXHIGH)
        else DeviceConfig.NEXUS_5.copy(screenWidth = 720, screenHeight = 1280, xdpi = 320, ydpi = 320, density = Density.XHIGH)).let { if (device.endsWith("13")) it.copy(fontScale = 1.3f) else it }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, showSystemUi = false, maxPercentDifference = 0.0)

    private fun shot(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { HallowTheme(dark) { Root { content() } } }
    private fun sub(name: String, title: String, ask: Ask? = null, right: (@Composable () -> Unit)? = null, toast: String? = null, content: @Composable () -> Unit) =
        shot(name) { Shell("overview", "nas.example.com", "connected", {}, toast, nav = false, title = title, onBack = {}, ask = ask, right = right) { content() } }
    private fun tab(name: String, m: Main, overlay: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) =
        shot(name) { Shell("alerts", m.server, m.link, {}, badge = m.status?.attention?.size ?: 0, overlay = overlay) { content() } }
    private val m11 = Samples.main(Samples11.status11)

    @Test fun graphs() = sub("v11-graphs", "Graphs") { GraphsScreen(GraphsView(History.DAY, Samples11.history()), {}, {}) }
    @Test fun graphsWeek() = sub("v11-graphs-week", "Graphs") { GraphsScreen(GraphsView(History.WEEK, Samples11.history(History.WEEK)), {}, {}) }
    @Test fun graphsEmpty() = sub("v11-graphs-empty", "Graphs") { GraphsScreen(GraphsView(History.DAY, Samples11.historyEmpty), {}, {}) }
    @Test fun graphsError() = sub("v11-graphs-error", "Graphs") { GraphsScreen(GraphsView(History.DAY, null, error = "Can't reach your NAS - check the phone's connection, or that the agent is running"), {}, {}) }
    @Test fun graphsOldAgent() = sub("v11-graphs-agent10", "Graphs") { GraphsScreen(GraphsView(old = true), {}, {}) }
    @Test fun storage() = sub("v11-storage", "Storage") { StorageScreen(StorageView(Samples11.storage), Samples11.NOW, {}, {}, {}) }
    @Test fun storageThreshold() = sub("v11-storage-threshold", "Storage") { StorageScreen(StorageView(Samples11.storage, draft = 85), Samples11.NOW, {}, {}, {}) }
    @Test fun storageConfirm() = sub("v11-storage-confirm", "Storage",
        ask = Ask("Warn at 85% full?", "Your NAS warns when a volume is 85% full or more. The Hallow NAS PC app and your other phones use the same threshold.", "Save") {}) {
        StorageScreen(StorageView(Samples11.storage, draft = 85), Samples11.NOW, {}, {}, {})
    }
    @Test fun alertsCentre() = tab("v11-alerts-centre", m11) {
        AlertsCentreScreen(m11, CentreView(Samples11.centre, reach = Samples11.reachPast), notifyOn = true, notifyBlocked = false, {}, {}, {}, {}, {})
    }
    @Test fun alertsCentreUnreachable() = tab("v11-alerts-unreachable", Samples.main(Samples11.status11, "offline")) {
        AlertsCentreScreen(Samples.main(Samples11.status11, "offline"), CentreView(Samples11.centreCalm, reach = Samples11.reachOpen, error = "Can't reach your NAS - check the phone's connection, or that the agent is running"),
            notifyOn = true, notifyBlocked = true, {}, {}, {}, {}, {})
    }
    @Test fun alertsCentreChoice() {
        val o = Samples11.centre.open.single { it.id == "container:home-dashboard:unhealthy" }
        tab("v11-alerts-choice", m11, overlay = { ChoiceSheet(Choice("This alert", o.text, listOf(Option("Acknowledge", "check") {}, Option("Mute this alert...", "bell-slash") {},
            Option("Mute all container alerts...", "bell-slash") {}))) {} }) {
            AlertsCentreScreen(m11, CentreView(Samples11.centre), notifyOn = true, notifyBlocked = false, {}, {}, {}, {}, {})
        }
    }
    @Test fun alertsMuteFor() = tab("v11-alerts-mute-for", m11, overlay = { ChoiceSheet(Choice("Mute all container alerts", "A muted alert is still listed here, but no phone notifies it.",
        listOf(Option("For 1 hour", "clock") {}, Option("For 1 day", "clock") {}, Option("For 1 week", "clock") {}, Option("Until I unmute it", "clock") {}))) {} }) {
        AlertsCentreScreen(m11, CentreView(Samples11.centre), notifyOn = true, notifyBlocked = false, {}, {}, {}, {}, {})
    }
    @Test fun alertsOldAgent() = tab("v11-alerts-agent10", Samples.main()) {
        AlertsScreen(Samples.main(), notifyOn = true, notifyBlocked = false, old = true, reach = Samples11.reachPast)
    }
    @Test fun logs() = sub("v11-logs", "media-server", right = { LogsActions(Samples11.logs, {}, {}) }) { LogsScreen(Samples11.logs, {}, {}, {}) }
    @Test fun logsSearch() {
        val v = Samples11.logs.copy(query = "transcode", message = "Restarted")
        sub("v11-logs-search", "media-server", right = { LogsActions(v, {}, {}) }, toast = "Copied 20 lines") { LogsScreen(v, {}, {}, {}) }
    }
    @Test fun logsPaused() {
        val v = Samples11.logs.copy(paused = true, query = "nothing like this", error = "Can't reach your NAS - check the phone's connection, or that the agent is running")
        sub("v11-logs-paused", "media-server", right = { LogsActions(v, {}, {}) }) { LogsScreen(v, {}, {}, {}) }
    }
    @Test fun logsRestart() = sub("v11-logs-restart", "media-server", right = { LogsActions(Samples11.logs, {}, {}) },
        ask = Ask("Restart media-server?", "It stops and starts again - anything using it pauses for a moment.", "Restart") {}) { LogsScreen(Samples11.logs, {}, {}, {}) }
    @Test fun overview() = shot("v11-overview") { Shell("overview", "nas.example.com", "connected", {}, badge = m11.status?.attention?.size ?: 0) { OverviewScreen(m11, onStorage = {}, onGraphs = {}) } }
    @Test fun container() = shot("v11-container") {
        val c = Samples11.status11.containers.single { it.name == "media-server" }
        Shell("containers", "nas.example.com", "connected", {}, nav = false, title = c.name, onBack = {}) { ContainerScreen(Detail(c.name, c, null), Samples.NOW, {}, {}, onLive = {}) }
    }
}
