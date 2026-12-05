// Hallow NAS for Android 1.1 - the alerts centre (agent 1.1, shared by the PC app and every phone): GET /api/alerts?days=7 - the open alerts,
// a history of every occurrence (when it was raised and cleared, who acknowledged it) and the mutes in force. Acknowledge one occurrence,
// an alert's open occurrence or all (POST /api/alerts/ack), mute an alert id or its whole kind for an hour, a day, a week or until
// unmuted (POST /api/alerts/mute) and unmute (POST /api/alerts/unmute). Muted and acknowledged alerts are never notified (AlertBook).
package com.hallow.nas.core

data class Acked(val at: Long?, val by: String)

/** one occurrence of an alert ([open] = not cleared yet) */
data class Occurrence(
    val key: Long?, val id: String, val level: String, val kind: String, val text: String, val since: Long?, val cleared: Long?,
    val ack: Acked?, val open: Boolean, val muted: Boolean,
) {
    /** new = nobody has acknowledged it, and it isn't muted */
    val fresh: Boolean get() = open && ack == null && !muted
}

data class MuteRule(val target: String, val until: Long?, val by: String?, val at: Long?)

data class Centre(val open: List<Occurrence>, val history: List<Occurrence>, val mutes: List<MuteRule>) {
    val fresh: List<Occurrence> get() = open.filter { it.fresh }
    /** the mute that covers an alert (its id first, then its kind) */
    fun muteFor(id: String, kind: String): MuteRule? = mutes.firstOrNull { it.target == id } ?: mutes.firstOrNull { it.target == Mutes.kindTarget(kind) }

    companion object {
        fun parse(text: String): Centre {
            val m = Json.obj(text)
            fun occ(o: Map<String, Any?>, open: Boolean?) = Occurrence(
                o.num("key")?.toLong(), o.str("id") ?: "", o.str("level") ?: "warning", o.str("kind") ?: "", o.str("text") ?: "", Status.time(o["since"]),
                Status.time(o["cleared"]), o.obj("ack")?.let { a -> Acked(Status.time(a["at"]), a.str("by") ?: "someone") },
                open ?: (o["open"] as? Boolean ?: (o["cleared"] == null)), o.bool("muted"))
            return Centre(m.objs("open").map { occ(it, true) }, m.objs("history").map { occ(it, null) },
                m.objs("mutes").mapNotNull { x -> x.str("target")?.let { MuteRule(it, Status.time(x["until"]), x.str("by"), Status.time(x["at"])) } })
        }
    }
}

object Mutes {
    /** the agent's kinds - a whole kind can be muted */
    val KINDS = listOf("volume", "storage", "drive", "container", "service", "backup", "update")

    /** how long: hours (null = until unmuted) and the words */
    val CHOICES: List<Pair<Int?, String>> = listOf(1 to "For 1 hour", 24 to "For 1 day", 168 to "For 1 week", null to "Until I unmute it")

    fun kindTarget(kind: String) = "kind:$kind"
    fun canMuteKind(kind: String) = kind in KINDS

    /** "storage" -> "full soon" (for "Mute all full soon alerts") */
    fun kindWords(kind: String) = when (kind) {
        "volume" -> "volume full"; "storage" -> "full soon"; "drive" -> "drive"; "container" -> "container"; "service" -> "Hallow service"
        "backup" -> "backup"; "update" -> "update"; else -> kind
    }

    /** what a mute covers, in words */
    fun targetWords(target: String) = if (target.startsWith("kind:")) "All ${kindWords(target.removePrefix("kind:"))} alerts" else "One alert"

    /** "for 3 more hours" / "until 12 Mar 14:05" / "until you unmute it" */
    fun untilWords(m: MuteRule, now: Long): String = when {
        m.until == null -> "until you unmute it"
        m.until - now < 3_600_000L -> "for under an hour more"
        m.until - now < 86_400_000L -> "for ${(m.until - now) / 3_600_000L} more hour${if ((m.until - now) / 3_600_000L == 1L) "" else "s"}"
        else -> "until " + Format11.dayClock(m.until, now)
    }

    fun body(target: String, hours: Int?): String {
        require(hours == null || hours in 1..8784) { "1 to 8784 hours" }
        return Json.write(if (hours == null) linkedMapOf("target" to target) else linkedMapOf<String, Any?>("target" to target, "hours" to hours))
    }
    fun unmuteBody(target: String): String = Json.write(linkedMapOf("target" to target))
}

object Acks {
    fun key(key: Long): String = Json.write(linkedMapOf("key" to key))
    fun id(id: String): String = Json.write(linkedMapOf("id" to id))
    fun all(): String = Json.write(linkedMapOf("all" to true))
}
