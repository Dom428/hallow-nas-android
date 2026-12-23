package com.hallow.nas.core

import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runners.MethodSorters
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.Writer
import java.nio.file.Files
import java.util.concurrent.TimeUnit

// The cross test: this app's client against the REAL Hallow NAS agent (server.js in C:\Users\<you>\HallowNAS\agent, or
// HALLOW_NAS_TEST_AGENT), run with Node on 127.0.0.1 by agent-harness.mjs with the agent's own stand-ins (made-up /proc, /sys and
// Docker - nothing real). Pairing with the code the agent made, signed status / logs / events / actions, its refusals (protected,
// replay, clock, unknown device). Skipped when Node or the agent (with its test helpers) isn't there.
// 1.1 (agent 1.1): features, history (24 h / 7 days), storage with a shared folder, the warning threshold (set and refused), the alerts
// centre (acknowledge one / all, mute a kind and an id, a raised event that says muted and is never notified, unmute, refusals) and the
// live log's logs since a time (only the newer lines, merged without doubles).
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class AgentCrossTest {
    companion object {
        private var proc: Process? = null
        private var out: BufferedReader? = null
        private var inp: Writer? = null
        private var dir: File? = null
        private var port = 0
        private var code = ""
        private val key = SoftSigner()
        private var device: String? = null

        @BeforeClass @JvmStatic fun start() {
            val agent = File((System.getProperty("hallow.nas.agent") ?: ""))
            val node = (System.getProperty("hallow.nas.node") ?: "").ifEmpty { "node" }
            val ready = File(agent, "server.js").exists() && File(agent, "test/helpers.mjs").exists() && File(agent, "test/fake-docker.mjs").exists()
            if (!ready || !(try { ProcessBuilder(node, "--version").start().waitFor(20, TimeUnit.SECONDS) } catch (e: Exception) { false })) return
            dir = Files.createTempDirectory("hallow-nas-cross").toFile()
            val script = File(dir, "agent-harness.mjs").apply { writeBytes(AgentCrossTest::class.java.getResourceAsStream("/agent-harness.mjs")!!.readBytes()) }
            val p = ProcessBuilder(node, script.absolutePath, agent.absolutePath).redirectError(ProcessBuilder.Redirect.INHERIT).start()
            proc = p; out = p.inputStream.bufferedReader(); inp = p.outputStream.writer()
            val first = Json.obj(out!!.readLine() ?: error("the agent harness didn't start"))
            port = first.int("port")!!; code = first.str("code")!!
            println("cross test: the real Hallow NAS agent from $agent on 127.0.0.1:$port")
        }
        @AfterClass @JvmStatic fun stop() {
            try { inp?.apply { write("quit\n"); flush() } } catch (_: Exception) { }
            proc?.let { if (!it.waitFor(10, TimeUnit.SECONDS)) it.destroyForcibly() }
            dir?.deleteRecursively()
        }
        private fun cmd(c: String): Map<String, Any?> { inp!!.write("$c\n"); inp!!.flush(); return Json.obj(out!!.readLine()) }
    }

    private val base get() = "http://127.0.0.1:$port"
    private fun client(clock: () -> Long = { System.currentTimeMillis() }, signer: Signer = key, id: String? = device) = AgentClient(listOf(base), id, signer, clock = clock)
    private fun paired() { assumeTrue("Node or the agent isn't there", proc != null); assertNotNull("pairing ran first", device) }

    @Test fun a_pairing() {
        assumeTrue("Node or the agent isn't there", proc != null)
        val wrong = if (code == "11111111") "22222222" else "11111111"
        assertEquals("That code isn't right.", assertThrows(IOException::class.java) { Pairing.pair(listOf(base), wrong, "Test phone", SoftSigner()) }.message)
        val p = Pairing.pair(listOf(base), code, "Test phone", key)
        assertTrue(p.deviceId.startsWith("d")); device = p.deviceId
        // one use only
        assertTrue(assertThrows(IOException::class.java) { Pairing.pair(listOf(base), code, "Again", SoftSigner()) }.message!!.contains("pairing code"))
    }

    @Test fun b_status() {
        paired()
        val text = client().statusText()
        val st = Status.parse(text)
        assertEquals("1.1", st.version)
        assertEquals(listOf("history", "storage", "alerts-centre", "logs-since"), st.features); assertFalse(st.needsAgentUpdate)
        assertEquals(90, st.fullPercent)
        assertTrue(st.alerts.all { it.key != null })
        assertEquals(1123200L, st.host.uptimeSec); assertEquals("13 days 0 h", Format.uptime(st.host.uptimeSec))
        assertTrue(st.host.mem!! in 0.0..100.0)
        assertTrue(st.volumes.single().totalBytes > 0)
        assertTrue(st.drives.isNotEmpty())
        assertEquals(setOf("cloudflared", "hallow-places", "media"), st.containers.map { it.name }.toSet())
        assertTrue(st.containers.single { it.name == "cloudflared" }.protected)
        assertTrue(st.containers.single { it.name == "hallow-places" }.hallow)
        // 1.5: the exit code and out-of-memory flag the agent sends beyond the contract
        assertTrue(st.containers.all { it.exitCode == 0 && !it.oomKilled })
        assertEquals(true, st.services.single().healthy)
        val s = Settings(MemoryKv()); s.deviceId = device; s.home = base
        s.answered(text, st, 5L)
        assertEquals(st.attention.size.toLong(), s.alertCount)
    }

    @Test fun c_logsAndActions() {
        paired()
        assertTrue(client().logs("media").contains("listening on 8096"))
        val r = assertThrows(Refused::class.java) { client().action("cloudflared", "restart") }
        assertEquals(403, r.code); assertTrue(r.message!!, r.message!!.contains("protected"))
        client().action("media", "restart")
        assertThrows(Refused::class.java) { client().action("no-such-thing", "stop") }
    }

    @Test fun d_alertsAndEvents() {
        paired()
        val first = client().events(null)
        cmd("break")   // a container stops unexpectedly
        val ev = client().events(first.last, waitMs = 1500)
        val raised = ev.alerts.single { it.id.startsWith("container:broken-app") }
        assertEquals("container", raised.kind)
        assertTrue(ev.open!!.any { it.id == raised.id })
        // notified once, and the words never name the container
        val book = AlertBook.pick(ev.alerts, emptyMap(), full = false, notify = true, includeInfo = false)
        assertTrue(book.notify.any { it.id == raised.id })
        for (a in book.notify) assertFalse(AlertBook.words(a).contains("broken"))
        assertTrue(AlertBook.pick(client().status().alerts, book.notified, full = true, notify = true, includeInfo = false).notify.none { it.id == raised.id })
        // nothing new: the long-poll waits, then answers empty
        val quiet = client().events(ev.last, waitMs = 1500)
        assertTrue(quiet.alerts.isEmpty()); assertEquals(ev.last, quiet.last)
    }

    @Test fun e_refusals() {
        paired()
        val now = System.currentTimeMillis()
        // the same request twice (same time, same signature canonical string) - the second is a replay
        val fixed = client(clock = { now })
        fixed.status()
        assertTrue(assertThrows(Refused::class.java) { fixed.status() }.message!!.contains("already used"))
        // a clock more than a minute off
        assertTrue(assertThrows(Refused::class.java) { client(clock = { now - 5 * 60_000 }).status() }.message!!.contains("clock"))
        // another key with this device id, or an unknown device
        assertThrows(NotPaired::class.java) { client(signer = SoftSigner()).status() }
        assertThrows(NotPaired::class.java) { client(id = "d000000000000000000000000").status() }
    }

    // ---------------------------------------------------------------- 1.1
    @Test fun f_history() {
        paired()
        val h = client().history(History.DAY)
        assertEquals(History.DAY, h.range); assertEquals(300L, h.stepSeconds); assertEquals(288, h.times.size)
        for (s in listOf(h.cpu, h.mem, h.rxBps, h.txBps)) assertEquals(288, s.size)
        assertTrue(h.times.zipWithNext().all { (a, b) -> b - a == 300_000L })
        assertTrue("memory recorded", h.mem.any { it != null }); assertTrue("CPU between two looks", h.cpu.any { it != null })
        assertTrue("the network between two looks", h.rxBps.any { it != null && it > 0 })
        assertTrue("nothing seen a day ago: a gap, not zero", h.mem.first() == null)
        val media = h.containers.single { it.name == "media" }
        assertEquals(400.0 * 1024 * 1024, media.memBytes.filterNotNull().last(), 1.0)
        assertTrue(Graph.describe("Memory use", h.range, h.mem) { Format11.pct(it) }.startsWith("Memory use, the last 24 hours: lowest "))
        val w = client().history(History.WEEK)
        assertEquals(3600L, w.stepSeconds); assertEquals(168, w.times.size)
        assertThrows(IllegalArgumentException::class.java) { client().history("1y") }
        assertEquals(400, client().call("GET", "/api/history?range=1y").code)   // the agent says no too
    }

    @Test fun g_storageAndThreshold() {
        paired()
        val s = client().storage()
        assertEquals(90, s.fullPercent); assertEquals(30, s.soonDays); assertNotNull(s.foldersMeasuredAt)
        assertEquals(listOf("volume" to "volume1", "folder" to "Photos"), s.items.map { it.kind to it.name })
        val photos = s.items.single { it.folder }
        assertEquals(4096L, photos.usedBytes); assertFalse(photos.partial)
        val vol = s.items.first()
        assertTrue(vol.totalBytes!! > 0 && vol.points.isNotEmpty())
        assertNull("minutes of history: no guess yet", vol.fullAt)
        assertEquals("Not enough history yet", StorageWords.full(vol, System.currentTimeMillis()))
        // the threshold: set, kept, refused when it isn't a whole 50-99, then back
        assertEquals(80, client().setFullPercent(80))
        assertEquals(80, client().fullPercent()); assertEquals(80, client().status().fullPercent); assertEquals(80, client().storage().fullPercent)
        assertThrows(IllegalArgumentException::class.java) { client().setFullPercent(20) }   // never sent
        val r = assertThrows(Refused::class.java) { client().ok(client().call("PUT", "/api/settings", "{\"fullPercent\":85.5}")) }
        assertEquals(400, r.code); assertTrue(r.message!!, r.message!!.contains("50 to 99"))
        assertEquals(90, client().setFullPercent(90))
    }

    @Test fun h_alertsCentre() {
        paired()
        val c = client().alertsCentre(7)
        val open = c.open.single { it.id == "container:broken-app:exited" }
        assertNotNull(open.key); assertNull(open.ack); assertFalse(open.muted); assertTrue(open.fresh)
        assertTrue(c.history.any { it.key == open.key && it.open })
        // acknowledge it: it stays open, with who saw it - and isn't notified any more
        assertEquals(1, client().ackKey(open.key!!))
        assertEquals(0, client().ackKey(open.key!!))
        assertEquals("Test phone", client().alertsCentre(7).open.single { it.id == open.id }.ack!!.by)
        val st = client().status()
        val seen = st.alerts.single { it.id == open.id }
        assertTrue(seen.ack); assertTrue(AlertBook.pick(listOf(seen), emptyMap(), full = true, notify = true, includeInfo = true).notify.isEmpty())
        val s = Settings(MemoryKv()); s.deviceId = device; s.home = base; s.answered("{}", st, 5L)
        assertEquals(st.attention.count { !it.ack && !it.muted }.toLong(), s.newAlerts)
        // mute every container alert for an hour: a container that stops now is raised muted and never notified
        val mutes = client().mute(Mutes.kindTarget("container"), 1)
        assertEquals(listOf("kind:container"), mutes.map { it.target }); assertEquals("Test phone", mutes.single().by)
        assertTrue(mutes.single().until!! - System.currentTimeMillis() in 3_500_000L..3_700_000L)
        val first = client().events(null)
        cmd("break2")
        val ev = client().events(first.last, waitMs = 1500)
        val raised = ev.alerts.single { it.id == "container:broken-two:exited" }
        assertTrue(raised.muted); assertNotNull(raised.key)
        assertTrue(AlertBook.pick(ev.alerts, emptyMap(), full = false, notify = true, includeInfo = true).notify.isEmpty())
        assertTrue(client().status().alerts.single { it.id == raised.id }.muted)
        // acknowledge all, unmute, and the agent's refusals
        assertTrue(client().ackAll() >= 1)
        assertTrue(client().alertsCentre(7).open.none { it.ack == null })
        assertTrue(client().unmute("kind:container").isEmpty())
        assertEquals(404, assertThrows(Refused::class.java) { client().unmute("kind:container") }.code)
        assertEquals(400, assertThrows(Refused::class.java) { client().mute("kind:nonsense", 1) }.code)
        // one alert until unmuted
        client().mute(open.id, null)
        val cc = client().alertsCentre(30)
        assertNull(cc.mutes.single().until); assertEquals(cc.mutes.single(), cc.muteFor(open.id, "container"))
        assertTrue(cc.open.single { it.id == open.id }.muted); assertFalse(cc.open.single { it.id == raised.id }.muted)
        assertTrue(client().unmute(open.id).isEmpty())
    }

    @Test fun i_logsSince() {
        paired()
        val first = client().logsSince("media", null)
        assertTrue(first.isNotEmpty()); assertTrue(first.all { it.stamp != null && it.since != null })
        assertTrue(first.any { it.text == "listening on 8096" })
        val since = LogTail.newest(first)!!
        assertEquals(LogTail.newest(first), first.last().since)
        assertTrue(client().logsSince("media", since).isEmpty())
        cmd("log made-up line, newer")
        val fresh = client().logsSince("media", since)
        assertEquals(listOf("made-up line, newer"), fresh.map { it.text })
        // asking again from an older time gives the same lines back: merged without doubles
        val again = client().logsSince("media", null)
        val merged = LogTail.merge(LogTail.merge(first, fresh), again)
        assertEquals(first.size + 1, merged.size); assertEquals("made-up line, newer", merged.last().text)
        assertEquals(1, LogTail.search(merged, "MADE-UP").size)
        assertEquals(400, client().call("GET", "/api/containers/media/logs?since=yesterday").code)
    }

    // 1.5: Forget this NAS - a second phone can't remove the first, removes itself, and then isn't known any more
    @Test fun z_forgetRemovesOnlyThisPhone() {
        paired()
        val code2 = cmd("code").str("code")!!
        val key2 = SoftSigner()
        val p2 = Pairing.pair(listOf(base), code2, "Second test phone", key2)
        val other = AgentClient(listOf(base), p2.deviceId, key2)
        assertEquals(Unpair.REFUSED, other.removeSelf(device!!))
        assertEquals(Unpair.REMOVED, other.removeSelf(p2.deviceId))
        assertThrows(NotPaired::class.java) { other.status() }
        assertEquals(Unpair.ALREADY_GONE, other.removeSelf(p2.deviceId))
        assertTrue(client().status().containers.isNotEmpty())   // the first phone is still paired
    }
}
