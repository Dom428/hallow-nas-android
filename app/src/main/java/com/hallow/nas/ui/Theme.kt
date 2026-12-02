// Hallow NAS for Android - the Hallow modern look (as Hallow Places, Keys, Remote and Photos for Android): dark and light, calm Panel
// cards instead of lines, the Hallow orange only on each screen's main action, the selected tab and switches, quiet ghost buttons, small
// uppercase section labels, Font Awesome icons everywhere.
package com.hallow.nas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class Palette(
    val dark: Boolean, val bg: Color, val panel: Color, val panelHi: Color, val line: Color, val text: Color, val muted: Color, val soft: Color,
    val accent: Color, val accentText: Color, val onAccent: Color, val good: Color, val warn: Color, val bad: Color, val lilac: Color, val blue: Color,
)

// Remote's Theme.xaml (dark) and the Hallow light palette (Look.cs); in light, the accent as text is darkened to read on white (4.5:1)
val DarkPalette = Palette(true, Color(0xFF16121C), Color(0xFF211B2A), Color(0xFF2E2639), Color(0xFF3A3248), Color(0xFFECE8F4), Color(0xFF8F88A0), Color(0xFFCFC8DC),
    Color(0xFFF07820), Color(0xFFF07820), Color(0xFF1A0E04), Color(0xFF6ED28C), Color(0xFFF0BE5A), Color(0xFFFF6B6B), Color(0xFFA98BE0), Color(0xFF5AB4F0))
val LightPalette = Palette(false, Color(0xFFF6F4FA), Color(0xFFFFFFFF), Color(0xFFEEEAF5), Color(0xFFDAD3E6), Color(0xFF1E1A26), Color(0xFF6B6478), Color(0xFF423B50),
    Color(0xFFF07820), Color(0xFFB04F00), Color(0xFF1A0E04), Color(0xFF1E7A45), Color(0xFF8A5800), Color(0xFFC2333F), Color(0xFF7A5CC0), Color(0xFF1565C0))

val LocalPalette = staticCompositionLocalOf { DarkPalette }
val P: Palette @Composable get() = LocalPalette.current

@Composable
fun HallowTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.panel, onSurface = p.text, onBackground = p.text, surfaceVariant = p.panelHi, outline = p.line, surfaceContainerHigh = p.panel)
        else lightColorScheme(primary = p.accent, onPrimary = p.onAccent, background = p.bg, surface = p.panel, onSurface = p.text, onBackground = p.text, surfaceVariant = p.panelHi, outline = p.line, surfaceContainerHigh = p.panel)
    CompositionLocalProvider(LocalPalette provides p) { MaterialTheme(colorScheme = scheme, content = content) }
}

// ---- Font Awesome icons (FaData.kt, made by tools/gen-icons.ps1 from the same Font Awesome Free 7.3.1 the PC uses)
object Fa {
    private val cache = HashMap<String, ImageVector>()
    private val box = Regex("""^M0 0L0 0M(\d+) (\d+)L""")
    fun vector(name: String): ImageVector? {
        val d = FaData.solid[name] ?: return null
        synchronized(cache) {
            return cache.getOrPut(name) {
                val m = box.find(d); val w = m?.groupValues?.get(1)?.toFloat() ?: 512f; val h = m?.groupValues?.get(2)?.toFloat() ?: 512f
                ImageVector.Builder(name = name, defaultWidth = (w / 32f).dp, defaultHeight = (h / 32f).dp, viewportWidth = w, viewportHeight = h)
                    .addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black)).build()
            }
        }
    }
}

@Composable fun FaIcon(name: String, tint: Color, size: Dp = 16.dp, modifier: Modifier = Modifier, desc: String? = null) {
    val v = Fa.vector(name) ?: return
    Icon(v, contentDescription = desc, tint = tint, modifier = modifier.size(size))
}

