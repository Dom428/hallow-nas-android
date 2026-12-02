// Hallow NAS for Android - talking to the Hallow NAS agent. Plain HttpURLConnection, short timeouts (a long one only for the events
// long-poll), every request after pairing signed (Signing). Two addresses: the home one (http://192.168.x.x:8095, plain http on your own
// network - nothing secret is ever in a body, and every request is signed) and the tunnel one (https://nas.<your domain>); the one that
// answered last is tried first. Nothing here logs an address, a container name or a log line.
package com.hallow.nas.core

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

class Resp(val code: Int, val text: String, val base: String) {
    val ok: Boolean get() = code in 200..299
    val json: Map<String, Any?>? get() = try { Json.obj(text) } catch (e: Exception) { null }
    /** the agent's own words for a refusal ({"error": "protected", "message": "..."}), else null; a bare error code isn't words */
    val reason: String? get() = json?.let { j -> j.str("message") ?: j.str("reason") ?: j.str("error")?.takeIf { it.contains(' ') } }?.takeIf { it.isNotBlank() }
    /** the agent's error code ("unknown-device", "clock", "protected" ...) */
    val error: String? get() = json.str("error")
}

/** none of the addresses answered */
class Unreachable(cause: Throwable? = null) : IOException("Can't reach your NAS", cause)
/** the agent doesn't know this phone any more (removed on the PC, or the agent was reset) */
class NotPaired : IOException("Your NAS doesn't know this phone any more - pair it again")
/** the agent answered but said no; [message] is its reason */
class Refused(val code: Int, reason: String) : IOException(reason)

/** one HTTP exchange (swapped for a fake in tests) */
fun interface Http {
    fun exchange(url: String, method: String, headers: Map<String, String>, body: ByteArray?, timeoutMs: Int): Pair<Int, String>
}

object UrlHttp : Http {
    override fun exchange(url: String, method: String, headers: Map<String, String>, body: ByteArray?, timeoutMs: Int): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = minOf(timeoutMs, 8000); c.readTimeout = timeoutMs; c.requestMethod = method; c.instanceFollowRedirects = false; c.useCaches = false
            c.setRequestProperty("User-Agent", "HallowNASAndroid")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return code to text
        } finally { c.disconnect() }
    }
}

object Address {
    /** "192.168.1.20:8095" -> "http://192.168.1.20:8095", "nas.example.com" -> "https://nas.example.com"; null when it can't be an address */
    fun normalize(input: String): String? {
        var s = input.trim().trimEnd('/')
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        if (!s.contains("://")) s = (if (looksLocal(s.substringBefore('/').substringBefore(':'))) "http://" else "https://") + s
        return try {
            val u = URI(s)
            if (u.scheme !in setOf("http", "https") || u.host.isNullOrEmpty() || u.rawQuery != null || u.rawFragment != null || u.rawUserInfo != null) null
            else s
        } catch (e: Exception) { null }
    }
    /** an address on your own network (plain http is fine there; the app says so) */
    fun looksLocal(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa") || !h.contains('.')) return true
        val p = h.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size != 4) return false
        return p[0] == 10 || p[0] == 127 || (p[0] == 192 && p[1] == 168) || (p[0] == 172 && p[1] in 16..31) || (p[0] == 169 && p[1] == 254)
    }
    fun isPlainHttp(base: String) = base.startsWith("http://", ignoreCase = true)
    /** what the agent sees as the request's path (any path in the address, the API path and its query) */
    fun signedPath(url: String): String { val u = URI(url); return (u.rawPath ?: "/").ifEmpty { "/" } + (u.rawQuery?.let { "?$it" } ?: "") }
}

/**
 * [bases] the addresses to try, in order; [onAnswer] is told which one answered (to try it first next time).
 * [deviceId] and [signer] are null only for pairing.
 */
