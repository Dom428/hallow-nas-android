package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 1.1: the live log - Docker's time prefix split off (kept for the dedupe and since=), merging without doubles, the 2000-line cap,
// the newest time as since=, search without caring about case, and what Copy takes.
class Logs11Test {
    private val first = "2026-12-01T10:00:00.000000000Z started\n2026-12-01T10:00:01.000000000Z listening on 8096\n2026-12-01T10:00:01.000000000Z listening on 8920\n"

    @Test fun parsesTheTimePrefix() {
        val l = LogTail.parse(first)
        assertEquals(3, l.size)
        assertEquals(LogLine("2026-12-01T10:00:00.000000000Z", "started"), l[0])
        assertEquals("1796119200.000000000", l[0].since); assertEquals("1796119201.000000000", l[2].since)
        // other shapes: offsets, fewer digits, no text, no time at all, Windows line ends
        assertEquals("1796119202.500000000", LogTail.parse("2026-12-01T11:00:02.5+01:00 x").single().since)
        assertEquals(LogLine("2026-12-01T10:00:00Z", ""), LogTail.parse("2026-12-01T10:00:00Z").single())
        assertEquals(LogLine(null, "a plain line"), LogTail.parse("a plain line\r\n").single())
        assertNull(LogLine(null, "x").since)
        assertTrue(LogTail.parse("").isEmpty())
    }

    @Test fun mergesWithoutDoubles() {
        val a = LogTail.parse(first)
        // the next look overlaps (Docker's since can include the newest second) and brings one new line
        val b = LogTail.parse("2026-12-01T10:00:01.000000000Z listening on 8920\n2026-12-01T10:00:02.000000000Z ready\n")
        val m = LogTail.merge(a, b)
        assertEquals(listOf("started", "listening on 8096", "listening on 8920", "ready"), m.map { it.text })
        // two different lines with the same time both stay
        assertEquals(4, LogTail.merge(m, LogTail.parse("2026-12-01T10:00:02.000000000Z ready\n")).size)
        assertEquals(5, LogTail.merge(m, LogTail.parse("2026-12-01T10:00:02.000000000Z ready, really\n")).size)
        assertEquals(m, LogTail.merge(m, emptyList()))
        assertEquals("1796119202.000000000", LogTail.newest(m))
        assertNull(LogTail.newest(listOf(LogLine(null, "x"))))
    }

    @Test fun cappedToTheNewest() {
        val many = (0 until 2500).map { LogLine("2026-12-01T10:%02d:%02d.%09dZ".format(it / 3600, (it / 60) % 60, it), "line $it") }
        val m = LogTail.merge(emptyList(), many)
        assertEquals(LogTail.CAP, m.size); assertEquals("line 500", m.first().text); assertEquals("line 2499", m.last().text)
        val more = LogTail.merge(m, listOf(LogLine("2026-12-01T11:00:00Z", "newest")))
        assertEquals(LogTail.CAP, more.size); assertEquals("newest", more.last().text); assertEquals("line 501", more.first().text)
    }

    @Test fun searchAndCopy() {
        val l = LogTail.parse(first + "2026-12-01T10:00:03Z [WARN] Transcode: Software\n")
        assertEquals(listOf("listening on 8096", "listening on 8920"), LogTail.search(l, "LISTENING").map { it.text })
        assertEquals(1, LogTail.search(l, " transcode ").size)
        assertEquals(l, LogTail.search(l, "  "))
        assertTrue(LogTail.search(l, "nothing like it").isEmpty())
        assertEquals("listening on 8096\nlistening on 8920", LogTail.copyText(LogTail.search(l, "listening")))
        assertEquals("No matches", LogTail.matches(0)); assertEquals("1 match", LogTail.matches(1)); assertEquals("12 matches", LogTail.matches(12))
    }

    @Test fun paths() {
        assertEquals("/api/containers/media/logs?tail=200&timestamps=1", LogTail.path("media", null))
        assertEquals("/api/containers/my%20app/logs?tail=200&timestamps=1&since=1796119202.000000000", LogTail.path("my app", "1796119202.000000000"))
    }
}
