// Hallow NAS for Android - what the screens, the 30-minute check and the long-poll share: a signed client for the paired agent, a status
// refresh that keeps the facts Hallow Hub's line is made from, and new alerts -> notifications (AlertBook decides which, once each).
// 1.1: the phone's own alerts - "agent unreachable" after two failed check-ins in a row (or 30 minutes), once, cleared when it answers
// (Reachability), and "agent update available" for an agent 1.0.
package com.hallow.nas

import android.content.Context
import com.hallow.nas.core.AgentClient
import com.hallow.nas.core.AlertBook
import com.hallow.nas.core.Alert
import com.hallow.nas.core.Local
import com.hallow.nas.core.Reachability
import com.hallow.nas.core.NotPaired
import com.hallow.nas.core.Settings
import com.hallow.nas.core.Status

object Nas {
    @Volatile var onChange: (() -> Unit)? = null

    fun client(ctx: Context): AgentClient? {
        val s = Stores.settings(ctx)
        val id = s.deviceId ?: return null
        val key = KeystoreSigner.get(s.keyAlias) ?: return null
        return AgentClient(s.addresses(), id, key, onAnswer = { if (s.preferred != it) s.preferred = it })
    }

    /** GET /api/status -> the cache, Hub's facts and notifications. null when it didn't work (the reason is in settings.problem) */
    fun refresh(ctx: Context, quiet: Boolean = false, now: Long = System.currentTimeMillis()): Status? {
        val s = Stores.settings(ctx)
        val c = client(ctx) ?: return null
        return try {
            val text = c.statusText()
            val st = Status.parse(text)
            s.answered(text, st, now)
            answered(ctx, s, now)
            alerts(ctx, s, st.alerts, full = true, quiet = quiet)
            onChange?.invoke()
            st
        } catch (e: NotPaired) { s.failed("unpaired", now); answered(ctx, s, now); onChange?.invoke(); null }
        catch (e: Exception) { s.failed("unreachable", now); unreachable(ctx, s, now, quiet); onChange?.invoke(); null }
    }

    /** the agent answered: an open "agent unreachable" goes into the local history and its notification away */
    private fun answered(ctx: Context, s: Settings, now: Long) {
        val step = Reachability.answered(s.reach, now)
        if (step.cleared || s.reach.fails > 0) s.reach = step.reach
        if (step.cleared) Notices.cancel(ctx, Local.AGENT_ID)
    }

    /** the check-in couldn't reach the agent: after the second time in a row (or 30 minutes), one notification */
    private fun unreachable(ctx: Context, s: Settings, now: Long, quiet: Boolean) {
        val step = Reachability.failed(s.reach, now)
        s.reach = step.reach
        val a = step.reach.alert
        if (step.raised && a != null && !quiet && s.notify && Notices.canPost(ctx)) Notices.alerts(ctx, listOf(a), 0)
    }

    /** the phone's own alerts that belong in a full list (so a full list never forgets them): an agent 1.0 -> its update */
    fun local(s: Settings): List<Alert> = listOfNotNull(s.status()?.takeIf { it.needsAgentUpdate }?.let { Local.updateAlert(null) })

    /** new alerts -> notifications, each once ([quiet]: the app is open and shows them - seen, not notified) */
    fun alerts(ctx: Context, s: Settings, list: List<Alert>, full: Boolean, quiet: Boolean = false) {
        val p = AlertBook.pick(if (full) list + local(s) else list, s.notified, full, !quiet && s.notify && Notices.canPost(ctx), s.notifyInfo)
        s.notified = p.notified
        Notices.alerts(ctx, p.notify, p.more)
    }
}
