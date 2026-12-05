// Hallow NAS for Android - the frame around every screen: the name and your NAS (with a dot: reachable or not) at the top, the screen, a
// toast, a confirmation sheet, and the bottom navigation (Overview, Containers, Alerts, Backups, Settings). Every screen is a plain
// composable fed with plain data and callbacks, so the screenshot tests draw them with made-up data and no network.
package com.hallow.nas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val NAV = listOf(Triple("overview", "Overview", "gauge-high"), Triple("containers", "Containers", "box-open"), Triple("alerts", "Alerts", "bell"),
    Triple("backups", "Backups", "box-archive"), Triple("settings", "Settings", "gear"))

/** a question before an action: [danger] makes the yes button red */
data class Ask(val title: String, val text: String, val yes: String, val danger: Boolean = false, val run: () -> Unit)

@Composable fun Root(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(P.bg)) { content() }

/** link: "connected" / "trying" / "offline" (the dot beside your NAS's name) */
@Composable
fun Shell(tab: String, server: String, link: String, onTab: (String) -> Unit, toast: String? = null, nav: Boolean = true, title: String? = null, onBack: (() -> Unit)? = null,
          badge: Int = 0, ask: Ask? = null, onAskDone: () -> Unit = {}, right: (@Composable () -> Unit)? = null,
          /** 1.1: a sheet over everything (ChoiceSheet) */ overlay: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = if (onBack != null) 6.dp else 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) { IconAction("arrow-left", "Back", onBack, tint = P.text); Spacer(Modifier.width(4.dp)) }
                if (title != null) Title(title, Modifier.weight(1f).padding(vertical = 8.dp), size = 20)
                else Row(Modifier.weight(1f).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("HALLOW", color = P.accentText, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(" NAS", color = P.text, fontSize = 17.sp, maxLines = 1)
                    Spacer(Modifier.width(12.dp))
                    if (server.isNotEmpty()) {
                        val dot = when (link) { "connected" -> P.good; "trying" -> P.warn; else -> P.bad }
                        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(dot)); Spacer(Modifier.width(6.dp))
                        Text(server, color = P.soft, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    }
                }
                if (right != null) right()
            }
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                content()
                if (toast != null) Box(Modifier.align(Alignment.BottomCenter).padding(16.dp).clip(RoundedCornerShape(10.dp)).background(if (P.dark) P.panelHi else P.text).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(toast, color = if (P.dark) P.text else P.bg, fontSize = 14.sp)
                }
            }
            // five labels share the width: their text grows with the phone's font size up to 1.15x (then stays), so "Containers" fits
            val labelSize = with(LocalDensity.current) { (11f * minOf(fontScale, 1.15f) / fontScale).sp }
            val badgeSize = with(LocalDensity.current) { (9f / fontScale).sp }
            if (nav) Row(Modifier.fillMaxWidth().background(P.panel).navigationBarsPadding().padding(horizontal = 2.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
                for ((id, label, icon) in NAV) {
                    val on = id == tab
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = label) { onTab(id) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) P.accent.copy(alpha = 0.16f) else P.panel).padding(horizontal = 14.dp, vertical = 5.dp)) { FaIcon(icon, if (on) P.accentText else P.muted, 18.dp) }
                            if (id == "alerts" && badge > 0) Box(Modifier.align(Alignment.TopEnd).size(17.dp).clip(RoundedCornerShape(8.dp)).background(P.bad), contentAlignment = Alignment.Center) {
                                Text(if (badge > 9) "9+" else "$badge", color = Color.White, fontSize = badgeSize, lineHeight = badgeSize, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(label, color = if (on) P.text else P.muted, fontSize = labelSize, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (overlay != null) overlay()
        if (ask != null) AskSheet(ask, onAskDone)
    }
}

/** the confirmation, drawn in the window itself (so the screenshot tests see it) */
@Composable fun AskSheet(ask: Ask, done: () -> Unit) =
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(remember { MutableInteractionSource() }, null) { done() }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.panel).clickable(remember { MutableInteractionSource() }, null) { }
            .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 10.dp)) {
            Title(ask.title, Modifier.padding(end = 8.dp), size = 18)
            Spacer(Modifier.height(8.dp))
            Body(ask.text, Modifier.padding(end = 8.dp), color = P.soft)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Ghost("Cancel", done)
                Spacer(Modifier.width(6.dp))
                SoftButton(ask.yes, { done(); ask.run() }, color = if (ask.danger) P.bad else P.accentText)
            }
        }
    }

/** a scrolling page with the Hallow margins */
@Composable fun Page(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }

@Composable fun Off(text: String, icon: String = "circle-info") = Card { Row(verticalAlignment = Alignment.CenterVertically) { FaIcon(icon, P.muted, 16.dp); Spacer(Modifier.width(12.dp)); MutedText(text, size = 13, modifier = Modifier.weight(1f)) } }
