// Hallow Hub update popup - SHARED FILE, version 2 (HubUpdate.VERSION). The same file is in every Hallow phone app, always at
// app/src/main/java/com/hallow/hubupdate/HubUpdate.kt; Hallow Hub for Android keeps the reference copy. Never change it in one app only:
// change Hub's copy, bump VERSION, and copy it into every app - each app's HubUpdateTest checks its copy is Hub's, byte for byte.
//
// When the app opens or comes back to the front (at most every 15 minutes) it asks Hallow Hub - only the real one: the package com.hallow.hub,
// signed with Hallow Hub's certificate, whose provider content://com.hallow.hub.updates belongs to that package - for the newest version
// of this app on your PC. When Hub's list is over an hour old it asks Hub to check the PC, then asks Hub again a minute later (up to
// three times) so a new version shows on this open, not the next one (version 2). Newer: a calm bottom sheet, "<App> <version> is ready", the notes, Update (opens Hub on this app, which starts
// the update - Android still asks when it needs to) and Later (24 hours; a newer version shows again). Below Hub's minimum: "This version
// is too old to work with your PC apps", and Later lasts an hour at most. No Hub, something else calling itself com.hallow.hub, or Hub 1.2
// and older (no provider): nothing shows and nothing breaks. "Tell me when an update is ready" off in the app's Settings: nothing shows.
// It needs no permission and no internet - only <queries><package android:name="com.hallow.hub" /></queries> in the manifest.
package com.hallow.hubupdate

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

object HubUpdate {
    /** this file's version - every app's copy must be the same as Hub's */
    const val VERSION = 2
    const val HUB = "com.hallow.hub"
    const val HUB_ACTIVITY = "com.hallow.hub.MainActivity"
    const val AUTHORITY = "com.hallow.hub.updates"
    /** Hallow Hub's signing certificate, SHA-256 (HUB-CONTRACT.md) - the only Hub these apps believe */
    const val HUB_CERT_SHA256 = "400D71F574403E0C4EA48D0373A4EBFBA2BA622A20F1737C999D48DBE35C0D00"
    const val ACTION_SHOW_APP = "com.hallow.hub.action.SHOW_APP"
    const val EXTRA_PACKAGE = "package"
    const val CALL_REFRESH = "refresh"
    const val COL_NAME = "latestVersionName"
    const val COL_CODE = "latestVersionCode"
    const val COL_MIN = "minSupportedVersionCode"
    const val COL_NOTES = "notes"
    const val COL_AT = "checkedAt"
    /** ask Hub (a quick question on the phone) at most this often while the app comes to the front */
    const val CHECK_EVERY_MS = 15 * 60_000L
    /** Hub's list older than this: ask Hub to check the PC */
    const val REFRESH_AFTER_MS = 3_600_000L
    /** after asking Hub to check the PC: ask Hub again this soon, this many times */
    const val RECHECK_MS = 60_000L
    const val RECHECKS = 3
    const val SNOOZE_MS = 24 * 3_600_000L
    const val TOO_OLD_SNOOZE_MS = 3_600_000L
    const val NOTES_MAX = 200
    /** the words for each app's Settings switch */
    const val SETTING = "Tell me when an update is ready"
    const val SETTING_DETAIL = "A note from Hallow Hub when your PC has a newer version of this app"
    const val TOO_OLD = "This version is too old to work with your PC apps"
    const val GET_HUB = "Hallow Hub isn't on this phone. Get it from the Hallow folder in your OneDrive, then tap Update again."
    fun uri(pkg: String): String = "content://$AUTHORITY/app/$pkg"
    private val ver = Regex("^\\d{1,6}(\\.\\d{1,6}){0,3}$")

    /** one row from Hub, checked; null when it doesn't follow the contract */
    fun latest(row: Map<String, Any?>): Latest? {
        val name = row[COL_NAME] as? String ?: return null
        val code = (row[COL_CODE] as? Number)?.toLong() ?: return null
        if (!ver.matches(name) || code < 1 || code > Int.MAX_VALUE) return null
        val min = (row[COL_MIN] as? Number)?.toLong()?.takeIf { it in 1..code }
        val notes = notes(row[COL_NOTES] as? String)
        val at = (row[COL_AT] as? Number)?.toLong()?.coerceAtLeast(0) ?: 0
        return Latest(name, code, min, notes, at)
    }

