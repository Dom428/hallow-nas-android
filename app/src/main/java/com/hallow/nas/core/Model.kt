// Hallow NAS for Android - what the agent's GET /api/status says (the Hallow NAS agent contract, "Read API"), as plain data, read with
// the app's own small JSON reader. Anything missing reads as "unknown" rather than failing the whole status.
package com.hallow.nas.core

data class Host(val uptimeSec: Long?, val cpu: Double?, val mem: Double?, val temp: Double?)
data class Volume(val name: String, val usedBytes: Long, val totalBytes: Long,
                  /** agent 1.1: when it would be full at its growth over 30 days (null = not filling up / too little history), bytes a day */
                  val fullAt: Long? = null, val growthBytesPerDay: Long? = null) {
    val fraction: Double get() = if (totalBytes > 0) usedBytes.toDouble() / totalBytes else 0.0
}
data class Drive(val name: String, val model: String?, val temp: Double?, val health: String)
data class Container(val name: String, val image: String, val state: String, val health: String?, val startedAt: String?, val hallow: Boolean, val updateAvailable: Boolean?,
                     /** agent 1.0 extras: the agent itself or in its protected list (never stopped, restarted or updated from the phone); an earlier image kept */
                     val protected: Boolean = false, val canRollback: Boolean? = null,
                     /** 1.5 (sent by agents 1.0 and 1.1 beyond the contract): how it last stopped - its exit code and whether it ran out of memory -, the agent
                      *  itself, and its compose project (searched too) */
                     val exitCode: Int? = null, val oomKilled: Boolean = false, val self: Boolean = false, val project: String? = null) {
    val running: Boolean get() = state.equals("running", true)
}
data class Service(val id: String, val version: String?, val latest: String?, val healthy: Boolean?, val label: String? = null) {
    val name: String get() = label ?: when (id) { "places" -> "Hallow Places"; "assist" -> "Hallow Assist"; else -> "Hallow " + id.replaceFirstChar { it.uppercase() } }
    val updateAvailable: Boolean get() = version != null && latest != null && latest != version
}
data class Backup(val kind: String, val lastWrite: Long?, val sizeBytes: Long?)
data class Alert(val id: String, val level: String, val kind: String, val text: String, val since: Long?,
                 /** agent 1.1: the occurrence (the id of the event that raised it), acknowledged (seen by someone), muted (never notified) */
                 val key: Long? = null, val ack: Boolean = false, val muted: Boolean = false)

data class Status(
    val agent: String, val version: String, val host: Host, val volumes: List<Volume>, val drives: List<Drive>, val containers: List<Container>,
    val services: List<Service>, val backups: List<Backup>, val alerts: List<Alert>,
    /** agent 1.0: false when its .env keeps it read-only (container actions are refused); null when it doesn't say */
    val actions: Boolean? = null,
    /** agent 1.1: what it can do beyond 1.0 ("history", "storage", "alerts-centre", "logs-since") and the warning threshold (percent full) */
    val features: List<String> = emptyList(), val fullPercent: Int? = null,
) {
    fun can(feature: String) = feature in features
    /** an agent 1.0 (no features): the phone offers its update instead of graphs, storage trends and the alerts centre */
    val needsAgentUpdate: Boolean get() = features.isEmpty()

    /** alerts that need you (info, such as "an image update is available", doesn't count) */
    val attention: List<Alert> get() = alerts.filter { it.level != "info" }

    companion object {
        fun parse(text: String): Status = from(Json.obj(text))

        fun from(m: Map<String, Any?>): Status {
            val h = m.obj("host")
            return Status(
                m.str("agent") ?: "Hallow NAS agent", m.str("version") ?: "",
                Host(h.num("uptime")?.toLong(), h.num("cpu"), h.num("mem"), h.num("temp")),
                m.objs("volumes").map { Volume(it.str("name") ?: "", it.num("usedBytes")?.toLong() ?: 0, it.num("totalBytes")?.toLong() ?: 0, time(it["fullAt"]), it.num("growthBytesPerDay")?.toLong()) },
                m.objs("drives").map { Drive(it.str("name") ?: "", it.str("model"), it.num("temp"), it.str("health") ?: "unknown") },
                m.objs("containers").map { Container(it.str("name") ?: "", it.str("image") ?: "", it.str("state") ?: "unknown", it.str("health"), timeText(it["startedAt"]),
                    it.bool("hallow"), (it["updateAvailable"] as? Boolean), it.bool("protected"), it["canRollback"] as? Boolean,
                    it.int("exitCode"), it.bool("oomKilled"), it.bool("self"), it.str("composeProject")) },
                m.objs("services").map { Service(it.str("id") ?: "", it.str("version"), it.str("latest"), it["healthy"] as? Boolean, it.str("name")) },
                m.objs("backups").map { Backup(it.str("kind") ?: "", time(it["lastWrite"]), it.num("sizeBytes")?.toLong()) },
                alerts(m.objs("alerts")),
                m["actions"] as? Boolean,
                m.list("features").filterIsInstance<String>(), m.int("fullPercent"),
            )
        }

        fun alerts(l: List<Map<String, Any?>>): List<Alert> = l.mapNotNull { a ->
            val id = a.str("id") ?: a.num("id")?.let { Json.write(it) } ?: return@mapNotNull null
            Alert(id, a.str("level") ?: "warning", a.str("kind") ?: "", a.str("text") ?: "", time(a["since"]),
                a.num("key")?.toLong(), a.has("ack") && a["ack"] != false, a.bool("muted"))
        }

        /** a time as the agent sends it: unix ms, unix seconds or an ISO-8601 text -> unix ms */
        fun time(v: Any?): Long? = when (v) {
            is Number -> v.toLong().let { if (it in 1..99_999_999_999L) it * 1000 else it }
            is String -> try { java.time.Instant.parse(v).toEpochMilli() } catch (e: Exception) { v.toLongOrNull()?.let { time(it) } }
            else -> null
        }
        private fun timeText(v: Any?): String? = when (v) { null -> null; is String -> v; else -> time(v)?.let { java.time.Instant.ofEpochMilli(it).toString() } }
    }
}
