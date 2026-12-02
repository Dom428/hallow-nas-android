package com.hallow.nas.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.security.PublicKey

/** one HTTP/1.1 request as a tiny test server reads it (the JDK's own HttpServer isn't on Android's test classpath) */
class Exchange(val requestMethod: String, val requestURI: URI, private val headers: Map<String, String>, val body: ByteArray, private val s: Socket) {
    fun header(k: String): String? = headers[k.lowercase()]
    fun respond(code: Int, text: String) {
        val b = text.toByteArray()
        s.getOutputStream().apply { write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); write(b); flush() }
        s.close()
    }
}

/** a tiny HTTP server on 127.0.0.1 for tests: one thread, one request per connection */
class MiniHttp(private val handle: (Exchange) -> Unit) {
    private val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = ss.localPort
    init {
        Thread {
            while (!ss.isClosed) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                try {
                    val inp = java.io.BufferedInputStream(s.getInputStream())
                    fun line(): String { val b = StringBuilder(); while (true) { val c = inp.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }; return b.toString() }
                    val (m, target) = line().split(" ").let { it[0] to it[1] }
                    val h = HashMap<String, String>()
                    while (true) { val l = line(); if (l.isEmpty()) break; val i = l.indexOf(':'); h[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim() }
                    val n = h["content-length"]?.toInt() ?: 0
                    val body = ByteArray(n); var got = 0; while (got < n) { val r = inp.read(body, got, n - got); if (r < 0) break; got += r }
                    handle(Exchange(m, URI(target), h, body, s))
                } catch (e: Exception) { try { s.close() } catch (_: Exception) { } }
            }
        }.apply { isDaemon = true }.start()
    }
    fun stop() = ss.close()
}

/** a made-up agent on 127.0.0.1: pairing with a one-time code, signed requests (with a replay cache), one protected container */
class FakeAgent(private val code: String = "48151623") {
    val devices = HashMap<String, PublicKey>()
    val pairBodies = ArrayList<String>()
    private val replays = HashSet<String>()
    var codeUsed = false
    private val server = MiniHttp { handle(it) }
    val base get() = "http://127.0.0.1:${server.port}"
    var status = """{"agent":"Hallow NAS agent","version":"1.0","host":{"uptime":90000,"cpu":12,"mem":48,"temp":41},
        "volumes":[{"name":"volume1","usedBytes":3000000000000,"totalBytes":4000000000000}],"drives":[{"name":"sda","model":"Made Up HDD","temp":35,"health":"ok"}],
        "containers":[{"name":"media","image":"made-up/media:latest","state":"running","health":null,"startedAt":"2026-11-30T10:00:00.000Z","hallow":false,"updateAvailable":true},
                      {"name":"cloudflared","image":"cloudflare/cloudflared","state":"running","hallow":false,"updateAvailable":null,"protected":true}],
        "services":[{"id":"places","name":"Hallow Places","version":"1.2","latest":"1.3","healthy":true}],
        "backups":[{"kind":"photos","lastWrite":"2026-11-30T03:00:00.000Z","sizeBytes":123456789}],
        "alerts":[{"id":"volume:volume1","level":"warning","kind":"volume","text":"volume1 is 91% full","since":"2026-11-30T09:00:00.000Z"}]}"""

    private fun send(x: Exchange, code: Int, body: String) = x.respond(code, body)

