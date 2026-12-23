// Hallow NAS for Android 1.5 - plain logic behind the new bits, no Android in here (unit tested on the JVM):
// - Find: the Containers tab's search (name, image or compose project, any case) and its quiet filters (All / Running / Stopped /
//   Needs a look / Updates) with their counts;
// - only the actions your NAS will take: the agent refuses everything but "Check for an update" for itself, its protected list and when
//   it runs read-only, and Update / Roll back for the Hallow services (they update from the Hallow NAS PC app) - so the phone doesn't
//   offer what would only be refused, and says why in one line;
// - why a container stopped, from the exit code and out-of-memory flag the agent already sends;
// - "Forget this NAS" also removes this phone from your NAS (POST /api/devices/<this phone's id>/revoke, signed - a phone may remove
//   only itself), and what to say when that couldn't be done.
// Works the same with agent 1.0 and 1.1 (both send these fields and accept the revoke); nothing on the NAS or the PC app changes.
package com.hallow.nas.core

object Find {
    const val ALL = "all"; const val RUNNING = "running"; const val STOPPED = "stopped"; const val LOOK = "look"; const val UPDATES = "updates"
    val FILTERS = listOf(ALL to "All", RUNNING to "Running", STOPPED to "Stopped", LOOK to "Needs a look", UPDATES to "Updates")
    /** the search box shows from this many containers (a short list needs none); the filters show from 2 */
    const val SEARCH_FROM = 6

    fun stopped(c: Container) = c.state.equals("exited", true) || c.state.equals("dead", true) || c.state.equals("created", true)

    /** unhealthy, restarting over and over, out of memory, or stopped with an error */
    fun needsLook(c: Container): Boolean {
        val h = c.health?.lowercase()
        return (c.running && h == "unhealthy") || c.state.equals("restarting", true) || c.state.equals("dead", true) ||
            (stopped(c) && (c.oomKilled || (c.exitCode != null && c.exitCode != 0 && c.exitCode != 143)))
    }

    fun inFilter(c: Container, filter: String): Boolean = when (filter) {
        RUNNING -> c.running
        STOPPED -> !c.running
        LOOK -> needsLook(c)
        UPDATES -> c.updateAvailable == true
        else -> true
    }

    /** the query's words, each found (any case) in the name, the image or the compose project */
    fun inSearch(c: Container, query: String): Boolean {
        val words = query.trim().lowercase().split(' ', '\t').filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val hay = (c.name + " " + c.image + " " + (c.project ?: "")).lowercase()
        return words.all { hay.contains(it) }
    }

    fun apply(list: List<Container>, filter: String, query: String): List<Container> = list.filter { inFilter(it, filter) && inSearch(it, query) }

    /** how many each filter would show (before the search) */
    fun counts(list: List<Container>): Map<String, Int> = FILTERS.associate { (id, _) -> id to list.count { inFilter(it, id) } }

    /** a filter that shows nothing (and isn't All) is offered only while it's the one chosen */
    fun shown(counts: Map<String, Int>, chosen: String): List<Pair<String, String>> = FILTERS.filter { (id, _) -> id == ALL || id == chosen || (counts[id] ?: 0) > 0 }

    /** "3 of 12 containers" / "No containers match "photo"" */
    fun summary(shown: Int, total: Int, filter: String, query: String): String {
        val q = query.trim()
        if (shown == 0) return if (q.isNotEmpty()) "No containers match \"$q\"" + (if (filter != ALL) " in ${label(filter)}" else "") else "No containers are ${label(filter).lowercase()} right now"
        return if (shown == total) "$total containers" else "$shown of $total containers"
    }
    fun label(filter: String) = FILTERS.firstOrNull { it.first == filter }?.second ?: "All"
}

object Allowed {
    /** the actions this container's details offer (in this order); "Check for an update" is always allowed */
    fun actions(c: Container, readOnly: Boolean): List<String> {
        if (c.protected || c.self || readOnly) return listOf("check-update")
        return buildList {
            add("restart"); add(if (c.running) "stop" else "start"); add("check-update")
            if (!c.hallow) { add("update"); if (c.canRollback != false) add("rollback") }
        }
    }

