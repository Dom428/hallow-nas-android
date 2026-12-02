package com.hallow.nas.core

import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        assertEquals("1.0", st.version)
        assertEquals(1123200L, st.host.uptimeSec); assertEquals("13 days 0 h", Format.uptime(st.host.uptimeSec))
        assertTrue(st.host.mem!! in 0.0..100.0)
        assertTrue(st.volumes.single().totalBytes > 0)
        assertTrue(st.drives.isNotEmpty())
        assertEquals(setOf("cloudflared", "hallow-places", "media"), st.containers.map { it.name }.toSet())
        assertTrue(st.containers.single { it.name == "cloudflared" }.protected)
        assertTrue(st.containers.single { it.name == "hallow-places" }.hallow)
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
}
