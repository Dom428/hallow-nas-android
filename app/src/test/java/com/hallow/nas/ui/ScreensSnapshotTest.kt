// Screenshots of every screen (Paparazzi: Android's own layout renderer on the JVM, no device or emulator) in dark and light, on a
// 1080x2400 phone and a small 720x1280 one, and both again with the text at 1.3x. Made-up data only: a made-up NAS with made-up
// containers, nas.example.com and 192.168.1.20.
package com.hallow.nas.ui

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.hallow.nas.core.Status
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

object Samples {
    const val NOW = 1764633600000L   // 2025-12-02 00:00 UTC, made up
    private fun iso(minAgo: Long) = java.time.Instant.ofEpochMilli(NOW - minAgo * 60_000).toString()
    val statusJson = """{"agent":"Hallow NAS agent","version":"1.0","actions":true,
      "host":{"uptime":1123200,"cpu":23,"mem":61,"temp":47},
      "volumes":[{"name":"volume1","usedBytes":9200000000000,"totalBytes":10000000000000},{"name":"volume2 (SSD)","usedBytes":310000000000,"totalBytes":1000000000000}],
      "drives":[{"name":"sda","model":"Made Up HDD 8TB","temp":36,"health":"ok"},{"name":"sdb","model":"Made Up HDD 4TB","temp":39,"health":"warning"},{"name":"nvme0n1","model":"Made Up NVMe 1TB","temp":41,"health":"ok"}],
      "containers":[
        {"name":"hallow-places","image":"hallow-places:1.2","state":"running","health":"healthy","startedAt":"${iso(3 * 1440)}","hallow":true,"updateAvailable":null},
        {"name":"hallow-assist","image":"hallow-assist:1.3","state":"running","health":"healthy","startedAt":"${iso(2 * 1440)}","hallow":true,"updateAvailable":null},
        {"name":"hallow-nas-agent","image":"hallow-nas-agent:1.0","state":"running","health":null,"startedAt":"${iso(2 * 1440)}","hallow":true,"updateAvailable":null,"protected":true},
        {"name":"media-server","image":"made-up/media:latest","state":"running","health":"healthy","startedAt":"${iso(300)}","hallow":false,"updateAvailable":true,"canRollback":true},
        {"name":"photo-sync","image":"made-up/photosync:2.4","state":"exited","health":null,"hallow":false,"updateAvailable":false},
        {"name":"home-dashboard-with-a-very-long-container-name","image":"registry.example.com/made-up/dashboard:2025.11.3","state":"running","health":"unhealthy","startedAt":"${iso(40)}","hallow":false,"updateAvailable":null},
        {"name":"cloudflared","image":"cloudflare/cloudflared:latest","state":"running","health":null,"startedAt":"${iso(5 * 1440)}","hallow":false,"updateAvailable":false,"protected":true}],
      "services":[{"id":"places","name":"Hallow Places","version":"1.2","latest":"1.3","healthy":true},{"id":"assist","name":"Hallow Assist relay","version":"1.3","latest":"1.3","healthy":false}],
      "backups":[{"kind":"photos","lastWrite":"${iso(300)}","sizeBytes":412000000000},{"kind":"documents","lastWrite":"${iso(11 * 1440)}","sizeBytes":8300000000},{"kind":"phones","lastWrite":"${iso(26 * 60)}","sizeBytes":61000000000}],
      "alerts":[
        {"id":"volume:volume1","level":"warning","kind":"volume","text":"volume1 is 92% full (745.1 GB free).","since":"${iso(180)}"},
        {"id":"service:assist:down","level":"critical","kind":"service","text":"Hallow Assist relay is down - it doesn't answer at /healthz.","since":"${iso(25)}"},
        {"id":"container:photo-sync:exited","level":"warning","kind":"container","text":"photo-sync stopped unexpectedly (exit code 1).","since":"${iso(95)}"},
        {"id":"backup:documents:stale","level":"warning","kind":"backup","text":"The documents backup hasn't been written for 11 days (expected every 8).","since":"${iso(3 * 1440)}"},
        {"id":"update:media-server","level":"info","kind":"update","text":"A newer made-up/media:latest image is available for media-server.","since":"${iso(600)}"}]}"""
    val status: Status = Status.parse(statusJson)
    val calm: Status = status.copy(alerts = status.alerts.filter { it.level == "info" }, services = status.services.map { it.copy(healthy = true) },
        drives = status.drives.map { it.copy(health = "ok") }, volumes = status.volumes.map { it.copy(usedBytes = it.totalBytes * 6 / 10) })
    fun main(s: Status? = status, link: String = "connected") = Main(s, link, NOW - 2 * 60_000, NOW, "nas.example.com")
    const val LOGS = "2025-12-01T23:41:02Z [info] media-server 4.9.1 starting\n2025-12-01T23:41:03Z [info] library: 12,431 items\n2025-12-01T23:41:03Z [info] listening on 0.0.0.0:8096\n" +
        "2025-12-01T23:52:17Z [warn] transcode: hardware acceleration not available, using software\n2025-12-01T23:58:40Z [info] api key ******** accepted from 192.168.1.31"
}

