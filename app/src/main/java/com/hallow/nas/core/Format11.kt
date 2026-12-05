// Hallow NAS for Android 1.1 - more numbers in words: rates, small percentages, spans of time and days ("12 Mar"), in the phone's time zone.
// Month names are fixed English (the app's words are English), so "12 Sep" is the same on every phone.
package com.hallow.nas.core

import java.time.Instant
import java.time.ZoneId
import java.util.Locale

object Format11 {
    private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    /** bytes a second: "1.2 MB/s" */
    fun rate(bps: Double?): String = if (bps == null || bps < 0) "-" else Format.bytes(Math.round(bps)) + "/s"

    /** a percentage, one decimal under 10 ("0.4%", "7.5%", "23%") */
    fun pct(v: Double?): String = when {
        v == null -> "-"
        v < 10 -> String.format(Locale.UK, "%.1f%%", v.coerceAtLeast(0.0)).replace(".0%", "%")
        else -> "${Math.round(v.coerceAtMost(100.0))}%"
    }

    /** "12 Mar" (within about ten months of [now]), else "12 Mar 2028" */
    fun day(t: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(t).atZone(zone)
        val s = "${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"
        return if (Math.abs(t - now) < 300 * 86_400_000L) s else "$s ${d.year}"
    }

    /** "14:05" */
    fun clock(t: Long, zone: ZoneId = ZoneId.systemDefault()): String { val d = Instant.ofEpochMilli(t).atZone(zone); return String.format(Locale.UK, "%02d:%02d", d.hour, d.minute) }

    /** "12 Mar 14:05" */
    fun dayClock(t: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()) = day(t, now, zone) + " " + clock(t, zone)

    /** a length of time: "under a minute", "45 min", "3 h 10 min", "2 days" */
    fun span(ms: Long): String {
        val m = ms / 60_000
        return when {
            m < 1 -> "under a minute"
            m < 60 -> "$m min"
            m < 24 * 60 -> "${m / 60} h" + (if (m % 60 != 0L) " ${m % 60} min" else "")
            else -> (m / 1440).let { "$it day${if (it == 1L) "" else "s"}" }
        }
    }
}
