// Hallow NAS for Android 1.1 - storage over time: GET /api/storage (agent 1.1) - each volume and shared folder with how full it is, a point
// every 3 hours for the last 30 days, its growth a day and, from a straight line through those 30 days, when it would be full ("Full around
// 12 Mar") and reach the warning threshold. The threshold (percent full, a whole number 50-99) is shared by the PC app and every phone:
// PUT /api/settings {"fullPercent": n}, asked first.
package com.hallow.nas.core

data class StorageItem(
    val name: String, val kind: String, val usedBytes: Long, val totalBytes: Long?, val percent: Double?,
    val growthBytesPerDay: Long?, val fullAt: Long?, val warnAt: Long?, val partial: Boolean, val measuredAt: Long?,
    /** (time, used bytes), oldest first */
    val points: List<Pair<Long, Long>>,
) {
    val folder: Boolean get() = kind == "folder"
    val fraction: Double get() = percent?.let { it / 100 } ?: totalBytes?.takeIf { it > 0 }?.let { usedBytes.toDouble() / it } ?: 0.0
}

data class StorageInfo(val fullPercent: Int, val soonDays: Int, val foldersMeasuredAt: Long?, val items: List<StorageItem>) {
    companion object {
        fun parse(text: String): StorageInfo {
            val m = Json.obj(text)
            return StorageInfo(m.int("fullPercent") ?: 90, m.int("soonDays") ?: 30, Status.time(m["foldersMeasuredAt"]), m.objs("items").map { i ->
                StorageItem(i.str("name") ?: "", i.str("kind") ?: "volume", i.num("usedBytes")?.toLong() ?: 0, i.num("totalBytes")?.toLong(), i.num("percent"),
                    i.num("growthBytesPerDay")?.toLong(), Status.time(i["fullAt"]), Status.time(i["warnAt"]), i.bool("partial"), Status.time(i["measuredAt"]),
                    i.list("points").mapNotNull { p -> (p as? List<*>)?.let { x -> val t = (x.getOrNull(0) as? Number)?.toLong(); val u = (x.getOrNull(1) as? Number)?.toLong(); if (t != null && u != null) t to u else null } })
            })
        }
    }
}

object StorageWords {
    /** under this a day it's "not filling up" (the agent's own line) */
    const val MIN_GROWTH = 16L * 1024 * 1024

    /** "Full around 12 Mar" / "Full now" / "Not filling up" / "Not full within 5 years" / "Not enough history yet" */
    fun full(i: StorageItem, now: Long): String = when {
        i.fullAt != null && i.fullAt <= now + 60_000 -> "Full now"
        i.fullAt != null -> "Full around " + Format11.day(i.fullAt, now)
        i.growthBytesPerDay == null -> "Not enough history yet"
        i.growthBytesPerDay < MIN_GROWTH -> "Not filling up"
        else -> "Not full within 5 years"
    }

    /** "Growing about 1.2 GB a day" / "Shrinking about 300 MB a day" / null (too little history, or about the same) */
    fun growth(i: StorageItem): String? {
        val g = i.growthBytesPerDay ?: return null
        return when {
            g >= MIN_GROWTH -> "Growing about ${Format.bytes(g)} a day"
            g <= -MIN_GROWTH -> "Shrinking about ${Format.bytes(-g)} a day"
            else -> "About the same for 30 days"
        }
    }

    /** "Warning at 85% around 3 Feb" / "Over the 85% warning" / null (not growing towards it) */
    fun warn(i: StorageItem, fullPercent: Int, now: Long): String? = when {
        (i.percent ?: (i.fraction * 100)) >= fullPercent && (i.totalBytes ?: 0) > 0 -> "Over the $fullPercent% warning"
        i.warnAt != null && i.warnAt <= now + 60_000 -> "Over the $fullPercent% warning"
        i.warnAt != null -> "Warning at $fullPercent% around " + Format11.day(i.warnAt, now)
        else -> null
    }

    /** the whole card in one sentence, for TalkBack */
    fun describe(i: StorageItem, fullPercent: Int, now: Long): String = listOfNotNull(
        "${if (i.folder) "Shared folder" else "Volume"} ${i.name}",
        if (i.totalBytes != null && i.totalBytes > 0) "${Format.bytes(i.usedBytes)} of ${Format.bytes(i.totalBytes)} used, ${Math.round(i.fraction * 100)}%" else "${Format.bytes(i.usedBytes)} used",
        full(i, now), growth(i), warn(i, fullPercent, now), if (i.partial) "measured in part" else null,
    ).joinToString(". ")
}

/** the warning threshold: a whole percent, 50 to 99 */
object Threshold {
    const val MIN = 50; const val MAX = 99
    fun valid(n: Int?) = n != null && n in MIN..MAX
    fun step(n: Int, by: Int) = (n + by).coerceIn(MIN, MAX)
    fun body(n: Int): String { require(valid(n)) { "The warning threshold is a whole percent from $MIN to $MAX" }; return Json.write(linkedMapOf("fullPercent" to n)) }
}
