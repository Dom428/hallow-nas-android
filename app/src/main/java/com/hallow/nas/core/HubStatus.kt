// Hallow NAS for Android - the one-line status Hallow Hub shows for this app (the Hallow Hub contract, version 1, section 1):
// "Healthy", "2 alerts", "Can't reach your NAS", "Pair this phone again", "Not paired yet"; 1.1 (agent 1.1): "1 new alert" (not acknowledged
// or muted yet) and "Full around 12 Mar" (a volume filling up within 90 days, nothing else wrong). Plain words only, from the facts the phone
// already keeps (paired or not, the last check's outcome and its alert count). Never a container, a volume, a drive, an address or a name.
// HubStatusProvider (content://com.hallow.nas.hubstatus/status) answers with the row built here; only Hallow Hub may read it.
package com.hallow.nas.core

object HubStatus {
    const val CONTRACT = 1
    const val MAX_LINE = 60
    const val OK = "ok"; const val ATTENTION = "attention"; const val OFF = "off"; const val SETUP = "setup"
    val STATES = setOf(OK, ATTENTION, OFF, SETUP)
    /** the columns, in the contract's order */
    val COLUMNS = arrayOf("state", "line", "updated_at", "contract")

    class Row(val state: String, line: String, val updatedAt: Long) {
        val line: String = line.trim().take(MAX_LINE)
        init { require(state in STATES) { "unknown state $state" } }
        /** the values for the one row, in [COLUMNS] order */
        fun values(): Array<Any> = arrayOf(state, line, updatedAt, CONTRACT)
        override fun toString() = "$state: $line"
    }

    fun alerts(n: Long) = if (n == 1L) "1 alert" else "$n alerts"
    fun newAlerts(n: Long) = if (n == 1L) "1 new alert" else "$n new alerts"
    /** 1.1: "Full around 12 Mar" when a volume would be full within this many days (and nothing else needs you) */
    const val FULL_SOON_DAYS = 90L

    /** reads only: paired, the last check's problem, its time, the alert count */
    fun of(s: Settings, now: Long): Row {
        val at = s.lastTry ?: s.pairedAt ?: now
        return when {
            !s.paired -> Row(SETUP, "Not paired yet", now)
            s.problem == "unpaired" -> Row(ATTENTION, "Pair this phone again", at)
            s.problem == "unreachable" -> Row(ATTENTION, "Can't reach your NAS", at)
            s.lastOk == null -> Row(ATTENTION, "Not checked yet", at)
            s.alertCount > 0 -> Row(ATTENTION, if (s.newAlerts > 0) newAlerts(s.newAlerts) else alerts(s.alertCount), s.lastOk ?: at)
            else -> {
                val full = s.fullSoonAt?.takeIf { it > now && it - now < FULL_SOON_DAYS * 86_400_000L }
                Row(OK, if (full != null) "Full around " + Format11.day(full, now) else "Healthy", s.lastOk ?: at)
            }
        }
    }
}