/** small uppercase semibold section label in Muted, with an icon */
@Composable fun Section(text: String, modifier: Modifier = Modifier, top: Int = 20, icon: String? = null) =
    Row(modifier.padding(top = top.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { FaIcon(icon, P.muted, 11.dp); Spacer(Modifier.width(7.dp)) }
        Text(text.uppercase(), color = P.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
    }

@Composable fun Title(text: String, modifier: Modifier = Modifier, size: Int = 22) = Text(text, color = P.text, fontSize = size.sp, fontWeight = FontWeight.SemiBold, modifier = modifier, maxLines = 2, overflow = TextOverflow.Ellipsis)
@Composable fun Body(text: String, modifier: Modifier = Modifier, color: Color = P.text, maxLines: Int = Int.MAX_VALUE) =
    Text(text, color = color, fontSize = 14.sp, lineHeight = 20.sp, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable fun MutedText(text: String, modifier: Modifier = Modifier, size: Int = 12, color: Color = P.muted, maxLines: Int = Int.MAX_VALUE) =
    Text(text, color = color, fontSize = size.sp, lineHeight = (size + 5).sp, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
@Composable fun Big(text: String, color: Color = P.text, size: Int = 28, modifier: Modifier = Modifier) =
    Text(text, color = color, fontSize = size.sp, fontWeight = FontWeight.SemiBold, modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** the one filled accent action of a screen */
@Composable fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: String? = null) =
    Button(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = P.accent, contentColor = P.onAccent, disabledContainerColor = P.panelHi, disabledContentColor = P.muted)) {
        if (icon != null) { FaIcon(icon, if (enabled) P.onAccent else P.muted, 15.dp); Spacer(Modifier.width(9.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

/** a quiet button with a soft fill (secondary actions inside cards) */
@Composable fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null, enabled: Boolean = true, on: Boolean = false, color: Color? = null) =
    Row(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).background(if (on) P.accent.copy(alpha = 0.18f) else P.panelHi).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        val c = color ?: if (!enabled) P.muted else if (on) P.accentText else P.text
        if (icon != null) { FaIcon(icon, c, 14.dp); if (text.isNotEmpty()) Spacer(Modifier.width(8.dp)) }
        if (text.isNotEmpty()) Text(text, color = c, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

/** quiet secondary action: no fill or line */
@Composable fun Ghost(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = P.soft, icon: String? = null) =
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 40.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
        if (icon != null) { FaIcon(icon, color, 14.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }

/** an icon-only action - 44 dp to tap, with its words for TalkBack */
@Composable fun IconAction(icon: String, desc: String, onClick: () -> Unit, tint: Color = P.soft, modifier: Modifier = Modifier, size: Int = 44) =
    Box(modifier.size(size.dp).clip(RoundedCornerShape((size / 2).dp)).clickable(onClickLabel = desc, onClick = onClick), contentAlignment = Alignment.Center) { FaIcon(icon, tint, 18.dp, desc = desc) }

/** a calm card: Panel surface, no border */
@Composable fun Card(modifier: Modifier = Modifier, alert: Boolean = false, content: @Composable () -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (alert) P.warn.copy(alpha = if (P.dark) 0.14f else 0.16f) else P.panel).padding(horizontal = 16.dp, vertical = 14.dp)) { content() }

/** a card's head line: icon, title, and something on the right */
@Composable fun CardHead(icon: String, title: String, right: (@Composable () -> Unit)? = null, tint: Color = P.muted) =
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        FaIcon(icon, tint, 13.dp); Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), color = P.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, modifier = Modifier.weight(1f), maxLines = 1)
        if (right != null) right()
    }

@Composable fun Pill(text: String, selected: Boolean, icon: String? = null, onClick: () -> Unit) =
    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(if (selected) P.panelHi else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { FaIcon(icon, if (selected) P.accentText else P.muted, 13.dp); Spacer(Modifier.width(7.dp)) }
        Text(text, color = if (selected) P.text else P.muted, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }

/** a small status badge: dot + words */
@Composable fun Badge(text: String, color: Color) =
    Row(Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(color)); Spacer(Modifier.width(6.dp))
        Text(text, color = if (P.dark) color else P.text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }

/** a leading icon in a small rounded square (settings rows, list rows) */
@Composable fun Lead(icon: String, tint: Color = P.soft, bg: Color = P.panelHi, size: Int = 36) =
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(9.dp)).background(bg), contentAlignment = Alignment.Center) { FaIcon(icon, tint, (size * 0.45f).dp) }

/** a list row: icon, title, muted second line, something on the right; tap for the whole row */
@Composable fun ListRow(icon: String, title: String, detail: String? = null, onClick: (() -> Unit)? = null, tint: Color = P.soft, right: (@Composable () -> Unit)? = null) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Lead(icon, tint); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Body(title, maxLines = 2); if (detail != null) MutedText(detail, maxLines = 3) }
        if (right != null) { Spacer(Modifier.width(10.dp)); right() }
    }

@Composable fun SwitchRow(title: String, detail: String?, checked: Boolean, icon: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Lead(icon); Spacer(Modifier.width(14.dp)) }
        Column(Modifier.weight(1f)) { Body(title, color = if (enabled) P.text else P.muted); if (detail != null) MutedText(detail) }
        Spacer(Modifier.width(12.dp))
        AccentSwitch(checked, onChange, enabled)
    }

@Composable fun AccentSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, enabled: Boolean = true) =
    Switch(checked = checked, onCheckedChange = onChange, enabled = enabled, colors = SwitchDefaults.colors(
        checkedTrackColor = P.accent, checkedThumbColor = Color.White, checkedBorderColor = P.accent,
        uncheckedTrackColor = P.panelHi, uncheckedThumbColor = P.muted, uncheckedBorderColor = P.line,
        disabledCheckedTrackColor = P.accent.copy(alpha = 0.38f), disabledCheckedThumbColor = P.panel, disabledUncheckedTrackColor = P.panelHi, disabledUncheckedThumbColor = P.line))

@Composable fun accentSliderColors() = SliderDefaults.colors(thumbColor = P.accent, activeTrackColor = P.accent, inactiveTrackColor = P.panelHi, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)

@Composable fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, oneLine: Boolean = true, keyboard: KeyboardType = KeyboardType.Text, minLines: Int = 1, imeSearch: (() -> Unit)? = null) =
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = oneLine, minLines = minLines, maxLines = if (oneLine) 1 else 5, modifier = modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, autoCorrectEnabled = false, imeAction = if (imeSearch != null) androidx.compose.ui.text.input.ImeAction.Search else androidx.compose.ui.text.input.ImeAction.Default),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { imeSearch?.invoke() }),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = P.text), shape = RoundedCornerShape(8.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = P.accent, unfocusedBorderColor = P.line, focusedLabelColor = P.accentText, unfocusedLabelColor = P.muted,
            focusedContainerColor = P.panel, unfocusedContainerColor = P.panel, cursorColor = P.accent))

/** a thin progress bar */
@Composable fun Bar(fraction: Float, color: Color = P.accent, modifier: Modifier = Modifier) =
    Box(modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(P.panelHi)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(5.dp).clip(RoundedCornerShape(3.dp)).background(color))
    }
