// 1.5: screenshots (Paparazzi) of the new and changed screens in dark and light, on a 1080x2400 phone and a small 720x1280 one, both
// again at 1.3x text - the Containers tab's search and filters (all, filtered, nothing matching), a container's details with only the
// actions your NAS will take (protected, the agent itself, read-only, a Hallow service, out of memory), the alerts centre's 30 days,
// and Forget this NAS (asked first; the pairing screen afterwards). Made-up data only.
package com.hallow.nas.ui

import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.hallow.nas.core.Find
import com.hallow.nas.core.Forget
import com.hallow.nas.core.Status
import com.hallow.nas.core.Unpair
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

object Samples15 {
    private fun iso(minAgo: Long) = java.time.Instant.ofEpochMilli(Samples.NOW - minAgo * 60_000).toString()
    val status: Status = Status.parse(Samples.statusJson
        .replace("\"version\":\"1.0\"", "\"version\":\"1.1\",\"features\":[\"history\",\"storage\",\"alerts-centre\",\"logs-since\"],\"fullPercent\":90")
        .replace(""""hallow":true,"updateAvailable":null,"protected":true}""", """"hallow":true,"updateAvailable":null,"protected":true,"self":true}""")
        .replace(""""hallow-places:1.2","state":"running"""", """"hallow-places:1.2","state":"running","exitCode":0""")
        .replace(""""made-up/photosync:2.4","state":"exited","health":null,""", """"made-up/photosync:2.4","state":"exited","health":null,"exitCode":1,"composeProject":"photos",""")
        .replace("""{"name":"cloudflared"""", """{"name":"transcode-worker","image":"made-up/transcoder:3.1","state":"exited","health":null,"hallow":false,"updateAvailable":true,"exitCode":137,"oomKilled":true,"composeProject":"media"},
        {"name":"nightly-report","image":"made-up/reports:1.0","state":"exited","health":null,"hallow":false,"updateAvailable":false,"exitCode":0},
        {"name":"cloudflared""""))
    fun container(name: String) = status.containers.single { it.name == name }
}

@RunWith(Parameterized::class)
class Screens15SnapshotTest(private val device: String, private val dark: Boolean) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}-{1}")
        fun params() = listOf("phone", "small", "phone13", "small13").flatMap { d -> listOf(arrayOf<Any>(d, true), arrayOf<Any>(d, false)) }
    }
    init { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val config = (if (device.startsWith("phone")) DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2400, xdpi = 480, ydpi = 480, density = Density.XXHIGH)
        else DeviceConfig.NEXUS_5.copy(screenWidth = 720, screenHeight = 1280, xdpi = 320, ydpi = 320, density = Density.XHIGH)).let { if (device.endsWith("13")) it.copy(fontScale = 1.3f) else it }
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, showSystemUi = false, maxPercentDifference = 0.0)

    private fun shot(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { HallowTheme(dark) { Root { content() } } }
    private val m = Samples.main(Samples15.status)
    private fun containers(name: String, f: FindView) = shot(name) {
        Shell("containers", m.server, m.link, {}, badge = m.status?.attention?.size ?: 0) { ContainersScreen(m, {}, {}, f, {}) }
    }
    private fun detail(name: String, c: String, readOnly: Boolean = false, message: String? = null) = shot(name) {
        val x = Samples15.container(c)
        Shell("containers", m.server, m.link, {}, nav = false, title = x.name, onBack = {}) { ContainerScreen(Detail(x.name, x, null, readOnly = readOnly, message = message), Samples.NOW, {}, {}, onLive = {}) }
    }

    @Test fun containersAll() = containers("v15-containers", FindView())
    @Test fun containersLook() = containers("v15-containers-look", FindView(Find.LOOK))
    @Test fun containersSearch() = containers("v15-containers-search", FindView(Find.ALL, "media"))
    @Test fun containersNone() = containers("v15-containers-none", FindView(Find.RUNNING, "nothing like this"))
    @Test fun protectedOne() = detail("v15-container-protected", "cloudflared")
    @Test fun theAgent() = detail("v15-container-agent", "hallow-nas-agent")
    @Test fun readOnly() = detail("v15-container-read-only", "media-server", readOnly = true)
    @Test fun hallowService() = detail("v15-container-hallow", "hallow-places")
    @Test fun outOfMemory() = detail("v15-container-oom", "transcode-worker")
    @Test fun stoppedWithError() = detail("v15-container-exit", "photo-sync")
    @Test fun alerts30() = shot("v15-alerts-30-days") {   // no open alerts, so the history is in view
        Shell("alerts", m.server, m.link, {}, badge = m.status?.attention?.size ?: 0) {
            AlertsCentreScreen(m, CentreView(Samples11.centre.copy(open = emptyList(), mutes = emptyList()), days = 30), notifyOn = true, notifyBlocked = false, {}, {}, {}, {}, {}, {})
        }
    }
    @Test fun forgetAsk() = shot("v15-forget-ask") {
        Shell("settings", m.server, m.link, {}, null, ask = Ask(Forget.QUESTION, Forget.DETAIL, "Forget", danger = true) {}) {
            SettingsScreen(SettingsView("http://192.168.1.20:8095", "https://nas.example.com", "home", "Pixel 9", Samples.NOW - 3 * 86400_000L, notify = true, notifyInfo = false,
                notifyBlocked = false, version = "1.5", now = Samples.NOW), {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
    @Test fun forgotten() = shot("v15-forgotten") { PairScreen(PairForm(name = "Pixel 9", note = Forget.words(Unpair.REMOVED)), {}, {}) }
    @Test fun forgottenNotReached() = shot("v15-forgotten-not-reached") { PairScreen(PairForm(name = "Pixel 9", note = Forget.words(Unpair.NOT_REACHED), noteOk = false), {}, {}) }
}
