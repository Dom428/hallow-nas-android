// Tests of the shared "update ready" popup file (com/hallow/hubupdate/HubUpdate.kt) - SHARED TEST, the same in every Hallow phone app.
// A fake Hub stands in for Android's PackageManager and ContentResolver: no device, no real Hub, made-up versions only.
package com.hallow.hubupdate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class HubUpdateTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    /** a made-up Hub: is it there, is it signed right, does it have the provider (1.3+), and what it answers */
    private class FakeHub(val there: Boolean = true, val cert: Boolean = true, val provider: Boolean = true, val row: Map<String, Any?>? = null, val boom: Boolean = false) : HubSource {
        var refreshed = 0
        var asked: String? = null
        override fun installed() = there
        override fun signedByHub() = cert
        override fun hasProvider() = provider
        override fun rows(pkg: String): List<Map<String, Any?>>? { asked = pkg; if (boom) throw IllegalStateException("Hub went away"); return row?.let { listOf(it) } }
        override fun refresh() { refreshed++ }
    }
    private fun row(code: Long, name: String = "1.$code", min: Long? = null, notes: String = "Made-up notes.", at: Long = now) =
        mapOf(HubUpdate.COL_NAME to name, HubUpdate.COL_CODE to code, HubUpdate.COL_MIN to min, HubUpdate.COL_NOTES to notes, HubUpdate.COL_AT to at)
    private fun found(code: Long, min: Long? = null) = HubAnswer.Found(HubUpdate.latest(row(code, min = min))!!)
    private val on = HubUpdateState()

    @Test fun newerShowsReady() {
        val o = HubUpdate.decide(5, found(6), on, now)!!
        assertEquals(OfferKind.READY, o.kind)
        assertEquals("Hallow Test 1.6 is ready", HubUpdate.title("Hallow Test", o))
        assertEquals("Made-up notes.", HubUpdate.body("Hallow Test", o))
    }

    @Test fun sameOrOlderShowsNothing() {
        assertNull(HubUpdate.decide(6, found(6), on, now))
        assertNull(HubUpdate.decide(7, found(6), on, now))   // the phone is newer than the PC
    }

    @Test fun tooOld() {
        val o = HubUpdate.decide(5, found(9, min = 7), on, now)!!
        assertEquals(OfferKind.TOO_OLD, o.kind)
        assertEquals(HubUpdate.TOO_OLD, HubUpdate.title("Hallow Test", o))
        assertEquals("This version is too old to work with your PC apps", HubUpdate.TOO_OLD)
        assertTrue(HubUpdate.body("Hallow Test", o).startsWith("Hallow Test 1.9 is ready on your PC."))
        // at or above the minimum: an ordinary "ready"
        assertEquals(OfferKind.READY, HubUpdate.decide(7, found(9, min = 7), on, now)!!.kind)
        // Later for a too-old version lasts an hour, never longer
        val s = HubUpdate.later(o, on, now)
        assertEquals(now + hour, s.snoozedUntil)
        assertNull(HubUpdate.decide(5, found(9, min = 7), s, now + hour - 1))
        assertNotNull(HubUpdate.decide(5, found(9, min = 7), s, now + hour))
        // a 24-hour Later from before the version became too old still lets it back after an hour
        val day = HubUpdate.later(HubUpdate.decide(5, found(9), on, now)!!, on, now)
        assertEquals(now + 24 * hour, day.snoozedUntil)
        assertNull(HubUpdate.decide(5, found(9), day, now + 2 * hour))
        assertNotNull(HubUpdate.decide(5, found(9, min = 7), day, now + 2 * hour))
    }

    @Test fun snoozedThenExpired() {
        val o = HubUpdate.decide(5, found(6), on, now)!!
        val s = HubUpdate.later(o, on, now)
        assertEquals(6L, s.snoozedCode)
        assertNull(HubUpdate.decide(5, found(6), s, now + 1))                 // snoozed
        assertNull(HubUpdate.decide(5, found(6), s, now + 24 * hour - 1))
        assertNotNull(HubUpdate.decide(5, found(6), s, now + 24 * hour))      // expired
        assertNotNull(HubUpdate.decide(5, found(6), s, now - hour))            // the clock went back: shown again rather than hidden for days
    }

    @Test fun newerThanTheSnoozedVersionShows() {
        val s = HubUpdate.later(HubUpdate.decide(5, found(6), on, now)!!, on, now)
        val o = HubUpdate.decide(5, found(7), s, now + hour)!!
        assertEquals("1.7", o.latest.versionName)
    }

    @Test fun hubMissing() {
        val hub = FakeHub(there = false, row = row(9))
        assertEquals(HubAnswer.NoHub, HubUpdate.ask(hub, "com.hallow.test"))
        assertNull(hub.asked)                                                 // nothing asked of a Hub that isn't there
        assertNull(HubUpdate.decide(5, HubUpdate.ask(hub, "com.hallow.test"), on, now))
        assertTrue(HubUpdate.GET_HUB.contains("OneDrive"))
    }

    @Test fun hubWithTheWrongCertIsNeverBelieved() {
        val hub = FakeHub(cert = false, row = row(9))
        assertEquals(HubAnswer.WrongCert, HubUpdate.ask(hub, "com.hallow.test"))
        assertNull(hub.asked)
        assertNull(HubUpdate.decide(5, HubAnswer.WrongCert, on, now))
        assertEquals("400D71F574403E0C4EA48D0373A4EBFBA2BA622A20F1737C999D48DBE35C0D00", HubUpdate.HUB_CERT_SHA256)
    }

    @Test fun oldHubWithoutTheProvider() {
        val hub = FakeHub(provider = false)
        assertEquals(HubAnswer.OldHub, HubUpdate.ask(hub, "com.hallow.test"))
        assertNull(hub.asked)
        assertNull(HubUpdate.decide(5, HubAnswer.OldHub, on, now))
    }

    @Test fun hubThatAnswersNothingOrBreaks() {
        assertEquals(HubAnswer.Nothing, HubUpdate.ask(FakeHub(row = null), "com.hallow.test"))
        assertEquals(HubAnswer.Nothing, HubUpdate.ask(FakeHub(row = row(9), boom = true), "com.hallow.test"))
        assertEquals(HubAnswer.Nothing, HubUpdate.ask(FakeHub(row = mapOf(HubUpdate.COL_NAME to "1.9")), "com.hallow.test"))
        assertEquals(HubAnswer.Nothing, HubUpdate.ask(FakeHub(row = row(9, name = "1.9; DROP")), "com.hallow.test"))
        assertEquals(HubAnswer.Nothing, HubUpdate.ask(FakeHub(row = row(0)), "com.hallow.test"))
        val hub = FakeHub(row = row(9))
        val a = HubUpdate.ask(hub, "com.hallow.test") as HubAnswer.Found
        assertEquals("com.hallow.test", hub.asked)                            // only about itself
        assertEquals(9L, a.latest.versionCode)
    }

    @Test fun rowsAreChecked() {
        assertNull(HubUpdate.latest(row(9, min = 12))!!.minSupported)         // a minimum above the latest is ignored
        assertNull(HubUpdate.latest(row(9, min = 0))!!.minSupported)
        assertEquals(200, HubUpdate.latest(row(9, notes = "n".repeat(900)))!!.notes.length)
        assertEquals("One two", HubUpdate.latest(row(9, notes = "One\n two"))!!.notes)
        assertEquals("A newer version is on your PC.", HubUpdate.body("Hallow Test", HubUpdate.decide(5, HubAnswer.Found(HubUpdate.latest(row(9, notes = ""))!!), on, now)!!))
        assertEquals(0L, HubUpdate.latest(row(9) - HubUpdate.COL_AT)!!.checkedAt)
    }

    @Test fun settingOff() {
        val off = on.copy(notify = false)
        assertNull(HubUpdate.decide(5, found(6), off, now))
        assertNull(HubUpdate.decide(5, found(9, min = 7), off, now))
    }

    @Test fun oldSettingsLoad() {
        // an app updated from a version without this file has no state yet: on, nothing snoozed
        assertEquals(HubUpdateState(), HubUpdateState.parse(null))
        assertTrue(HubUpdateState.parse(null).notify)
        for (junk in listOf("", "garbage", "2|0|1|2|3", "1|0", "{\"notify\":false}")) assertEquals(junk, HubUpdateState(), HubUpdateState.parse(junk))
        assertEquals(HubUpdateState(true, 0, 0, 0), HubUpdateState.parse("1|1|x|y|z"))
        val s = HubUpdateState(false, 9, now, now + hour)
        assertEquals(s, HubUpdateState.parse(s.format()))
        assertEquals(s, HubUpdateState.parse(s.format() + "|a later field"))   // a newer file version's extra fields don't break it
    }

    @Test fun contract() {
        assertEquals("com.hallow.hub", HubUpdate.HUB)
        assertEquals("content://com.hallow.hub.updates/app/com.hallow.test", HubUpdate.uri("com.hallow.test"))
        assertEquals("com.hallow.hub.action.SHOW_APP", HubUpdate.ACTION_SHOW_APP)
        assertEquals("package", HubUpdate.EXTRA_PACKAGE)
        assertEquals(15 * 60_000L, HubUpdate.CHECK_EVERY_MS)
        assertEquals(hour, HubUpdate.REFRESH_AFTER_MS)
        assertEquals("Tell me when an update is ready", HubUpdate.SETTING)
    }

    /** version 2: Hub's list over an hour old - ask Hub to check the PC, then ask Hub again a minute later, at most 3 times in a row */
    @Test fun asksAgainSoonAfterAskingHubToCheck() {
        assertTrue(HubUpdate.stale(HubAnswer.Found(HubUpdate.latest(row(9, at = now - 2 * hour))!!), now))
        assertTrue(!HubUpdate.stale(HubAnswer.Found(HubUpdate.latest(row(9, at = now - 10 * 60_000L))!!), now))
        assertTrue(!HubUpdate.stale(HubAnswer.NoHub, now))
        assertEquals(60_000L, HubUpdate.nextWait(true, 0))
        assertEquals(60_000L, HubUpdate.nextWait(true, 2))
        assertEquals(15 * 60_000L, HubUpdate.nextWait(true, 3))
        assertEquals(15 * 60_000L, HubUpdate.nextWait(false, 0))
    }

    @Test fun checksAtMostEveryFifteenMinutes() {
        assertEquals(0L, HubUpdates.due(now))   // nothing asked yet in this process: now
    }

    /** this app's copy of the shared files is Hub's reference copy (when Hallow Hub for Android's repo is next to this one) */
    @Test fun sameAsHubsReferenceCopy() {
        assertEquals(2, HubUpdate.VERSION)
        val mine = File("src/main/java/com/hallow/hubupdate/HubUpdate.kt")
        assertTrue("run from the app module", mine.isFile)
        val hub = File("../../HallowHubAndroid/app/src/main/java/com/hallow/hubupdate/HubUpdate.kt")
        assumeTrue("Hallow Hub for Android's repo isn't next to this one", hub.isFile)
        fun text(f: File) = f.readText().replace("\r\n", "\n")
        assertEquals("HubUpdate.kt differs from Hallow Hub's reference copy - copy Hub's file here", text(hub), text(mine))
        val myTest = File("src/test/java/com/hallow/hubupdate/HubUpdateTest.kt")
        val hubTest = File("../../HallowHubAndroid/app/src/test/java/com/hallow/hubupdate/HubUpdateTest.kt")
        if (myTest.isFile && hubTest.isFile) assertEquals("HubUpdateTest.kt differs from Hallow Hub's copy", text(hubTest), text(myTest))
    }
}