    private fun handle(x: Exchange) {
        run {
            val body = x.body
            val path = x.requestURI.rawPath + (x.requestURI.rawQuery?.let { "?$it" } ?: "")
            if (path == "/api/pair") {
                pairBodies += body.toString(Charsets.UTF_8)
                val j = Json.obj(body.toString(Charsets.UTF_8))
                if (codeUsed || j.str("code") != code) return@run send(x, 403, """{"error":"wrong-code","message":"That code isn't right."}""")
                codeUsed = true
                val id = "d" + (devices.size + 1)
                devices[id] = Signing.publicKeyOf(j.str("publicKey")!!)
                return@run send(x, 200, """{"ok":true,"deviceId":"$id","id":"$id"}""")
            }
            val dev = x.header("X-Device"); val time = x.header("X-Time")?.toLongOrNull(); val sig = x.header("X-Sig")
            val key = devices[dev] ?: return@run send(x, 401, """{"error":"unknown-device","message":"This phone isn't paired with the agent (or was removed)."}""")
            if (time == null || sig == null || !Signing.verify(key, x.requestMethod, path, time, body, sig, System.currentTimeMillis()))
                return@run send(x, 401, """{"error":"bad-signature","message":"The signature doesn't match this phone's key."}""")
            if (!replays.add("$dev $sig")) return@run send(x, 401, """{"error":"replay","message":"This exact request was already used."}""")
            when {
                path == "/api/status" -> send(x, 200, status)
                path.startsWith("/api/containers/media/logs") -> send(x, 200, "started\nlistening\n")
                path == "/api/containers/cloudflared/restart" -> send(x, 403, """{"error":"protected","message":"cloudflared is in the agent's protected list."}""")
                path == "/api/containers/media/check-update" -> send(x, 200, """{"ok":true,"updateAvailable":true}""")
                path.startsWith("/api/containers/media/") -> send(x, 200, """{"ok":true}""")
                else -> send(x, 404, """{"error":"not-found"}""")
            }
        }
    }
    fun stop() = server.stop()
}

// Pairing against a fake agent over real HTTP: the code, the key, the device id, then signed requests and the agent's refusals.
class PairingTest {
    private lateinit var agent: FakeAgent
    @Before fun up() { agent = FakeAgent() }
    @After fun down() = agent.stop()

    /** a port nothing listens on */
    private fun deadBase(): String { val s = ServerSocket(0); val p = s.localPort; s.close(); return "http://127.0.0.1:$p" }

    @Test fun codeAndAddresses() {
        assertEquals("12345678", Pairing.code("1234 5678")); assertEquals("12345678", Pairing.code(" 1234-5678 "))
        assertNull(Pairing.code("1234567")); assertNull(Pairing.code("123456789")); assertNull(Pairing.code("1234567a")); assertNull(Pairing.code("１２３４５６７８"))
        assertEquals("http://192.168.1.20:8095", Address.normalize("192.168.1.20:8095"))
        assertEquals("http://nas.local:8095", Address.normalize("nas.local:8095/"))
        assertEquals("https://nas.example.com", Address.normalize("nas.example.com"))
        assertEquals("https://nas.example.com", Address.normalize("https://nas.example.com/"))
        assertEquals("http://10.0.0.5:8095", Address.normalize("http://10.0.0.5:8095"))
        assertNull(Address.normalize("ftp://nas")); assertNull(Address.normalize("nas example")); assertNull(Address.normalize("https://u:p@nas.example.com")); assertNull(Address.normalize(""))
        assertTrue(Address.looksLocal("172.20.0.1")); assertFalse(Address.looksLocal("172.40.0.1")); assertFalse(Address.looksLocal("nas.example.com"))
        val (l, e) = Pairing.addresses("192.168.1.20:8095", "nas.example.com"); assertNull(e); assertEquals(listOf("http://192.168.1.20:8095", "https://nas.example.com"), l)
        assertTrue(Pairing.addresses("", "").second!!.contains("address"))
        assertTrue(Pairing.addresses("not an address", "").second!!.startsWith("The home address"))
    }

    @Test fun wrongCodeSaysSoAndNothingIsPaired() {
        val e = assertThrows(IOException::class.java) { Pairing.pair(listOf(agent.base), "11112222", "Test phone", SoftSigner()) }
        assertEquals("That code isn't right.", e.message)
        assertTrue(agent.devices.isEmpty())
        assertEquals("The code is 8 digits", assertThrows(IOException::class.java) { Pairing.pair(listOf(agent.base), "123", "x", SoftSigner()) }.message)
    }