    /** plain words, one paragraph, at most 200 characters */
    fun notes(s: String?): String {
        val t = (s ?: "").replace(Regex("[\\p{Cntrl}]"), " ").replace(Regex(" {2,}"), " ").trim()
        return if (t.length <= NOTES_MAX) t else t.take(NOTES_MAX - 3).trimEnd() + "..."
    }

    /** what Hub says about this app - only once it's the real Hub, with the provider; anything that goes wrong counts as "nothing" */
    fun ask(src: HubSource, pkg: String): HubAnswer = try {
        when {
            !src.installed() -> HubAnswer.NoHub
            !src.signedByHub() -> HubAnswer.WrongCert
            !src.hasProvider() -> HubAnswer.OldHub
            else -> src.rows(pkg)?.firstOrNull()?.let { latest(it) }?.let { HubAnswer.Found(it) } ?: HubAnswer.Nothing
        }
    } catch (e: Exception) { HubAnswer.Nothing }

    /** the popup to show now, or null: off in Settings, no answer from the real Hub, up to date, or Later still running */
    fun decide(own: Long, answer: HubAnswer, state: HubUpdateState, now: Long): Offer? {
        if (!state.notify) return null
        val l = (answer as? HubAnswer.Found)?.latest ?: return null
        val tooOld = l.minSupported != null && own < l.minSupported
        if (!tooOld && l.versionCode <= own) return null
        if (snoozed(state, l.versionCode, tooOld, now)) return null
        return Offer(if (tooOld) OfferKind.TOO_OLD else OfferKind.READY, l)
    }

    /** Hub answered with a list over an hour old: ask it to check the PC */
    fun stale(a: HubAnswer, now: Long): Boolean = a is HubAnswer.Found && now - a.latest.checkedAt > REFRESH_AFTER_MS

    /** how long until the next question to Hub: a minute after asking it to check the PC (up to 3 times in a row), else 15 minutes */
    fun nextWait(refreshAsked: Boolean, rechecksDone: Int): Long = if (refreshAsked && rechecksDone < RECHECKS) RECHECK_MS else CHECK_EVERY_MS

    /** Later: this version for 24 hours (too old: 1 hour); a newer version isn't covered */
    fun later(offer: Offer, state: HubUpdateState, now: Long): HubUpdateState =
        state.copy(snoozedCode = offer.latest.versionCode, snoozedAt = now, snoozedUntil = now + if (offer.kind == OfferKind.TOO_OLD) TOO_OLD_SNOOZE_MS else SNOOZE_MS)

    private fun snoozed(s: HubUpdateState, code: Long, tooOld: Boolean, now: Long): Boolean {
        if (s.snoozedCode < code || now < s.snoozedAt) return false   // a newer version, or the clock went back: show it
        val until = if (tooOld) minOf(s.snoozedUntil, s.snoozedAt + TOO_OLD_SNOOZE_MS) else s.snoozedUntil
        return now < until
    }

    fun title(app: String, o: Offer): String = if (o.kind == OfferKind.TOO_OLD) TOO_OLD else "$app ${o.latest.versionName} is ready"
    fun body(app: String, o: Offer): String {
        val notes = o.latest.notes.ifBlank { "A newer version is on your PC." }
        return if (o.kind == OfferKind.TOO_OLD) "$app ${o.latest.versionName} is ready on your PC. $notes" else notes
    }
}

/** the newest version of this app on your PC, as Hub knows it */
data class Latest(val versionName: String, val versionCode: Long, val minSupported: Long?, val notes: String, val checkedAt: Long)

sealed class HubAnswer {
    /** Hallow Hub isn't on this phone */
    object NoHub : HubAnswer()
    /** something called com.hallow.hub that isn't signed with Hallow Hub's certificate - never believed */
    object WrongCert : HubAnswer()
    /** Hallow Hub 1.2 or older: no update provider */
    object OldHub : HubAnswer()
    /** Hub answered nothing (no list yet, this app isn't on it, or Hub refused) */
    object Nothing : HubAnswer()
    data class Found(val latest: Latest) : HubAnswer()
}

enum class OfferKind { READY, TOO_OLD }
data class Offer(val kind: OfferKind, val latest: Latest)

/** what the app keeps (its own small preferences file, so older settings files are never touched): the switch and Later */
data class HubUpdateState(val notify: Boolean = true, val snoozedCode: Long = 0, val snoozedAt: Long = 0, val snoozedUntil: Long = 0) {
    fun format(): String = "1|${if (notify) 1 else 0}|$snoozedCode|$snoozedAt|$snoozedUntil"
    companion object {
        /** anything missing or unreadable: the defaults (on, nothing snoozed) */
        fun parse(s: String?): HubUpdateState {
            val p = s?.split('|') ?: return HubUpdateState()
            if (p.size < 5 || p[0] != "1") return HubUpdateState()
            return HubUpdateState(p[1] != "0", p[2].toLongOrNull() ?: 0, p[3].toLongOrNull() ?: 0, p[4].toLongOrNull() ?: 0)
        }
    }
}

