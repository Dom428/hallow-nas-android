package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

// 1.1: storage over time - /api/storage parsed, "Full around 12 Mar" / "Not filling up" / "Not enough history yet", growth and the warning
// date in words, and the warning threshold (a whole 50-99, never sent otherwise).
class Storage11Test {
    @Before fun utc() { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val now = java.time.Instant.parse("2026-12-01T00:00:00Z").toEpochMilli()
    private val day = 86_400_000L
    private val text = """{"fullPercent":85,"soonDays":30,"foldersMeasuredAt":"2026-11-30T21:00:00.000Z","items":[
        {"name":"volume1","kind":"volume","usedBytes":600000000000,"totalBytes":1000000000000,"percent":60,"growthBytesPerDay":5000000000,
         "fullAt":"2027-02-19T00:00:00.000Z","warnAt":"2027-01-20T00:00:00.000Z","partial":false,"measuredAt":"2026-12-01T00:00:00.000Z",
         "points":[[${now - 2 * day},590000000000],[${now - day},595000000000],[$now,600000000000],["bad"],[1]]},
        {"name":"volume2","kind":"volume","usedBytes":300,"totalBytes":1000,"percent":30,"growthBytesPerDay":1000,"fullAt":null,"warnAt":null,"partial":false,"points":[]},
        {"name":"Photos","kind":"folder","usedBytes":4096,"totalBytes":1000000,"percent":0.4,"growthBytesPerDay":null,"fullAt":null,"warnAt":null,"partial":true,"points":[[$now,4096]]}]}"""

    @Test fun parses() {
        val s = StorageInfo.parse(text)
        assertEquals(85, s.fullPercent); assertEquals(30, s.soonDays); assertEquals(now - 3 * 3_600_000L, s.foldersMeasuredAt)
        assertEquals(listOf("volume1", "volume2", "Photos"), s.items.map { it.name })
        val v = s.items[0]
        assertEquals(3, v.points.size); assertEquals(now to 600_000_000_000L, v.points.last())   // the broken points are skipped
        assertEquals(0.6, v.fraction, 1e-9); assertFalse(v.folder); assertTrue(s.items[2].folder); assertTrue(s.items[2].partial)
        assertNull(s.items[1].fullAt)
    }

    @Test fun trendWords() {
        val s = StorageInfo.parse(text)
        val (v1, v2, ph) = s.items
        assertEquals("Full around 19 Feb", StorageWords.full(v1, now))
        assertEquals("Growing about 4.7 GB a day", StorageWords.growth(v1))
        assertEquals("Warning at 85% around 20 Jan", StorageWords.warn(v1, s.fullPercent, now))
        assertEquals("Not filling up", StorageWords.full(v2, now)); assertEquals("About the same for 30 days", StorageWords.growth(v2)); assertNull(StorageWords.warn(v2, 85, now))
        assertEquals("Not enough history yet", StorageWords.full(ph, now)); assertNull(StorageWords.growth(ph))
        // growing, but more than five years away; already full; already over the warning; shrinking
        assertEquals("Not full within 5 years", StorageWords.full(v1.copy(fullAt = null, warnAt = null), now))
        assertEquals("Full now", StorageWords.full(v1.copy(fullAt = now), now))
        assertEquals("Over the 85% warning", StorageWords.warn(v1.copy(percent = 91.0), 85, now))
        assertEquals("Over the 85% warning", StorageWords.warn(v1.copy(warnAt = now - 1000), 85, now))
        assertEquals("Shrinking about 1.0 GB a day", StorageWords.growth(v1.copy(growthBytesPerDay = -1024L * 1024 * 1024)))
        assertEquals("Full around 19 Feb 2028", StorageWords.full(v1.copy(fullAt = java.time.Instant.parse("2028-02-19T00:00:00Z").toEpochMilli()), now))
        assertEquals("Volume volume1. 559 GB of 931 GB used, 60%. Full around 19 Feb. Growing about 4.7 GB a day. Warning at 85% around 20 Jan",
            StorageWords.describe(v1, 85, now))
        assertTrue(StorageWords.describe(ph, 85, now).startsWith("Shared folder Photos. 4.0 KB of 977 KB used, 0%"))
        assertTrue(StorageWords.describe(ph, 85, now).endsWith("measured in part"))
    }

    @Test fun threshold() {
        assertTrue(Threshold.valid(50)); assertTrue(Threshold.valid(99)); assertFalse(Threshold.valid(49)); assertFalse(Threshold.valid(100)); assertFalse(Threshold.valid(null))
        assertEquals(51, Threshold.step(50, 1)); assertEquals(50, Threshold.step(50, -1)); assertEquals(99, Threshold.step(99, 1))
        assertEquals("""{"fullPercent":85}""", Threshold.body(85))
        assertThrows(IllegalArgumentException::class.java) { Threshold.body(20) }
        assertThrows(IllegalArgumentException::class.java) { Threshold.body(100) }
    }

    @Test fun statusCarriesTheTrend() {
        val st = Status.parse("""{"version":"1.1","features":["history","storage","alerts-centre","logs-since"],"fullPercent":85,
            "volumes":[{"name":"volume1","usedBytes":6,"totalBytes":10,"fullAt":"2027-02-19T00:00:00.000Z","growthBytesPerDay":5000000000},{"name":"v2","usedBytes":1,"totalBytes":10,"fullAt":null}]}""")
        assertEquals(85, st.fullPercent); assertTrue(st.can("storage")); assertFalse(st.needsAgentUpdate)
        assertEquals(java.time.Instant.parse("2027-02-19T00:00:00Z").toEpochMilli(), st.volumes[0].fullAt); assertEquals(5_000_000_000L, st.volumes[0].growthBytesPerDay)
        assertNull(st.volumes[1].fullAt)
        val old = Status.parse("""{"version":"1.0","volumes":[{"name":"v","usedBytes":1,"totalBytes":2}]}""")
        assertTrue(old.needsAgentUpdate); assertNull(old.fullPercent); assertFalse(old.can("history"))
    }
}
