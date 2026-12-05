// 1.1: the new long screens below the fold (laid out at full length and shifted up a screen at a time, like TallSnapshotTest) - Graphs'
// containers, Storage's folders, the alerts centre's mutes and history, Overview's new buttons - dark and light, phone and small at 1.3x.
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
import com.hallow.nas.core.History
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.TimeZone

@RunWith(Parameterized::class)
class Tall11SnapshotTest(private val device: String, private val dark: Boolean) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}-{1}")
        fun params() = listOf("phone", "small13").flatMap { d -> listOf(arrayOf<Any>(d, true), arrayOf<Any>(d, false)) }
    }
    init { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val config = if (device == "phone") DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2400, xdpi = 480, ydpi = 480, density = Density.XXHIGH)
        else DeviceConfig.NEXUS_5.copy(screenWidth = 720, screenHeight = 1280, xdpi = 320, ydpi = 320, density = Density.XHIGH, fontScale = 1.3f)
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, showSystemUi = false, maxPercentDifference = 0.0)

    private val step = if (device == "phone") 640 else 400
    private fun tall(name: String, title: String?, parts: Int, content: @Composable () -> Unit) {
        for (part in 2..parts + 1) paparazzi.snapshot("$name-$part") { HallowTheme(dark) { Root {
            Shell(if (title == null) "overview" else "alerts", "nas.example.com", "connected", {}, nav = title == null || title == "Alerts", title = title?.takeIf { it != "Alerts" }, onBack = if (title == null || title == "Alerts") null else ({})) {
                Box(Modifier.fillMaxSize().wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(4800.dp).offset(y = (-step * (part - 1)).dp)) { content() }
            }
        } } }
    }
    private val m11 = Samples.main(Samples11.status11)

    @Test fun graphs() = tall("v11-more-graphs", "Graphs", parts = 3) { GraphsScreen(GraphsView(History.DAY, Samples11.history()), {}, {}) }
    @Test fun storage() = tall("v11-more-storage", "Storage", parts = 2) { StorageScreen(StorageView(Samples11.storage), Samples11.NOW, {}, {}, {}) }
    @Test fun alerts() = tall("v11-more-alerts", "Alerts", parts = 4) {
        AlertsCentreScreen(m11, CentreView(Samples11.centre, reach = Samples11.reachPast), notifyOn = true, notifyBlocked = false, {}, {}, {}, {}, {})
    }
    @Test fun overview() = tall("v11-more-overview", null, parts = 2) { OverviewScreen(m11, onStorage = {}, onGraphs = {}) }
}