    /** one line on why some actions aren't offered (null when all are) */
    fun why(c: Container, readOnly: Boolean): String? = when {
        c.self -> "This is the Hallow NAS agent itself - it never stops, restarts or updates itself. You can still check it for an update."
        c.protected -> "Protected - your NAS won't stop, restart or update it from a phone. You can still check it for an update."
        readOnly -> "Your NAS's agent is read-only, so it only checks for updates. Container actions are allowed in the agent's settings (ALLOW_ACTIONS in its .env)."
        c.hallow -> "A Hallow service: it's updated and rolled back from Hallow NAS on your PC (Services), which keeps its settings and checks the release."
        else -> null
    }

    /** the main Update button: only when an update is waiting and your NAS would do it */
    fun canUpdate(c: Container, readOnly: Boolean) = c.updateAvailable == true && "update" in actions(c, readOnly)
}

object StopWords {
    /** why it isn't running, in words (null while it runs, or when the agent didn't say) */
    fun of(c: Container): String? {
        if (c.running || !Find.stopped(c)) return null
        if (c.oomKilled) return "It ran out of memory and was stopped" + (c.exitCode?.let { " (exit code $it)" } ?: "")
        return when (val e = c.exitCode) {
            null -> null
            0 -> "It finished normally (exit code 0)"
            143 -> "It was asked to stop and did (exit code 143)"
            137 -> "It was stopped by force (exit code 137) - often a stop that took too long, or out of memory"
            else -> "It stopped with an error (exit code $e) - its log usually says why"
        }
    }

    /** the list's short line, only when it stopped badly: "Out of memory" / "Exit code 1" */
    fun short(c: Container): String? = when {
        c.running || !Find.stopped(c) -> null
        c.oomKilled -> "Out of memory"
        c.exitCode != null && c.exitCode != 0 && c.exitCode != 143 -> "Exit code ${c.exitCode}"
        else -> null
    }
}

/** what removing this phone from your NAS came to, when you forget it */
enum class Unpair { REMOVED, ALREADY_GONE, NOT_REACHED, REFUSED }

object Forget {
    const val QUESTION = "Forget this NAS?"
    const val DETAIL = "This phone is removed from your NAS's paired phones, and its key, addresses and everything it learned are removed from this phone. " +
        "If your NAS can't be reached right now, it's forgotten here anyway - then remove it in Hallow NAS on your PC. Nothing else on your NAS is touched."
    fun path(deviceId: String) = "/api/devices/" + AgentClient.enc(deviceId) + "/revoke"
    /** what the pairing screen says afterwards */
    fun words(r: Unpair): String = when (r) {
        Unpair.REMOVED -> "Forgotten - and removed from your NAS's paired phones"
        Unpair.ALREADY_GONE -> "Forgotten - your NAS had already removed this phone"
        Unpair.NOT_REACHED -> "Forgotten on this phone. Your NAS couldn't be reached - remove this phone in Hallow NAS on your PC (Phone access)"
        Unpair.REFUSED -> "Forgotten on this phone. Your NAS didn't remove it - remove this phone in Hallow NAS on your PC (Phone access)"
    }
}

/** asks your NAS to remove this phone (signed with its own key); never throws */
fun AgentClient.removeSelf(deviceId: String, timeout: Int = 8000): Unpair = try {
    val r = call("POST", Forget.path(deviceId), "{}", timeout = timeout)
    when {
        r.ok -> Unpair.REMOVED
        r.code == 404 || r.code == 401 && r.error.let { it == null || it == "unknown-device" || it == "bad-signature" } -> Unpair.ALREADY_GONE
        else -> Unpair.REFUSED
    }
} catch (e: Unreachable) { Unpair.NOT_REACHED } catch (e: Exception) { Unpair.NOT_REACHED }

/** the alerts centre's history: the last 7 or 30 days (the agent keeps 30) */
object CentreDays {
    val CHOICES = listOf("7" to "7 days", "30" to "30 days")
    fun of(s: String?): Int = if (s == "30") 30 else 7
    fun shownMax(days: Int) = if (days >= 30) 200 else 50
}