    @Test fun pairsThenEveryRequestIsSigned() {
        val key = SoftSigner()
        val p = Pairing.pair(listOf(agent.base), "4815 1623", "Zoë's phone", key)
        assertEquals("d1", p.deviceId); assertEquals(agent.base, p.base)
        // what the phone sent: the code, its name and only the PUBLIC key (SPKI base64)
        val sent = Json.obj(agent.pairBodies.last())
        assertEquals("48151623", sent.str("code")); assertEquals("Zoë's phone", sent.str("name")); assertEquals(Signing.publicKeyBase64(key), sent.str("publicKey"))
        assertEquals(setOf("code", "name", "publicKey", "keyType"), sent.keys)
        // the code works once
        assertThrows(IOException::class.java) { Pairing.pair(listOf(agent.base), "48151623", "Another", SoftSigner()) }

        val s = Settings(MemoryKv())
        s.savePairing(p, "hallow-nas-device-test", "http://127.0.0.1:1", agent.base, "Zoë's phone", 1000L)
        assertTrue(s.paired); assertEquals(listOf(agent.base, "http://127.0.0.1:1"), s.addresses())   // the one that answered first

        val c = AgentClient(s.addresses(), s.deviceId, key)
        val st = c.status()
        assertEquals("1.0", st.version); assertEquals(1, st.attention.size); assertEquals(true, st.containers[0].updateAvailable); assertTrue(st.containers[1].protected)
        assertEquals("Hallow Places", st.services[0].name); assertTrue(st.services[0].updateAvailable)
        assertEquals("started\nlistening\n", c.logs("media"))
        assertEquals(true, c.action("media", "check-update")["updateAvailable"])
        c.action("media", "restart")
        val refused = assertThrows(Refused::class.java) { c.action("cloudflared", "restart") }
        assertEquals(403, refused.code); assertEquals("cloudflared is in the agent's protected list.", refused.message)
    }

    @Test fun triesTheOtherAddressAndRemembersIt() {
        val key = SoftSigner(); val dead = deadBase()
        val p = Pairing.pair(listOf(dead, agent.base), "48151623", "Test phone", key)
        assertEquals(agent.base, p.base)
        var answered: String? = null
        val c = AgentClient(listOf(dead, agent.base), p.deviceId, key, timeoutMs = 3000, onAnswer = { answered = it })
        c.status(); assertEquals(agent.base, answered)
        assertThrows(Unreachable::class.java) { AgentClient(listOf(dead), p.deviceId, key, timeoutMs = 3000).status() }
        assertTrue(assertThrows(IOException::class.java) { Pairing.pair(listOf(dead), "48151623", "x", SoftSigner()) }.message!!.startsWith("Can't reach your NAS"))
    }

    @Test fun aRemovedPhoneOrAnotherKeyIsNotPaired() {
        val key = SoftSigner()
        val p = Pairing.pair(listOf(agent.base), "48151623", "Test phone", key)
        assertThrows(NotPaired::class.java) { AgentClient(listOf(agent.base), p.deviceId, SoftSigner()).status() }   // another key
        agent.devices.clear()
        assertThrows(NotPaired::class.java) { AgentClient(listOf(agent.base), p.deviceId, key).status() }            // removed on the PC
    }

    @Test fun eventsParseRaisedNotCleared() {
        val e = Events.parse("""{"events":[{"id":4,"at":"2026-11-30T09:00:00.000Z","type":"raised","alert":{"id":"volume:volume1","level":"warning","kind":"volume","text":"volume1 is 91% full","since":"2026-11-30T09:00:00.000Z"}},
            {"id":5,"at":"2026-11-30T09:05:00.000Z","type":"cleared","alert":{"id":"container:media:exited","level":"warning","kind":"container","text":"media stopped"}}],"last":5,
            "open":[{"id":"volume:volume1","level":"warning","kind":"volume","text":"volume1 is 91% full","since":"2026-11-30T09:00:00.000Z"}]}""", "3")
        assertEquals(listOf("volume:volume1"), e.alerts.map { it.id })
        assertEquals("5", e.last); assertEquals(1, e.open!!.size)
        assertEquals(Events(emptyList(), "9", emptyList()), Events.parse("""{"events":[],"last":9,"open":[]}""", "9"))
        assertEquals("9", Events.parse("", "9").last)
    }
}
