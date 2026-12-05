package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 1.1: the graphs' data - parsing /api/history with nulls (gaps, never zeros), one value per time, the stats in words, a round scale.
class History11Test {
    private val t0 = 1764583200000L
    private val text = """{"range":"24h","stepSeconds":300,"times":[${(0 until 6).joinToString(",") { (t0 + it * 300_000L).toString() }}],
        "host":{"cpu":[null,10.5,20,null,30,5],"mem":[40,41,42,43,44,45],"rxBps":[null,null,1000,3000,null,2000],"txBps":[null,null,500,500,null],
        "unknown":[1,2]},
        "containers":[{"name":"media","cpu":[null,2,4,null,null,null],"memBytes":[null,100,300,200,null,null]},{"cpu":[1]}]}"""

    @Test fun parsesWithNullsAndPadsShortSeries() {
        val h = History.parse(text)
        assertEquals("24h", h.range); assertEquals(300L, h.stepSeconds); assertEquals(6, h.times.size)
        assertEquals(listOf(null, 10.5, 20.0, null, 30.0, 5.0), h.cpu)
        assertEquals(6, h.txBps.size); assertNull("a short series is padded with gaps", h.txBps[5])
        assertEquals(listOf("media"), h.containers.map { it.name })   // a container without a name is skipped
        assertFalse(h.empty)
        assertTrue(History.parse("""{"range":"7d","stepSeconds":3600,"times":[1,2],"host":{"cpu":[null,null]},"containers":[]}""").empty)
    }

    @Test fun segmentsBreakAtEveryNull() {
        assertEquals(listOf(listOf(1 to 10.5, 2 to 20.0), listOf(4 to 30.0, 5 to 5.0)), Graph.segments(listOf(null, 10.5, 20.0, null, 30.0, 5.0)))
        assertEquals(listOf(listOf(0 to 1.0)), Graph.segments(listOf(1.0, null)))
        assertTrue(Graph.segments(listOf(null, null)).isEmpty())
    }

    @Test fun statsSkipNulls() {
        val s = Graph.stats(listOf(null, 10.0, 20.0, null, 30.0, 0.0))!!
        assertEquals(0.0, s.min, 0.0); assertEquals(30.0, s.max, 0.0); assertEquals(15.0, s.avg, 0.0); assertEquals(0.0, s.latest, 0.0); assertEquals(4, s.count)
        assertNull(Graph.stats(listOf(null, null)))
    }

    @Test fun describedInWordsNotJustColour() {
        val h = History.parse(text)
        assertEquals("CPU use, the last 24 hours: lowest 5%, average 16%, highest 30%, latest 5% (with gaps where nothing was recorded)",
            Graph.describe("CPU use", h.range, h.cpu) { Format11.pct(it) })
        assertEquals("Memory use, the last 7 days: lowest 40%, average 43%, highest 45%, latest 45%", Graph.describe("Memory use", "7d", h.mem) { Format11.pct(it) })
        assertEquals("Network in, the last 24 hours: nothing recorded yet", Graph.describe("Network in", "24h", listOf(null, null)) { Format11.rate(it) })
        assertEquals("Low 1000 B/s · Avg 2.0 KB/s · High 2.9 KB/s · Latest 2.0 KB/s", Graph.line(h.rxBps) { Format11.rate(it) })
        assertEquals("Nothing recorded yet", Graph.line(listOf(null)) { it.toString() })
    }

    @Test fun roundScales() {
        assertEquals(100.0, Graph.top(51.0, percent = true), 0.0)
        assertEquals(25.0, Graph.top(21.3, percent = true), 0.0)
        assertEquals(5.0, Graph.top(4.2, percent = true), 0.0)
        assertEquals(100.0, Graph.top(100.0, percent = true), 0.0)
        assertEquals(10.0, Graph.top(0.0, percent = true), 0.0)
        assertEquals(2_000_000.0, Graph.top(1_300_000.0, percent = false), 0.0)
        assertEquals(5e8, Graph.top(400.0 * 1024 * 1024, percent = false), 1.0)
        assertEquals(1.0, Graph.top(0.0, percent = false), 0.0)
        // bytes: round in the units shown (5 MB, not 4.8 MB)
        assertEquals(5.0 * 1024 * 1024, Graph.topBytes(2_900_000.0), 0.0); assertEquals("5.0 MB", Format.bytes(Graph.topBytes(2_900_000.0).toLong()))
        assertEquals(500.0 * 1024 * 1024, Graph.topBytes(400.0 * 1024 * 1024), 0.0)
        assertEquals(1024.0, Graph.topBytes(900.0), 0.0); assertEquals("1.0 GB", Format.bytes(Graph.topBytes(700.0 * 1024 * 1024).toLong())); assertEquals(1024.0, Graph.topBytes(0.0), 0.0)
    }

    @Test fun formats() {
        assertEquals("0.4%", Format11.pct(0.43)); assertEquals("7%", Format11.pct(7.0)); assertEquals("23%", Format11.pct(23.4)); assertEquals("-", Format11.pct(null))
        assertEquals("1.2 MB/s", Format11.rate(1_250_000.0)); assertEquals("-", Format11.rate(null))
        assertEquals("45 min", Format11.span(45 * 60_000L)); assertEquals("3 h 10 min", Format11.span(190 * 60_000L)); assertEquals("2 h", Format11.span(120 * 60_000L))
        assertEquals("1 day", Format11.span(86_400_000L)); assertEquals("under a minute", Format11.span(5_000L))
        val utc = java.time.ZoneOffset.UTC
        assertEquals("12 Mar", Format11.day(java.time.Instant.parse("2026-03-12T10:00:00Z").toEpochMilli(), java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli(), utc))
        assertEquals("12 Mar 2028", Format11.day(java.time.Instant.parse("2028-03-12T10:00:00Z").toEpochMilli(), java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli(), utc))
        assertEquals("2 Sep 09:05", Format11.dayClock(java.time.Instant.parse("2026-09-02T09:05:00Z").toEpochMilli(), java.time.Instant.parse("2026-08-01T00:00:00Z").toEpochMilli(), utc))
    }
}
