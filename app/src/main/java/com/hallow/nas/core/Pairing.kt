// Hallow NAS for Android - pairing (the Hallow NAS agent contract, "Access"): Hallow NAS on the PC (or `docker logs`) shows a one-time
// 8-digit code for 10 minutes; the phone POSTs it to /api/pair with its name and its device public key (ECDSA P-256, made in the Android
// Keystore and never exportable) and gets its device id. No password anywhere: from then on every request is signed with that key.
package com.hallow.nas.core

import java.io.IOException

data class Paired(val deviceId: String, val base: String)

object Pairing {
    /** "1234 5678" / "1234-5678" -> "12345678"; null unless it's exactly 8 digits */
    fun code(input: String): String? {
        val d = input.filter { !it.isWhitespace() && it != '-' }
        return if (d.length == 8 && d.all { it in '0'..'9' }) d else null
    }

    /** the addresses as typed -> the ones to try (home first), or the problem in plain words */
    fun addresses(home: String, tunnel: String): Pair<List<String>, String?> {
        val h = home.trim(); val t = tunnel.trim()
        if (h.isEmpty() && t.isEmpty()) return emptyList<String>() to "Type your NAS's home address, its tunnel address, or both"
        val hn = if (h.isEmpty()) null else Address.normalize(h) ?: return emptyList<String>() to "The home address doesn't look right - like 192.168.1.20:8095"
        val tn = if (t.isEmpty()) null else Address.normalize(t) ?: return emptyList<String>() to "The tunnel address doesn't look right - like nas.example.com"
        return listOfNotNull(hn, tn).distinct() to null
    }

    /** pairs: the agent's device id and the address that answered. Throws IOException with words for the screen. */
    fun pair(bases: List<String>, code: String, deviceName: String, signer: Signer, http: Http = UrlHttp): Paired {
        val c = code(code) ?: throw IOException("The code is 8 digits")
        val body = Json.write(linkedMapOf("code" to c, "name" to deviceName.trim().take(60).ifEmpty { "Android phone" }, "publicKey" to Signing.publicKeyBase64(signer),
            "keyType" to "ecdsa-p256-spki"))
        val r = try { AgentClient(bases, null, null, http).call("POST", "/api/pair", body) }
            catch (e: Unreachable) { throw IOException("Can't reach your NAS at " + (if (bases.size == 1) "that address" else "either address") + " - check it and that the Hallow NAS agent is running") }
        if (r.code == 429) throw IOException(r.reason ?: "Too many tries - wait a minute and try again")
        if (r.code == 400 || r.code == 401 || r.code == 403 || r.code == 404 && r.json != null) throw IOException(r.reason ?: "That code didn't work - it may have expired. Show a new one in Hallow NAS on your PC.")
        if (!r.ok) throw IOException(if (r.code == 404) "That address answered, but it isn't the Hallow NAS agent" else "Your NAS answered ${r.code}")
        val j = r.json ?: throw IOException("That address answered, but it isn't the Hallow NAS agent")
        val id = j.str("deviceId") ?: j.str("device") ?: j.str("id") ?: j.obj("device").str("id") ?: throw IOException("Your NAS didn't send a device id")
        return Paired(id, r.base)
    }
}
