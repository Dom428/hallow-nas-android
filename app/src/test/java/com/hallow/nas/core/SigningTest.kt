package com.hallow.nas.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.TimeUnit

// Request signing exactly as the Hallow NAS agent contract says: X-Sig = ECDSA-P256-SHA256 over "METHOD\nPATH\nX-Time\nsha256(body)",
// checked here with Java and, when Node is there, with the agent's own verifySig (or a reference verifier written to the contract).
class SigningTest {
    private val t = 1764633600123L
    private val emptyHash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"

    @Test fun canonicalIsTheContractsExactString() {
        assertEquals("GET\n/api/status\n$t\n$emptyHash", Signing.canonical("GET", "/api/status", t, null))
        assertEquals("GET\n/api/status\n$t\n$emptyHash", Signing.canonical("get", "/api/status", t, ByteArray(0)))
        assertEquals("GET\n/api/containers/media/logs?tail=200\n$t\n$emptyHash", Signing.canonical("GET", "/api/containers/media/logs?tail=200", t, null))
        // sha256("{}")
        assertEquals("POST\n/api/containers/media/restart\n$t\n44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a",
            Signing.canonical("POST", "/api/containers/media/restart", t, "{}".toByteArray()))
        assertEquals(64, Signing.sha256Hex("x".toByteArray()).length)
        assertTrue(Regex("^[0-9a-f]{64}$").matches(Signing.sha256Hex("Ünïcödé".toByteArray())))
    }

    @Test fun headersCarryDeviceTimeAndAVerifyingSignature() {
        val k = SoftSigner()
        val h = Signing.headers("d0123", k, "POST", "/api/containers/media/stop", t, "{}".toByteArray())
        assertEquals(listOf("X-Device", "X-Time", "X-Sig"), h.keys.toList())
        assertEquals("d0123", h["X-Device"]); assertEquals(t.toString(), h["X-Time"])
        val pub = Signing.publicKeyOf(Signing.publicKeyBase64(k))
        assertTrue(Signing.verify(pub, "POST", "/api/containers/media/stop", t, "{}".toByteArray(), h["X-Sig"]!!, t + 1000))
        // anything changed -> no
        assertFalse(Signing.verify(pub, "POST", "/api/containers/media/start", t, "{}".toByteArray(), h["X-Sig"]!!, t))
        assertFalse(Signing.verify(pub, "POST", "/api/containers/media/stop", t + 1, "{}".toByteArray(), h["X-Sig"]!!, t))
        assertFalse(Signing.verify(pub, "POST", "/api/containers/media/stop", t, "{ }".toByteArray(), h["X-Sig"]!!, t))
        assertFalse(Signing.verify(pub, "GET", "/api/containers/media/stop", t, "{}".toByteArray(), h["X-Sig"]!!, t))
        assertFalse(Signing.verify(Signing.publicKeyOf(Signing.publicKeyBase64(SoftSigner())), "POST", "/api/containers/media/stop", t, "{}".toByteArray(), h["X-Sig"]!!, t))
        // and only within a minute
        assertFalse(Signing.verify(pub, "POST", "/api/containers/media/stop", t, "{}".toByteArray(), h["X-Sig"]!!, t + 61_000))
        assertFalse(Signing.verify(pub, "POST", "/api/containers/media/stop", t, "{}".toByteArray(), h["X-Sig"]!!, t - 61_000))
    }

    @Test fun thePublicKeyIsP256SubjectPublicKeyInfo() {
        val der = SoftSigner().publicKey
        assertEquals(91, der.size)   // SEQUENCE { id-ecPublicKey, prime256v1 } + the 65-byte uncompressed point
        assertEquals("3059301306072a8648ce3d020106082a8648ce3d030107034200", der.copyOf(26).joinToString("") { "%02x".format(it) })
    }