@RunWith(Parameterized::class)
class ScreensSnapshotTest(private val device: String, private val dark: Boolean) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}-{1}")
        fun params() = listOf("phone", "small", "phone13", "small13").flatMap { d -> listOf(arrayOf<Any>(d, true), arrayOf<Any>(d, false)) }
    }
    init { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val config = (if (device.startsWith("phone")) DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2400, xdpi = 480, ydpi = 480, density = Density.XXHIGH)
        else DeviceConfig.NEXUS_5.copy(screenWidth = 720, screenHeight = 1280, xdpi = 320, ydpi = 320, density = Density.XHIGH)).let { if (device.endsWith("13")) it.copy(fontScale = 1.3f) else it }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, showSystemUi = false, maxPercentDifference = 0.0)

    private fun shot(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { HallowTheme(dark) { Root { content() } } }
    private fun tab(name: String, tab: String, m: Main = Samples.main(), toast: String? = null, content: @Composable () -> Unit) =
        shot(name) { Shell(tab, m.server, m.link, {}, toast, badge = m.status?.attention?.size ?: 0) { content() } }
    private fun container(name: String, d: Detail, ask: Ask? = null) =
        shot(name) { Shell("containers", "nas.example.com", "connected", {}, nav = false, title = d.name, onBack = {}, ask = ask) { ContainerScreen(d, Samples.NOW, {}, {}) } }
    private fun c(n: String) = Samples.status.containers.single { it.name == n }

    @Test fun pair() = shot("pair") { PairScreen(PairForm(home = "192.168.1.20:8095", tunnel = "nas.example.com", name = "Pixel 9", code = "4815 1623"), {}, {}) }
    @Test fun pairError() = shot("pair-error") { PairScreen(PairForm(home = "192.168.1.20:8095", name = "Pixel 9", code = "1111 2222", error = "That code isn't right."), {}, {}) }
    @Test fun pairAgain() = shot("pair-again") { PairScreen(PairForm(home = "192.168.1.20:8095", tunnel = "nas.example.com", name = "Pixel 9", again = true), {}, {}, onCancel = {}) }
    @Test fun lock() = shot("lock") { LockScreen(true, null, {}, {}) }
    @Test fun lockNoScreenLock() = shot("lock-no-screen-lock") { LockScreen(false, null, {}, {}) }
    @Test fun overview() = tab("overview", "overview") { OverviewScreen(Samples.main()) }
    @Test fun overviewHealthy() = tab("overview-healthy", "overview", Samples.main(Samples.calm)) { OverviewScreen(Samples.main(Samples.calm)) }
    @Test fun overviewOffline() = tab("overview-offline", "overview", Samples.main(null, "offline")) { OverviewScreen(Samples.main(null, "offline")) }
    @Test fun overviewUnpaired() = tab("overview-unpaired", "overview", Samples.main(Samples.calm, "unpaired")) { OverviewScreen(Samples.main(Samples.calm, "unpaired")) }
    @Test fun containers() = tab("containers", "containers") { ContainersScreen(Samples.main(), {}) }
    @Test fun containerDetail() = container("container", Detail("media-server", c("media-server"), Samples.LOGS, message = "An update is available"))
    @Test fun containerStopped() = container("container-stopped", Detail("photo-sync", c("photo-sync"), null))
    @Test fun containerProtected() = container("container-protected", Detail("cloudflared", c("cloudflared"), "", message = "cloudflared is in the agent's protected list.", refused = true))
    @Test fun containerLongName() = container("container-long-name", Detail(c("home-dashboard-with-a-very-long-container-name").name, c("home-dashboard-with-a-very-long-container-name"), null, busy = "restart"))
    @Test fun confirm() = container("confirm", Detail("media-server", c("media-server"), null),
        Ask("Update media-server?", "Your NAS downloads the newest image and recreates the container with the same settings. The old image is kept, so you can roll back.", "Update") {})
    @Test fun confirmStop() = container("confirm-stop", Detail("media-server", c("media-server"), null), Ask("Stop media-server?", "It stays stopped until you start it again.", "Stop", danger = true) {})
    @Test fun alerts() = tab("alerts", "alerts") { AlertsScreen(Samples.main(), notifyOn = true, notifyBlocked = false) }
    @Test fun alertsNone() = tab("alerts-none", "alerts", Samples.main(Samples.calm.copy(alerts = emptyList()))) { AlertsScreen(Samples.main(Samples.calm.copy(alerts = emptyList())), notifyOn = true, notifyBlocked = true) }
    @Test fun backups() = tab("backups", "backups") { BackupsScreen(Samples.main()) }
    @Test fun settings() = tab("settings", "settings", toast = "Saved") {
        SettingsScreen(SettingsView("http://192.168.1.20:8095", "https://nas.example.com", "home", "Pixel 9", Samples.NOW - 3 * 86400_000L, notify = true, notifyInfo = false, notifyBlocked = false, version = "1.0", now = Samples.NOW),
            {}, {}, {}, {}, {}, {}, {}, {})
    }
}