class AgentClient(
    private val bases: List<String>, private val deviceId: String?, private val signer: Signer?,
    private val http: Http = UrlHttp, private val clock: () -> Long = { System.currentTimeMillis() }, private val timeoutMs: Int = 15000,
    private val onAnswer: (String) -> Unit = {},
) {
    /** one request, tried on each address until one answers (any HTTP answer counts); signed when paired */
    fun call(method: String, path: String, body: String? = null, timeout: Int = timeoutMs): Resp {
        if (bases.isEmpty()) throw Unreachable()
        val bytes = body?.toByteArray(Charsets.UTF_8)
        var last: Exception? = null
        for (b in bases) {
            val url = b.trimEnd('/') + path
            val h = LinkedHashMap<String, String>()
            h["Accept"] = "application/json"
            if (deviceId != null && signer != null) h.putAll(Signing.headers(deviceId, signer, method, Address.signedPath(url), clock(), bytes ?: if (method == "GET") null else ByteArray(0)))
            try {
                val (code, text) = http.exchange(url, method, h, bytes ?: if (method == "POST") ByteArray(0) else null, timeout)
                onAnswer(b)
                return Resp(code, text, b)
            } catch (e: IOException) { last = e }
        }
        throw Unreachable(last)
    }

    /** the answer, or NotPaired (the agent doesn't know this phone or its key) / Refused (anything else it said no to, in its words) */
    fun ok(r: Resp): Resp {
        if (r.code == 401 && r.error.let { it == null || it == "unknown-device" || it == "bad-signature" }) throw NotPaired()
        if (r.code == 401 && r.error == "clock") throw Refused(401, "This phone's clock is more than a minute off from your NAS's - set it to automatic time")
        if (!r.ok) throw Refused(r.code, r.reason ?: "Your NAS said no (${r.code})")
        return r
    }

    /** GET /api/status, as text (kept as it came) */
    fun statusText(): String = ok(call("GET", "/api/status")).text
    fun status(): Status = Status.parse(statusText())
    fun logs(name: String, tail: Int = 200): String = ok(call("GET", "/api/containers/${enc(name)}/logs?tail=$tail")).text
    /** waits up to [waitMs] for alerts newer than [since]; returns them (empty when none came) */
    fun events(since: String?, waitMs: Int = 55_000): Events {
        val r = ok(call("GET", "/api/events" + (since?.let { "?since=" + enc(it) } ?: ""), timeout = waitMs + 15_000))
        return Events.parse(r.text, since)
    }
    /** restart | stop | start | check-update | update | rollback -> the agent's answer */
    fun action(name: String, action: String): Map<String, Any?> {
        require(action in Actions.ALL) { "unknown action" }
        val r = ok(call("POST", "/api/containers/${enc(name)}/$action", "{}"))
        return r.json ?: emptyMap()
    }

    companion object {
        fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
    }
}

/** the long-poll's answer: newly raised alerts, the id to ask from next time, and (when the agent sends it) every open alert */
data class Events(val alerts: List<Alert>, val last: String?, val open: List<Alert>? = null) {
    companion object {
        @Suppress("UNCHECKED_CAST")
        fun parse(text: String, since: String?): Events {
            val v = if (text.isBlank()) null else Json.parse(text)
            val m = v as? Map<String, Any?>
            val list = when {
                v is List<*> -> v.mapNotNull { it as? Map<String, Any?> }
                // agent 1.0: {"events":[{"id":7,"at":"...","type":"raised"|"cleared","alert":{...}}],"last":7,"open":[...]} - a cleared alert isn't news
                m != null -> (m.list("events").ifEmpty { m.list("alerts") }).mapNotNull { it as? Map<String, Any?> }.filter { it.str("type") != "cleared" }.map { e -> e.obj("alert") ?: e }
                else -> emptyList()
            }
            val alerts = Status.alerts(list)
            val last = m?.let { it.str("last") ?: it.num("last")?.let { n -> Json.write(n) } ?: it.str("next") ?: it.num("next")?.let { n -> Json.write(n) } }
                ?: list.lastOrNull()?.let { e -> e.str("eventId") ?: e.num("eventId")?.let { Json.write(it) } } ?: alerts.lastOrNull()?.id ?: since
            return Events(alerts, last, m?.takeIf { it["open"] is List<*> }?.let { Status.alerts(it.objs("open")) })
        }
    }
}

object Actions {
    val ALL = listOf("restart", "stop", "start", "check-update", "update", "rollback")
    fun label(a: String) = when (a) { "restart" -> "Restart"; "stop" -> "Stop"; "start" -> "Start"; "check-update" -> "Check for an update"; "update" -> "Update"; "rollback" -> "Roll back"; else -> a }
    /** the confirmation question for an action on a container */
    fun question(a: String, name: String) = when (a) {
        "restart" -> "Restart $name?"
        "stop" -> "Stop $name?"
        "start" -> "Start $name?"
        "check-update" -> "Check $name for an update?"
        "update" -> "Update $name?"
        "rollback" -> "Roll $name back?"
        else -> "$a $name?"
    }
    fun detail(a: String) = when (a) {
        "restart" -> "It stops and starts again - anything using it pauses for a moment."
        "stop" -> "It stays stopped until you start it again."
        "start" -> "It starts with its usual settings."
        "check-update" -> "Your NAS asks for the image's newest version without downloading it."
        "update" -> "Your NAS downloads the newest image and recreates the container with the same settings. The old image is kept, so you can roll back."
        "rollback" -> "Your NAS goes back to the image it had before the last update."
        else -> ""
    }
}
