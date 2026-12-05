// Hallow NAS for Android 1.1 - the alerts the phone raises itself (the agent can't say it's unreachable):
//   - "agent unreachable": the check-in (the 30-minute WorkManager check, and the status refresh while the app is open) couldn't reach the
//     agent twice in a row, or for 30 minutes or more. Notified once, kept in a small local history shown in the alerts centre, and
//     cleared as soon as the agent answers again.
//   - "agent update available": the agent answered but is 1.0 (its /api/status has no "features") - graphs, storage trends and the alerts
//     centre need agent 1.1, installed from the Hallow NAS PC app (Phone access). Info, like an image update.
// Plain facts only (times); never an address.
package com.hallow.nas.core

object Local {
    /** the kinds of the phone's own alerts (AlertBook words them; never a name or an address) */
    const val AGENT = "agent"
    const val AGENT_UPDATE = "agent-update"
    const val AGENT_ID = "local:agent:unreachable"
    const val UPDATE_ID = "local:agent:update"

    /** after this many failed check-ins in a row ... */
    const val FAILS = 2
    /** ... or this long without an answer */
    const val AFTER_MS = 30 * 60_000L
    /** the local history: 30 days, 50 at most */
    const val KEEP_MS = 30 * 86_400_000L
    const val MAX = 50

    const val UPDATE_TEXT = "Your NAS's agent is 1.0. Update it from the Hallow NAS PC app (Phone access) for graphs, storage trends and the alerts centre."
    fun updateAlert(since: Long?) = Alert(UPDATE_ID, "info", AGENT_UPDATE, UPDATE_TEXT, since)
}

/** a time the agent didn't answer: from the first failed check-in to the first answer after it ([to] null = still not answering) */
data class Outage(val from: Long, val to: Long?)

/** what the phone remembers about reaching the agent */
data class Reach(val fails: Int = 0, val firstFail: Long? = null, val open: Outage? = null, val history: List<Outage> = emptyList()) {
    /** the open outage as an alert for the screens and AlertBook */
    val alert: Alert? get() = open?.let { Alert(Local.AGENT_ID, "warning", Local.AGENT, "Your NAS's agent isn't answering this phone.", it.from) }

    fun toJson(): String = Json.write(linkedMapOf("fails" to fails, "firstFail" to firstFail, "open" to open?.let { o(it) }, "history" to history.map { o(it) }))
    private fun o(x: Outage) = linkedMapOf("from" to x.from, "to" to x.to)

    companion object {
        fun parse(text: String?): Reach = try {
            if (text.isNullOrBlank()) Reach() else {
                val m = Json.obj(text)
                fun out(x: Map<String, Any?>?) = x?.num("from")?.toLong()?.let { Outage(it, x.num("to")?.toLong()) }
                Reach(m.int("fails") ?: 0, m.num("firstFail")?.toLong(), out(m.obj("open")), m.objs("history").mapNotNull { out(it) })
            }
        } catch (e: Exception) { Reach() }
    }
}

/** one check-in's outcome: the new state, whether to raise (notify once) the unreachable alert, whether it just cleared */
data class ReachStep(val reach: Reach, val raised: Boolean, val cleared: Boolean)

object Reachability {
    /** the check-in couldn't reach the agent */
    fun failed(r: Reach, now: Long): ReachStep {
        val fails = r.fails + 1
        val first = r.firstFail ?: now
        if (r.open != null) return ReachStep(r.copy(fails = fails, firstFail = first), raised = false, cleared = false)
        return if (fails >= Local.FAILS || now - first >= Local.AFTER_MS) ReachStep(r.copy(fails = fails, firstFail = first, open = Outage(first, null)), raised = true, cleared = false)
        else ReachStep(r.copy(fails = fails, firstFail = first), raised = false, cleared = false)
    }

    /** the agent answered (anything, even "pair again"): an open outage goes into the history */
    fun answered(r: Reach, now: Long): ReachStep {
        val o = r.open
        val hist = if (o != null) listOf(o.copy(to = now)) + r.history else r.history
        return ReachStep(Reach(0, null, null, prune(hist, now)), raised = false, cleared = o != null)
    }

    fun prune(list: List<Outage>, now: Long): List<Outage> = list.filter { (it.to ?: now) >= now - Local.KEEP_MS }.take(Local.MAX)

    /** "Not answering for 45 min" / "Didn't answer for 45 min · back 2 h ago" - for the alerts centre */
    fun words(o: Outage, now: Long): String = if (o.to == null) "Not answering for " + Format11.span(now - o.from)
        else "Didn't answer for " + Format11.span(o.to - o.from) + " · back " + Format.ago(o.to, now)
}
