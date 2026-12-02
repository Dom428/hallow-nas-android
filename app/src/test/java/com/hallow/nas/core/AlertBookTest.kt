package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Which alerts become notifications: each once, again only after it cleared, info only when asked, at most 3 and "N more",
// and the words never hold a container, file, folder, path, drive or volume name.
class AlertBookTest {
    private fun a(id: String, level: String = "warning", kind: String = "container", text: String = "secret-container stopped (/volume1/docker/secret)", since: Long = 1000) =
        Alert(id, level, kind, text, since)

    @Test fun notifiedOnceWhateverTheSource() {
        val one = a("container:media:exited")
        val p1 = AlertBook.pick(listOf(one), emptyMap(), full = false, notify = true, includeInfo = false)   // the long-poll
        assertEquals(listOf(one), p1.notify)
        val p2 = AlertBook.pick(listOf(one), p1.notified, full = true, notify = true, includeInfo = false)     // then the 30-minute check
        assertTrue(p2.notify.isEmpty())
        val p3 = AlertBook.pick(listOf(one, one), p2.notified, full = false, notify = true, includeInfo = false)
        assertTrue(p3.notify.isEmpty())
    }

    @Test fun clearedThenBackIsNewAgain() {
        val one = a("volume:volume1", kind = "volume")
        val p1 = AlertBook.pick(listOf(one), emptyMap(), true, true, false)
        val cleared = AlertBook.pick(emptyList(), p1.notified, true, true, false)
        assertTrue(cleared.notified.isEmpty())
        assertEquals(listOf(one), AlertBook.pick(listOf(one), cleared.notified, true, true, false).notify)
        // a long-poll's partial list doesn't clear anything
        assertEquals(p1.notified, AlertBook.pick(emptyList(), p1.notified, false, true, false).notified)
    }

    @Test fun infoOnlyWhenAskedButAlwaysSeen() {
        val u = a("update:media", level = "info", kind = "update")
        val off = AlertBook.pick(listOf(u), emptyMap(), true, true, includeInfo = false)
        assertTrue(off.notify.isEmpty()); assertTrue("update:media" in off.notified)
        assertTrue(AlertBook.pick(listOf(u), off.notified, true, true, includeInfo = true).notify.isEmpty())   // no burst when turned on later
        assertEquals(listOf(u), AlertBook.pick(listOf(u), emptyMap(), true, true, includeInfo = true).notify)
    }

    @Test fun switchedOffMeansSeenNotNotified() {
        val p = AlertBook.pick(listOf(a("x")), emptyMap(), true, notify = false, includeInfo = true)
        assertTrue(p.notify.isEmpty()); assertTrue("x" in p.notified)
    }

    @Test fun atMostThreeMostSeriousFirst() {
        val list = listOf(a("w1"), a("i1", level = "info", kind = "update"), a("c1", level = "critical", kind = "service"), a("w2", since = 5000), a("w3"), a("c2", level = "critical", kind = "drive"))
        val p = AlertBook.pick(list, emptyMap(), true, true, includeInfo = true)
        assertEquals(3, p.notify.size); assertEquals(3, p.more)
        assertEquals(setOf("c1", "c2"), p.notify.take(2).map { it.id }.toSet())
        assertEquals("w2", p.notify[2].id)   // the newest warning next
        assertEquals("And 3 more alerts - open Hallow NAS", AlertBook.moreWords(p.more)); assertEquals("And 1 more alert - open Hallow NAS", AlertBook.moreWords(1))
        assertEquals(6, p.notified.size)
    }

    @Test fun wordsNeverNameAnything() {
        val kinds = listOf("volume" to "warning", "drive" to "warning", "drive" to "critical", "container" to "warning", "service" to "critical", "backup" to "warning", "update" to "info", "something-new" to "warning", "x" to "info")
        val words = kinds.map { (k, l) -> AlertBook.words(a("id", l, k, text = "secret-container /volume1/docker/secret.env sda Made Up HDD volume1")) }
        assertEquals(listOf("A storage volume is over 90% full", "A drive needs attention", "A drive is failing - check it soon", "A container stopped or is unhealthy",
            "A Hallow service is down", "A backup is overdue", "An update is available for a container", "Your NAS needs attention", "Something new on your NAS"), words)
        for (w in words) {
            for (bad in listOf("secret", "/", "\\", ".env", "sda", "volume1", "HDD")) assertFalse("$w has $bad", w.contains(bad))
            assertTrue(w, Regex("^[A-Za-z0-9 %-]+$").matches(w))
        }
    }
}
