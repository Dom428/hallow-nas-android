package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.TimeZone

// 1.1: the alerts centre parsed, acknowledged and muted alerts never notified (but still seen), the new kinds' words (never a name), the
// mute and acknowledge bodies the agent takes.
class Alerts11Test {
    @Before fun utc() { TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    private val now = java.time.Instant.parse("2026-12-01T12:00:00Z").toEpochMilli()

    private val centre = """{"open":[
        {"id":"container:media:exited","level":"warning","kind":"container","text":"media stopped unexpectedly (exit code 1).","since":"2026-12-01T10:00:00.000Z","key":12,"ack":{"at":"2026-12-01T10:05:00.000Z","by":"Made-up Pixel"},"muted":false},
        {"id":"storage:volume1:soon","level":"warning","kind":"storage","text":"volume1 will be full in about 12 days.","since":"2026-12-01T11:00:00.000Z","key":14,"ack":null,"muted":true},
        {"id":"drive:sdb:failing","level":"critical","kind":"drive","text":"Drive Made Up (sdb) is failing.","since":"2026-12-01T11:30:00.000Z","key":15,"ack":null,"muted":false}],
      "history":[
        {"key":15,"id":"drive:sdb:failing","level":"critical","kind":"drive","text":"Drive Made Up (sdb) is failing.","since":"2026-12-01T11:30:00.000Z","cleared":null,"ack":null,"open":true,"muted":false},
        {"key":9,"id":"backup:keys:stale","level":"warning","kind":"backup","text":"The keys backup is late.","since":"2026-11-29T08:00:00.000Z","cleared":"2026-11-30T08:00:00.000Z","ack":{"at":"2026-11-29T09:00:00.000Z","by":"the PC app"},"open":false,"muted":false}],
      "mutes":[{"target":"kind:storage","until":"2026-12-02T12:00:00.000Z","by":"Made-up Pixel","at":"2026-12-01T12:00:00.000Z"},{"target":"update:media","until":null,"by":"the PC app","at":"2026-12-01T09:00:00.000Z"}]}"""

    @Test fun parsesTheCentre() {
        val c = Centre.parse(centre)
        assertEquals(3, c.open.size); assertEquals(2, c.history.size); assertEquals(2, c.mutes.size)
        val media = c.open[0]
        assertEquals(12L, media.key); assertEquals("Made-up Pixel", media.ack!!.by); assertTrue(media.open); assertFalse(media.fresh)
        assertTrue(c.open[1].muted); assertFalse(c.open[1].fresh)
        assertEquals(listOf("drive:sdb:failing"), c.fresh.map { it.id })
        val old = c.history[1]
        assertFalse(old.open); assertEquals(java.time.Instant.parse("2026-11-30T08:00:00Z").toEpochMilli(), old.cleared); assertEquals("the PC app", old.ack!!.by)
        assertEquals("kind:storage", c.muteFor("storage:volume1:soon", "storage")!!.target)
        assertEquals("update:media", c.muteFor("update:media", "update")!!.target)
        assertNull(c.muteFor("drive:sdb:failing", "drive"))
        assertNull(c.mutes[1].until)
        // an answer with only the mutes (mute / unmute)
        assertEquals(listOf("kind:storage"), Centre.parse("""{"ok":true,"mutes":[{"target":"kind:storage","until":null}]}""").mutes.map { it.target })
    }

    @Test fun muteWords() {
        val c = Centre.parse(centre)
        assertEquals("for under an hour more", Mutes.untilWords(c.mutes[0], c.mutes[0].until!! - 30 * 60_000L))
        assertEquals("for 1 more hour", Mutes.untilWords(c.mutes[0], c.mutes[0].until!! - 90 * 60_000L))
        assertEquals("until 2 Dec 12:00", Mutes.untilWords(c.mutes[0], now - 3_600_000L))
        assertEquals("until you unmute it", Mutes.untilWords(c.mutes[1], now))
        assertEquals("All full soon alerts", Mutes.targetWords("kind:storage")); assertEquals("One alert", Mutes.targetWords("update:media"))
        assertEquals(listOf(1, 24, 168, null), Mutes.CHOICES.map { it.first })
        assertTrue(Mutes.canMuteKind("container")); assertFalse(Mutes.canMuteKind(Local.AGENT))
    }

    @Test fun bodies() {
        assertEquals("""{"target":"kind:container","hours":24}""", Mutes.body(Mutes.kindTarget("container"), 24))
        assertEquals("""{"target":"container:media:exited"}""", Mutes.body("container:media:exited", null))
        assertThrows(IllegalArgumentException::class.java) { Mutes.body("x", 0) }
        assertThrows(IllegalArgumentException::class.java) { Mutes.body("x", 9000) }
        assertEquals("""{"target":"x"}""", Mutes.unmuteBody("x"))
        assertEquals("""{"key":12}""", Acks.key(12)); assertEquals("""{"id":"a:b"}""", Acks.id("a:b")); assertEquals("""{"all":true}""", Acks.all())
    }

    @Test fun statusAlertsCarryKeyAckAndMuted() {
        val st = Status.parse("""{"version":"1.1","features":["alerts-centre"],"alerts":[
            {"id":"a","level":"warning","kind":"container","text":"x","key":3,"ack":{"at":"2026-12-01T10:00:00Z","by":"p"},"muted":false},
            {"id":"b","level":"warning","kind":"volume","text":"y","key":4,"ack":null,"muted":true},
            {"id":"c","level":"critical","kind":"drive","text":"z","key":5,"ack":null,"muted":false}]}""")
        assertEquals(listOf(3L, 4L, 5L), st.alerts.map { it.key })
        assertEquals(listOf(true, false, false), st.alerts.map { it.ack }); assertEquals(listOf(false, true, false), st.alerts.map { it.muted })
        // a 1.0 status: none of these
        val old = Status.parse("""{"alerts":[{"id":"a","level":"warning","kind":"container","text":"x"}]}""").alerts.single()
        assertNull(old.key); assertFalse(old.ack); assertFalse(old.muted)
    }

    @Test fun mutedAndAcknowledgedAreNeverNotifiedButSeen() {
        val acked = Alert("container:media:exited", "warning", "container", "media stopped", 1, key = 1, ack = true)
        val muted = Alert("volume:volume1", "warning", "volume", "volume1 is 92% full", 2, key = 2, muted = true)
        val fresh = Alert("drive:sdb:failing", "critical", "drive", "sdb failing", 3, key = 3)
        val p = AlertBook.pick(listOf(acked, muted, fresh), emptyMap(), full = true, notify = true, includeInfo = true)
        assertEquals(listOf(fresh), p.notify); assertEquals(0, p.more)
        assertEquals(setOf(acked.id, muted.id, fresh.id), p.notified.keys)
        // unmuted later while still open: already seen, no late notification
        assertTrue(AlertBook.pick(listOf(muted.copy(muted = false)), p.notified, full = true, notify = true, includeInfo = true).notify.isEmpty())
        // a long-poll's raised event that says muted
        assertTrue(AlertBook.pick(listOf(muted.copy(id = "volume:volume2")), emptyMap(), full = false, notify = true, includeInfo = true).notify.isEmpty())
        // the same alert cleared and raised again (a new occurrence, not acknowledged, not muted): notified again
        val cleared = AlertBook.pick(emptyList(), p.notified, full = true, notify = true, includeInfo = true)
        assertEquals(listOf(acked.copy(ack = false, key = 9)), AlertBook.pick(listOf(acked.copy(ack = false, key = 9)), cleared.notified, full = true, notify = true, includeInfo = true).notify)
    }

    @Test fun newKindsInPlainWords() {
        fun w(kind: String, id: String = "$kind:secret-volume:soon", level: String = "warning") = AlertBook.words(Alert(id, level, kind, "secret-volume /volume1/secret sda 192.168.1.20", 1))
        assertEquals("A storage volume will be full soon", w("storage"))
        assertEquals("A storage volume is nearly full", w("volume", "volume:secret-volume"))
        assertEquals("An update is available for a Hallow service", w("update", "update:service:places", "info"))
        assertEquals("An update is available for a container", w("update", "update:secret-container", "info"))
        assertEquals("Can't reach your NAS - it hasn't answered for a while", w(Local.AGENT, Local.AGENT_ID))
        assertEquals("An update is available for your NAS's agent", w(Local.AGENT_UPDATE, Local.UPDATE_ID, "info"))
        for (k in listOf("storage", "volume", "drive", "container", "service", "backup", "update", Local.AGENT, Local.AGENT_UPDATE)) {
            val words = w(k)
            for (bad in listOf("secret", "/", "sda", "volume1", "192.168")) assertFalse("$words has $bad", words.contains(bad))
            assertTrue(words, Regex("^[A-Za-z0-9 %'-]+$").matches(words))
        }
    }
}
