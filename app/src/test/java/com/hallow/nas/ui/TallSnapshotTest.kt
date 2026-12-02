// The long screens below the fold: the page is laid out at full length and shifted up by one or two screens (Paparazzi scales very
// tall images down, so this keeps them sharp) - for looking over every section, dark and light, on the phone and on the small phone
// with the text at 1.3x.
package com.hallow.nas.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

@RunWith(Parameterized::class)
class TallSnapshotTest(private val device: String, private val dark: Boolean) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}-{1}")
        fun params() = listOf("phone", "small13").flatMap { d -> listOf(arrayOf<Any>(d, true), arrayOf<Any>(d, false)) }
    }
    init { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val config = if (device == "phone") DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2400, xdpi = 480, ydpi = 480, density = Density.XXHIGH)
        else DeviceConfig.NEXUS_5.copy(screenWidth = 720, screenHeight = 1280, xdpi = 320, ydpi = 320, density = Density.XHIGH, fontScale = 1.3f)
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, showSystemUi = false, maxPercentDifference = 0.0)

    private val step = if (device == "phone") 640 else 400
    private fun tab(name: String, tab: String, parts: Int = 2, content: @Composable () -> Unit) {
        for (part in 2..parts + 1) paparazzi.snapshot("$name-$part") { HallowTheme(dark) { Root { Shell(tab, "nas.example.com", "connected", {}, badge = Samples.status.attention.size) {
            Box(Modifier.fillMaxSize().wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(3600.dp).offset(y = (-step * (part - 1)).dp)) { content() }
        } } } }
    }

    @Test fun overview() = tab("more-overview", "overview", parts = 3) { OverviewScreen(Samples.main()) }
    @Test fun containers() = tab("more-containers", "containers", parts = 1) { ContainersScreen(Samples.main(), {}) }
    @Test fun alerts() = tab("more-alerts", "alerts", parts = 1) { AlertsScreen(Samples.main(), notifyOn = true, notifyBlocked = true) }
    @Test fun settings() = tab("more-settings", "settings", parts = 2) {
        SettingsScreen(SettingsView("http://192.168.1.20:8095", "https://nas.example.com", "tunnel", "Pixel 9", Samples.NOW - 3 * 86400_000L, notify = true, notifyInfo = true, notifyBlocked = true, version = "1.0",
            now = Samples.NOW, error = "The tunnel address doesn't look right - like nas.example.com"), {}, {}, {}, {}, {}, {}, {}, {})
    }
}