/** Hub as this app sees it (Android's PackageManager and ContentResolver; a fake in tests) */
interface HubSource {
    fun installed(): Boolean
    fun signedByHub(): Boolean
    /** the provider exists and belongs to com.hallow.hub */
    fun hasProvider(): Boolean
    fun rows(pkg: String): List<Map<String, Any?>>?
    /** asks Hub to check the PCs soon (Hub does it at most every 15 minutes) */
    fun refresh() {}
}

class AndroidHubSource(ctx: Context) : HubSource {
    private val app = ctx.applicationContext
    private val pm = app.packageManager
    override fun installed(): Boolean = try { pm.getPackageInfo(HubUpdate.HUB, 0); true } catch (e: PackageManager.NameNotFoundException) { false }
    override fun signedByHub(): Boolean = try { pm.hasSigningCertificate(HubUpdate.HUB, bytes(HubUpdate.HUB_CERT_SHA256), PackageManager.CERT_INPUT_SHA256) } catch (e: Exception) { false }
    @Suppress("DEPRECATION")
    override fun hasProvider(): Boolean = try { pm.resolveContentProvider(HubUpdate.AUTHORITY, 0)?.packageName == HubUpdate.HUB } catch (e: Exception) { false }
    override fun rows(pkg: String): List<Map<String, Any?>>? {
        val c = app.contentResolver.acquireUnstableContentProviderClient(HubUpdate.AUTHORITY) ?: return null
        return try {
            c.query(Uri.parse(HubUpdate.uri(pkg)), null, null, null, null)?.use { cur ->
                val out = ArrayList<Map<String, Any?>>()
                while (cur.moveToNext() && out.size < 2) {
                    val m = HashMap<String, Any?>()
                    for (i in 0 until cur.columnCount) m[cur.getColumnName(i)] = when (cur.getType(i)) {
                        Cursor.FIELD_TYPE_INTEGER -> cur.getLong(i)
                        Cursor.FIELD_TYPE_STRING -> cur.getString(i)
                        else -> null
                    }
                    out += m
                }
                out
            }
        } catch (e: Exception) { null } finally { try { c.close() } catch (_: Exception) { } }
    }
    override fun refresh() {
        val c = app.contentResolver.acquireUnstableContentProviderClient(HubUpdate.AUTHORITY) ?: return
        try { c.call(HubUpdate.CALL_REFRESH, null, null) } catch (_: Exception) { } finally { try { c.close() } catch (_: Exception) { } }
    }
    private fun bytes(hex: String) = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

/** the app's side at run time: its preferences, the check, Update and Later. One for the process. */
object HubUpdates {
    private const val PREFS = "hallow_hub_update"
    /** the popup waiting to show (Compose state, so every screen sees it go) */
    var offer by mutableStateOf<Offer?>(null)
    /** the switch as Compose state (Settings shows it) */
    var notifyOn by mutableStateOf(true)
    @Volatile private var lastAsk = 0L
    @Volatile private var nextAsk = 0L
    @Volatile private var rechecks = 0

    fun load(ctx: Context): HubUpdateState = try {
        HubUpdateState.parse(ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("state", null))
    } catch (e: Exception) { HubUpdateState() }
    fun save(ctx: Context, s: HubUpdateState) {
        try { ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("state", s.format()).apply() } catch (_: Exception) { }
    }
    /** for the app's Settings: "Tell me when an update is ready" */
    fun enabled(ctx: Context): Boolean = load(ctx).notify.also { notifyOn = it }
    fun setEnabled(ctx: Context, on: Boolean) {
        save(ctx, load(ctx).copy(notify = on)); notifyOn = on
        if (!on) offer = null else lastAsk = 0
    }

    fun ownCode(ctx: Context): Long = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode } catch (e: Exception) { Long.MAX_VALUE }

    /** ms until the next check is due (0 = now) */
    fun due(now: Long): Long = if (lastAsk <= 0 || now < lastAsk) 0 else (nextAsk - now).coerceAtLeast(0)

