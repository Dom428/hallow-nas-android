// Hallow NAS for Android - numbers in words: sizes, percentages, uptime and "5 min ago".
package com.hallow.nas.core

import java.util.Locale

object Format {
    fun bytes(b: Long?): String {
        if (b == null || b < 0) return "-"
        val units = listOf("B", "KB", "MB", "GB", "TB", "PB")
        var v = b.toDouble(); var i = 0
        while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
        return if (i == 0) "$b B" else String.format(Locale.UK, if (v >= 100) "%.0f %s" else "%.1f %s", v, units[i])
    }

    /** the agent sends CPU and memory as percent, 0-100 */
    fun percent(v: Double?): String = if (v == null) "-" else "${Math.round(v.coerceIn(0.0, 100.0))}%"
    fun fraction(v: Double): Double = (v / 100.0).coerceIn(0.0, 1.0)

    fun temp(c: Double?): String = if (c == null) "-" else "${Math.round(c)} °C"   // never "°C" alone on a line

    fun uptime(sec: Long?): String {
        if (sec == null || sec < 0) return "-"
        val d = sec / 86400; val h = (sec % 86400) / 3600; val m = (sec % 3600) / 60
        return when {
            d > 0 -> "$d day${if (d == 1L) "" else "s"} $h h"
            h > 0 -> "$h h $m min"
            else -> "$m min"
        }
    }

    fun ago(t: Long?, now: Long): String {
        if (t == null) return "never"
        val s = (now - t) / 1000
        return when {
            s < 60 -> "just now"
            s < 3600 -> "${s / 60} min ago"
            s < 86400 -> "${s / 3600} h ago"
            s < 2 * 86400 -> "yesterday"
            else -> "${s / 86400} days ago"
        }
    }
}
