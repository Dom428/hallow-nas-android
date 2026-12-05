// Hallow NAS for Android 1.1 - a container's live log (agent 1.1): new lines every few seconds while this screen is open (the activity
// polls; this draws), following the newest unless paused, a search with its match count, Copy (the lines shown, marked sensitive) and
// Restart (asked first). Lines are shown without their time prefix; tokens and keys are masked by the agent before they leave the NAS.
package com.hallow.nas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hallow.nas.core.LogLine
import com.hallow.nas.core.LogTail

/** [loaded] the first look came back; [error] the last look's problem (the lines already shown stay) */
data class LogView(val name: String, val lines: List<LogLine> = emptyList(), val paused: Boolean = false, val query: String = "", val loaded: Boolean = false,
                   val error: String? = null, val message: String? = null, val refused: Boolean = false, val busy: String? = null)

/** the search words marked in a line (any case) */
fun highlight(text: String, query: String, color: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val q = query.trim()
    if (q.isEmpty()) return@buildAnnotatedString
    var i = text.indexOf(q, ignoreCase = true)
    while (i >= 0) { addStyle(SpanStyle(background = color), i, i + q.length); i = text.indexOf(q, i + q.length, ignoreCase = true) }
}

/** the top bar's buttons: pause / resume and copy */
@Composable fun LogsActions(v: LogView, onPause: () -> Unit, onCopy: () -> Unit) = Row {
    IconAction(if (v.paused) "play" else "pause", if (v.paused) "Resume the live log" else "Pause the live log", onPause, size = 48)
    IconAction("copy", "Copy the lines shown", onCopy, size = 48)
}

@Composable
fun LogsScreen(v: LogView, onQuery: (String) -> Unit, onRestart: () -> Unit, onResume: () -> Unit) =
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(v.query, onQuery, "Search the log")
        val shown = LogTail.search(v.lines, v.query)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val state = when {
                v.paused -> "Paused"
                !v.loaded -> "Loading..."
                else -> "Live - new lines every few seconds"
            }
            Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (v.query.isNotBlank()) Body(LogTail.matches(shown.size), color = P.text)
                MutedText(state + " · " + (if (v.lines.size == 1) "1 line" else "${v.lines.size} lines"), size = 12, color = if (v.paused) P.warn else P.muted)
            }
            Spacer(Modifier.width(8.dp))
            if (v.paused) SoftButton("Resume", onResume, icon = "play")
            else SoftButton(if (v.busy == "restart") "Working..." else "Restart", onRestart, icon = "rotate", enabled = v.busy == null)
        }
        if (v.message != null) Card(alert = v.refused) {
            Row(verticalAlignment = Alignment.CenterVertically) { FaIcon(if (v.refused) "ban" else "circle-check", if (v.refused) P.warn else P.good, 15.dp); Spacer(Modifier.width(10.dp)); Body(v.message, Modifier.weight(1f)) }
        }
        if (v.error != null) MutedText(v.error, color = P.warn, size = 12)
        val list = rememberLazyListState()
        val mark = P.accent.copy(alpha = 0.32f)
        // follow the newest line while live (and not searching)
        LaunchedEffect(shown.size, v.paused) { if (!v.paused && v.query.isBlank() && shown.isNotEmpty()) list.scrollToItem(shown.size - 1) }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(P.panelHi)) {
            when {
                !v.loaded && v.lines.isEmpty() -> MutedText("Loading...", Modifier.padding(12.dp))
                v.lines.isEmpty() -> MutedText("No log lines yet", Modifier.padding(12.dp))
                shown.isEmpty() -> MutedText("Nothing in the last ${v.lines.size} lines matches", Modifier.padding(12.dp))
                else -> LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(10.dp)) {
                    itemsIndexed(shown, key = { i, _ -> i }) { _, l ->
                        Text(highlight(l.text.ifEmpty { " " }, v.query, mark), color = P.text, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(vertical = 3.dp))
                    }
                }
            }
        }
        MutedText("The newest ${LogTail.CAP} lines at most. Tokens and keys are masked by your NAS.", size = 11)
    }