    /** asks Hub now (call off the main thread) and returns the popup to show; asks Hub to check the PCs when its list is over an hour old,
     *  then asks again a minute later (up to [HubUpdate.RECHECKS] times) so the answer arrives while the app is still open */
    fun check(ctx: Context, src: HubSource = AndroidHubSource(ctx), now: Long = System.currentTimeMillis()): Offer? {
        lastAsk = now; nextAsk = now + HubUpdate.CHECK_EVERY_MS
        val state = load(ctx); notifyOn = state.notify
        if (!state.notify) return null
        val a = HubUpdate.ask(src, ctx.packageName)
        val stale = HubUpdate.stale(a, now)
        if (stale) try { src.refresh() } catch (_: Exception) { }
        val wait = HubUpdate.nextWait(stale, rechecks)
        rechecks = if (stale && wait == HubUpdate.RECHECK_MS) rechecks + 1 else 0
        nextAsk = now + wait
        return HubUpdate.decide(ownCode(ctx), a, state, now)
    }

    fun later(ctx: Context, o: Offer) { save(ctx, HubUpdate.later(o, load(ctx), System.currentTimeMillis())); offer = null }

    /** Update: Hub opens on this app and starts the update. False when the real Hub isn't there (the popup then says where to get it). */
    fun openHub(ctx: Context, src: HubSource = AndroidHubSource(ctx)): Boolean {
        if (!src.installed() || !src.signedByHub()) return false
        return try {
            ctx.startActivity(Intent(HubUpdate.ACTION_SHOW_APP).setClassName(HubUpdate.HUB, HubUpdate.HUB_ACTIVITY)
                .putExtra(HubUpdate.EXTRA_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            offer = null; true
        } catch (e: Exception) { false }
    }
}

/** the colours the popup takes from the app's own theme */
@Immutable
data class HubUpdateLook(
    val panel: Color, val panelHi: Color, val text: Color, val muted: Color, val accent: Color, val onAccent: Color, val warn: Color,
    val scrim: Color = Color(0x8C000000),
)

/**
 * put this last inside the app's main screen (in a Box that fills it). It checks when the app comes to the front (at most every 15 minutes)
 * and shows the sheet only while [allowed] - the app's main screen, never a call, lock-screen, autofill or compose/send surface.
 */
@Composable
fun HubUpdatePrompt(app: String, look: HubUpdateLook, allowed: Boolean) {
    val ctx = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val wait = HubUpdates.due(System.currentTimeMillis())
                if (wait > 0) delay(wait)
                else HubUpdates.offer = withContext(Dispatchers.IO) { try { HubUpdates.check(ctx) } catch (e: Exception) { null } }
            }
        }
    }
    val o = HubUpdates.offer
    var noHub by remember(o) { mutableStateOf(false) }
    if (allowed && o != null) {
        BackHandler { HubUpdates.later(ctx, o) }
        HubUpdateSheet(app, o, look, noHub, onUpdate = { if (!HubUpdates.openHub(ctx)) noHub = true }, onLater = { HubUpdates.later(ctx, o) })
    }
}

/** the sheet itself: a quiet scrim and a card at the bottom - the app's accent only on Update */
@Composable
fun HubUpdateSheet(app: String, offer: Offer, look: HubUpdateLook, hubMissing: Boolean, onUpdate: () -> Unit, onLater: () -> Unit) {
    val tooOld = offer.kind == OfferKind.TOO_OLD
    Box(Modifier.fillMaxSize().background(look.scrim).clickable(remember { MutableInteractionSource() }, null) { }, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(look.panel)
            .verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (tooOld) look.warn else look.accent))
                Spacer(Modifier.width(8.dp))
                Text((if (tooOld) "Update needed" else "Update ready").uppercase(), color = look.muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, maxLines = 1)
            }
            Spacer(Modifier.height(8.dp))
            Text(HubUpdate.title(app, offer), color = look.text, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(6.dp))
            Text(HubUpdate.body(app, offer), color = look.muted, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 8, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton("Later", false, look, Modifier.weight(1f), onLater)
                SheetButton("Update", true, look, Modifier.weight(1f), onUpdate)
            }
            if (hubMissing) {
                Spacer(Modifier.height(10.dp))
                Text(HubUpdate.GET_HUB, color = look.text, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(look.panelHi).padding(horizontal = 12.dp, vertical = 9.dp))
            }
        }
    }
}

@Composable
private fun SheetButton(text: String, accent: Boolean, look: HubUpdateLook, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp)).background(if (accent) look.accent else look.panelHi).clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, color = if (accent) look.onAccent else look.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
