// 1.2 screenshots (Paparazzi): Hallow Hub's "update ready" popup (the shared HubUpdate.kt) over the Overview - ready, too old, and with
// the "get Hub" note - and Settings with "Tell me when an update is ready" (laid out tall so the switch is in view). Dark and light, a
// phone and text at 200%. Made-up data only.
package com.hallow.nas.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.hallow.hubupdate.HubUpdateSheet
import com.hallow.hubupdate.Latest
import com.hallow.hubupdate.Offer
import com.hallow.hubupdate.OfferKind
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

@RunWith(Parameterized::class)
class Nas12SnapshotTest(private val device: String, private val dark: Boolean) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}-{1}")
        fun params() = listOf("phone", "big-text").flatMap { d -> listOf(arrayOf<Any>(d, true), arrayOf<Any>(d, false)) }
        val ready = Offer(OfferKind.READY, Latest("1.3", 4, null, "Made-up notes: graphs for each drive's temperature and a calmer Overview.", 0))
        val tooOld = Offer(OfferKind.TOO_OLD, Latest("1.3", 4, 4, "Made-up notes: works with the Hallow NAS agent 1.3.", 0))
    }
    init { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val config = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2400, xdpi = 480, ydpi = 480, density = Density.XXHIGH, fontScale = if (device == "big-text") 2f else 1f)
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, showSystemUi = false, maxPercentDifference = 0.0)

    private fun popup(name: String, o: Offer, noHub: Boolean = false) = paparazzi.snapshot(name) { HallowTheme(dark) { Root {
        val m = Samples.main()
        Shell("overview", m.server, m.link, {}, null, badge = m.status?.attention?.size ?: 0) { OverviewScreen(m) }
        HubUpdateSheet("Hallow NAS", o, hubLook(P), noHub, {}, {})
    } } }

    @Test fun ready() = popup("update-ready", ready)
    @Test fun tooOld() = popup("update-too-old", tooOld)
    @Test fun noHub() = popup("update-get-hub", ready, noHub = true)
    @Test fun settings() = paparazzi.snapshot("settings-update-switch") { HallowTheme(dark) { Root {
        Shell("settings", "nas.example.com", "connected", {}, null) {
            Box(Modifier.fillMaxSize().wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(4000.dp).offset(y = (if (device == "phone") -380 else -1000).dp)) {
                SettingsScreen(SettingsView("http://192.168.1.20:8095", "https://nas.example.com", "home", "Pixel 9", Samples.NOW - 3 * 86400_000L, notify = true, notifyInfo = false,
                    notifyBlocked = false, version = "1.2", now = Samples.NOW, updatePopup = true), {}, {}, {}, {}, {}, {}, {}, {})
            }
        }
    } } }
}