    @Test fun theClientSignsThePathTheAgentSees() {
        val k = SoftSigner(); val seen = ArrayList<Triple<String, String, Map<String, String>>>()
        val http = Http { url, method, headers, body, _ -> seen += Triple(url, method, headers); assertTrue(Signing.verify(Signing.publicKeyOf(Signing.publicKeyBase64(k)), method,
            Address.signedPath(url), headers["X-Time"]!!.toLong(), body, headers["X-Sig"]!!, headers["X-Time"]!!.toLong())); 200 to "{}" }
        val c = AgentClient(listOf("https://nas.example.com/agent"), "d1", k, http, clock = { t })
        c.call("GET", "/api/containers/my%20app/logs?tail=200")
        c.call("POST", "/api/containers/media/restart", "{}")
        assertEquals("/agent/api/containers/my%20app/logs?tail=200", Address.signedPath(seen[0].first))
        assertEquals("https://nas.example.com/agent/api/containers/media/restart", seen[1].first)
        assertEquals("/api/containers/media%20x/logs", "/api/containers/${AgentClient.enc("media x")}/logs")
    }

    /** the same signatures, checked by Node (the agent's own verifySig when its folder is there) */
    @Test fun nodeAgrees() {
        val node = (System.getProperty("hallow.nas.node") ?: "").ifEmpty { "node" }
        assumeTrue("Node isn't there", try { ProcessBuilder(node, "--version").start().waitFor(20, TimeUnit.SECONDS) } catch (e: Exception) { false })
        val agent = (System.getProperty("hallow.nas.agent") ?: "")
        val k = SoftSigner()
        val cases = listOf(Triple("GET", "/api/status", null), Triple("GET", "/api/events?since=12", null), Triple("POST", "/api/containers/media/restart", "{}"),
            Triple("POST", "/api/pair", "{\"code\":\"12345678\",\"name\":\"Zoë's phone\"}"))
        val dir = Files.createTempDirectory("hallow-nas-sig").toFile()
        try {
            val json = Json.write(mapOf("agent" to agent, "cases" to cases.mapIndexed { i, (m, p, b) ->
                val bytes = b?.toByteArray(Charsets.UTF_8)
                val h = Signing.headers("d1", k, m, p, t + i, bytes)
                mapOf("method" to m, "path" to p, "time" to (t + i).toString(), "body" to Base64.getEncoder().encodeToString(bytes ?: ByteArray(0)), "sig" to h["X-Sig"],
                    "spki" to Signing.publicKeyBase64(k), "canonical" to Signing.canonical(m, p, t + i, bytes))
            } + listOf(mapOf("method" to "GET", "path" to "/api/status", "time" to t.toString(), "body" to "", "spki" to Signing.publicKeyBase64(k), "canonical" to Signing.canonical("GET", "/api/status", t, null),
                // a signature over a different path must not verify
                "sig" to Signing.headers("d1", k, "GET", "/api/statuz", t, null)["X-Sig"]))))
            val input = File(dir, "cases.json").apply { writeText(json) }
            val script = File(dir, "verify-sig.mjs").apply { writeBytes(SigningTest::class.java.getResourceAsStream("/verify-sig.mjs")!!.readBytes()) }
            val p = ProcessBuilder(node, script.absolutePath, input.absolutePath).redirectErrorStream(true).start()
            val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
            assertTrue(out, p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0)
            val r = Json.obj(out.trim().lines().last())
            val agentHasAuth = agent.isNotEmpty() && File(agent, "lib/auth.js").exists()
            assertEquals(if (agentHasAuth) "agent" else "reference", r.str("source"))
            println("signing cross check: Node (" + r.str("source") + ") on " + cases.size + " requests")
            val res = r.objs("results")
            assertEquals(cases.size + 1, res.size)
            for (i in cases.indices) { assertTrue("case $i canonical", res[i]["canonical"] == true); assertTrue("case $i verifies", res[i]["ok"] == true) }
            assertTrue(res.last()["canonical"] == true); assertFalse("a signature over another path", res.last()["ok"] == true)
        } finally { dir.deleteRecursively() }
    }
}
