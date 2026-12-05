// Hallow NAS for Android 1.1 - the agent 1.1 calls, signed like every other (AgentClient): history, storage, the warning threshold, the
// alerts centre (acknowledge, mute, unmute) and a container's log since a time. Each throws NotPaired / Refused / Unreachable as before.
package com.hallow.nas.core

fun AgentClient.history(range: String): History {
    require(range in History.RANGES) { "range is 24h or 7d" }
    return History.parse(ok(call("GET", "/api/history?range=$range")).text)
}

fun AgentClient.storage(): StorageInfo = StorageInfo.parse(ok(call("GET", "/api/storage")).text)

/** the warning threshold (percent full) the agent uses now */
fun AgentClient.fullPercent(): Int = ok(call("GET", "/api/settings")).json.int("fullPercent") ?: 90

/** sets the warning threshold for the PC app and every phone; returns what the agent keeps */
fun AgentClient.setFullPercent(n: Int): Int = ok(call("PUT", "/api/settings", Threshold.body(n))).json.int("fullPercent") ?: n

fun AgentClient.alertsCentre(days: Int = 7): Centre = Centre.parse(ok(call("GET", "/api/alerts?days=${days.coerceIn(1, 30)}")).text)

/** how many were acknowledged */
fun AgentClient.ackKey(key: Long): Int = ok(call("POST", "/api/alerts/ack", Acks.key(key))).json.int("acked") ?: 0
fun AgentClient.ackId(id: String): Int = ok(call("POST", "/api/alerts/ack", Acks.id(id))).json.int("acked") ?: 0
fun AgentClient.ackAll(): Int = ok(call("POST", "/api/alerts/ack", Acks.all())).json.int("acked") ?: 0

/** mutes an alert id or "kind:<kind>" for [hours] (null = until unmuted); returns the mutes in force */
fun AgentClient.mute(target: String, hours: Int?): List<MuteRule> = mutesOf(ok(call("POST", "/api/alerts/mute", Mutes.body(target, hours))).text)
fun AgentClient.unmute(target: String): List<MuteRule> = mutesOf(ok(call("POST", "/api/alerts/unmute", Mutes.unmuteBody(target))).text)
private fun mutesOf(text: String) = Centre.parse(text).mutes

/** the newest lines of a container's log with their times ([since] null: the last 200) */
fun AgentClient.logsSince(name: String, since: String?): List<LogLine> = LogTail.parse(ok(call("GET", LogTail.path(name, since))).text)
