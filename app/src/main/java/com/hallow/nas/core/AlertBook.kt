// Hallow NAS for Android - which alerts become notifications. Each agent alert has a stable id and is cleared when it's resolved, so:
//   - an alert is notified once, however often it's seen (the 30-minute check, the long-poll while the app is open, both at once);
//   - when a full status no longer lists it, it's forgotten, so if it comes back later it's notified again;
//   - info alerts (an image update is available) only when that switch is on; they still count as seen, so turning it on later
//     doesn't bring a burst of old ones;
//   - at most 3 notifications at a time, then one "and N more";
//   - 1.1: a muted alert (an id or its whole kind, muted on any phone or the PC) or an acknowledged one (someone has seen it) is never
//     notified - it still counts as seen, so unmuting it doesn't bring a late notification.
// Notification words are made here from the alert's kind and level only - never the agent's own text, so never a container, file,
// folder, path or drive name.
package com.hallow.nas.core

data class Pick(val notify: List<Alert>, val more: Int, val notified: Map<String, Long>)

object AlertBook {
    const val MAX = 3

    /** [full] true when [alerts] is the whole current list (/api/status), false for a long-poll's new ones */
    fun pick(alerts: List<Alert>, notified: Map<String, Long>, full: Boolean, notify: Boolean, includeInfo: Boolean): Pick {
        val keep = if (full) notified.filterKeys { id -> alerts.any { it.id == id } } else notified
        val out = LinkedHashMap(keep)
        val fresh = ArrayList<Alert>()
        for (a in alerts.distinctBy { it.id }) {
            if (a.id in out) continue
            out[a.id] = a.since ?: 0L
            if (notify && !a.muted && !a.ack && (includeInfo || a.level != "info")) fresh += a
        }
        // the most serious first
        val sorted = fresh.sortedWith(compareBy({ rank(it.level) }, { -(it.since ?: 0L) }))
        return Pick(sorted.take(MAX), maxOf(0, sorted.size - MAX), out)
    }

    private fun rank(level: String) = when (level) { "critical", "error", "failing" -> 0; "warning" -> 1; else -> 2 }

    /** the notification's words: plain, from the kind and level only */
    fun words(a: Alert): String {
        val k = a.kind.lowercase()
        return when {
            k == Local.AGENT -> "Can't reach your NAS - it hasn't answered for a while"
            k == Local.AGENT_UPDATE -> "An update is available for your NAS's agent"
            k == "storage" -> "A storage volume will be full soon"
            k == "update" && a.id.startsWith("update:service:") -> "An update is available for a Hallow service"
            "backup" in k -> "A backup is overdue"
            "drive" in k || "smart" in k -> if (a.level == "critical" || "fail" in k) "A drive is failing - check it soon" else "A drive needs attention"
            "volume" in k || "storage" in k || "space" in k || "full" in k || "disk" in k -> "A storage volume is nearly full"
            "service" in k || "hallow" in k -> "A Hallow service is down"
            "update" in k || "image" in k -> "An update is available for a container"
            "container" in k || "exit" in k || "health" in k -> "A container stopped or is unhealthy"
            else -> if (a.level == "info") "Something new on your NAS" else "Your NAS needs attention"
        }
    }

    fun moreWords(n: Int) = if (n == 1) "And 1 more alert - open Hallow NAS" else "And $n more alerts - open Hallow NAS"
}
