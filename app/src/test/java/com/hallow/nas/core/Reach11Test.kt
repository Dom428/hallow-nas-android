package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 1.1: the phone's own "agent unreachable" alert - raised once after two failed check-ins in a row (or 30 minutes), cleared when the agent
// answers, kept in a local history (30 days, 50 at most), saved across restarts; and "agent update available" for an agent 1.0.
class Reach11Test {
    private val t = 1764583200000L
    private val min = 60_000L

    @Test fun twiceInARowRaisesOnce() {
        var r = Reach()
        val one = Reachability.failed(r, t); r = one.reach
        assertFalse(one.raised); assertNull(r.open); assertEquals(1, r.fails)
        val two = Reachability.failed(r, t + 30 * min); r = two.reach
        assertTrue(two.raised); assertEquals(Outage(t, null), r.open)
        val three = Reachability.failed(r, t + 60 * min); r = three.reach
        assertFalse("once only", three.raised); assertEquals(3, r.fails)
        val a = r.alert!!
        assertEquals(Local.AGENT_ID, a.id); assertEquals(Local.AGENT, a.kind); assertEquals(t, a.since)
        assertEquals("Can't reach your NAS - it hasn't answered for a while", AlertBook.words(a))
        // it answers: cleared, into the history
        val back = Reachability.answered(r, t + 75 * min); r = back.reach
        assertTrue(back.cleared); assertNull(r.open); assertEquals(0, r.fails); assertNull(r.firstFail)
        assertEquals(listOf(Outage(t, t + 75 * min)), r.history)
        assertNull(r.alert)
        // answering again changes nothing
        assertFalse(Reachability.answered(r, t + 80 * min).cleared)
    }

    @Test fun oneFailureThenAnAnswerIsNothing() {
        val r = Reachability.failed(Reach(), t).reach
        val back = Reachability.answered(r, t + min)
        assertFalse(back.cleared); assertTrue(back.reach.history.isEmpty()); assertEquals(0, back.reach.fails)
        // and the count starts again
        assertFalse(Reachability.failed(back.reach, t + 2 * min).raised)
    }

    @Test fun thirtyMinutesWithoutAnAnswer() {
        // a failure remembered from long ago (fails reset by nothing else): the first failure 30 minutes back counts
        val r = Reach(fails = 0, firstFail = t)
        assertTrue(Reachability.failed(r, t + 30 * min).raised)
        assertFalse(Reachability.failed(Reach(fails = 0, firstFail = t), t + 29 * min).raised)
    }

    @Test fun historyIsKeptSmallAndSaved() {
        val many = (0 until 80).map { Outage(t - it * 3_600_000L, t - it * 3_600_000L + min) }
        assertEquals(Local.MAX, Reachability.prune(many, t).size)
        val old = Outage(t - 31 * 86_400_000L, t - 31 * 86_400_000L + min)
        assertTrue(Reachability.prune(listOf(old), t).isEmpty())
        val r = Reach(3, t, Outage(t, null), listOf(Outage(t - 5000, t - 4000)))
        assertEquals(r, Reach.parse(r.toJson()))
        assertEquals(Reach(), Reach.parse(null)); assertEquals(Reach(), Reach.parse("not json"))
        val s = Settings(MemoryKv()); s.reach = r
        assertEquals(r, s.reach)
        s.savePairing(Paired("d1", "http://192.168.1.20:8095"), "a", "http://192.168.1.20:8095", null, "p", t)
        assertEquals(Reach(), s.reach)   // a new pairing starts over
    }

    @Test fun words() {
        assertEquals("Not answering for 45 min", Reachability.words(Outage(t, null), t + 45 * min))
        assertEquals("Didn't answer for 1 h 15 min · back 2 h ago", Reachability.words(Outage(t, t + 75 * min), t + 75 * min + 2 * 3_600_000L))
    }

    @Test fun agentUpdateForAnAgent10() {
        val a = Local.updateAlert(null)
        assertEquals("info", a.level); assertEquals(Local.UPDATE_ID, a.id)
        // info: notified only with "Updates too", once
        val off = AlertBook.pick(listOf(a), emptyMap(), full = true, notify = true, includeInfo = false)
        assertTrue(off.notify.isEmpty()); assertNotNull(off.notified[a.id])
        assertEquals(listOf(a), AlertBook.pick(listOf(a), emptyMap(), full = true, notify = true, includeInfo = true).notify)
        assertTrue(Local.UPDATE_TEXT.contains("Phone access"))
    }
}
