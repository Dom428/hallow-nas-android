package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Hallow Hub's one-line status: "Healthy", "2 alerts", "Can't reach your NAS", plain words only - never a container, a volume, a drive,
// an address or a name.
class HubStatusTest {
    private val now = 1764633600000L
    private val status = """{"agent":"Hallow NAS agent","version":"1.0","host":{},"volumes":[{"name":"secret-volume","usedBytes":95,"totalBytes":100}],
        "containers":[{"name":"secret-container","image":"secret/image","state":"exited","hallow":false}],
        "alerts":[{"id":"volume:secret-volume","level":"critical","kind":"volume","text":"secret-volume is 95% full"},
                  {"id":"container:secret-container:exited","level":"warning","kind":"container","text":"secret-container stopped"},
                  {"id":"update:secret-container","level":"info","kind":"update","text":"A newer secret/image"}]}"""

    private fun paired(): Settings = Settings(MemoryKv()).apply {
        savePairing(Paired("d0123", "http://192.168.1.20:8095"), "hallow-nas-device-x", "http://192.168.1.20:8095", "https://nas.secret-domain.example", "Zoë's phone", now - 3600_000)
    }

    @Test fun columnsAndContract() {
        assertEquals(listOf("state", "line", "updated_at", "contract"), HubStatus.COLUMNS.toList())
        val v = HubStatus.of(paired(), now).values()
        assertEquals(4, v.size); assertTrue(v[0] is String); assertTrue(v[1] is String); assertTrue(v[2] is Long); assertEquals(1, v[3])
    }

    @Test fun notPairedYet() = assertEquals("setup: Not paired yet", HubStatus.of(Settings(MemoryKv()), now).toString())

    @Test fun eachState() {
        val s = paired()
        assertEquals("attention: Not checked yet", HubStatus.of(s, now).toString())
        s.answered("{}", Status.parse("""{"version":"1.0"}"""), now - 60_000)
        assertEquals("ok: Healthy", HubStatus.of(s, now).toString()); assertEquals(now - 60_000, HubStatus.of(s, now).updatedAt)
        s.answered(status, Status.parse(status), now - 30_000)
        assertEquals("attention: 2 alerts", HubStatus.of(s, now).toString())   // the info one doesn't count
        s.alertCount = 1; assertEquals("attention: 1 alert", HubStatus.of(s, now).toString())
        s.failed("unreachable", now - 10_000)
        assertEquals("attention: Can't reach your NAS", HubStatus.of(s, now).toString()); assertEquals(now - 10_000, HubStatus.of(s, now).updatedAt)
        s.failed("unpaired", now)
        assertEquals("attention: Pair this phone again", HubStatus.of(s, now).toString())
        s.forget(); assertEquals("setup: Not paired yet", HubStatus.of(s, now).toString())
    }

    @Test fun neverANameOrAnAddress() {
        val lines = ArrayList<String>()
        val s = paired(); lines += HubStatus.of(s, now).line
        s.answered(status, Status.parse(status), now); lines += HubStatus.of(s, now).line
        s.failed("unreachable", now); lines += HubStatus.of(s, now).line
        s.failed("unpaired", now); lines += HubStatus.of(s, now).line
        lines += HubStatus.of(Settings(MemoryKv()), now).line
        for (l in lines) {
            assertTrue(l, l.length <= HubStatus.MAX_LINE)
            assertTrue(l, Regex("^[A-Za-z0-9 ']+$").matches(l))
            for (w in listOf("secret", "192.168", "nas.", "d0123", "Zoë", "volume", "container")) assertFalse("$l has $w", l.contains(w, ignoreCase = true))
        }
    }

    @Test fun answersFastFromCachedFacts() {
        val s = paired(); s.answered(status, Status.parse(status), now)
        val t = System.nanoTime(); repeat(10_000) { HubStatus.of(s, now) }
        assertTrue((System.nanoTime() - t) / 1_000_000 < 200)
    }

    @Test(expected = IllegalArgumentException::class) fun onlyTheContractsStates() { HubStatus.Row("broken", "x", now) }
}
