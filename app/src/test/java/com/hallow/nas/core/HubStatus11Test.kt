package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

// 1.1: Hallow Hub's line with an agent 1.1 - "1 new alert" (not acknowledged or muted yet), "2 alerts" when all are seen, "Full around
// 12 Feb" when a volume fills up within 90 days and nothing else is wrong - still plain words only, the contract's 4 columns.
class HubStatus11Test {
    @Before fun utc() { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val now = java.time.Instant.parse("2026-12-01T12:00:00Z").toEpochMilli()
    private fun paired() = Settings(MemoryKv()).apply {
        savePairing(Paired("d0123", "http://192.168.1.20:8095"), "hallow-nas-device-x", "http://192.168.1.20:8095", "https://nas.secret-domain.example", "Zoë's phone", now - 3600_000)
    }
    private fun st(alerts: String, fullAt: String = "null") = """{"version":"1.1","features":["history","storage","alerts-centre","logs-since"],
        "volumes":[{"name":"secret-volume","usedBytes":50,"totalBytes":100,"fullAt":$fullAt}],"alerts":[$alerts]}"""
    private fun a(id: String, ack: Boolean, muted: Boolean, level: String = "warning") =
        """{"id":"$id","level":"$level","kind":"container","text":"secret-container","key":1,"ack":${if (ack) """{"at":"2026-12-01T10:00:00Z","by":"p"}""" else "null"},"muted":$muted}"""

    private fun line(text: String): String { val s = paired(); s.answered(text, Status.parse(text), now); return HubStatus.of(s, now).toString() }

    @Test fun newAlerts() {
        assertEquals("attention: 1 new alert", line(st(a("x:1", false, false) + "," + a("x:2", true, false))))
        assertEquals("attention: 2 new alerts", line(st(a("x:1", false, false) + "," + a("x:2", false, false) + "," + a("u", false, false, "info"))))
        assertEquals("attention: 2 alerts", line(st(a("x:1", true, false) + "," + a("x:2", false, true))))   // all seen or muted
    }

    @Test fun fullSoon() {
        assertEquals("ok: Full around 12 Feb", line(st("", "\"2027-02-12T00:00:00.000Z\"")))
        assertEquals("ok: Healthy", line(st("", "\"2027-09-12T00:00:00.000Z\"")))   // too far off to mention
        assertEquals("ok: Healthy", line(st("")))
        assertEquals("attention: 1 new alert", line(st(a("storage:v:soon", false, false), "\"2027-01-12T00:00:00.000Z\"")))   // an alert first
    }

    @Test fun anAgent10KeepsTheOldLines() {
        val old = """{"version":"1.0","alerts":[{"id":"a","level":"warning","kind":"container","text":"x"}]}"""
        assertEquals("attention: 1 alert", line(old))
        val s = paired(); s.answered(old, Status.parse(old), now); assertEquals(-1L, s.newAlerts)
    }

    @Test fun plainWordsOnly() {
        for (l in listOf(line(st(a("x:1", false, false))), line(st("", "\"2027-02-12T00:00:00.000Z\"")), line(st(a("x:1", true, false))))) {
            val text = l.substringAfter(": ")
            assertTrue(text, text.length <= HubStatus.MAX_LINE)
            assertTrue(text, Regex("^[A-Za-z0-9 ']+$").matches(text))
            for (w in listOf("secret", "192.168", "nas.", "d0123", "Zoë", "volume", "container")) assertFalse("$text has $w", text.contains(w, ignoreCase = true))
        }
        assertEquals(4, HubStatus.of(paired(), now).values().size)
    }
}
