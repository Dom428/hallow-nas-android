// Hallow NAS for Android - signed requests (the Hallow NAS agent contract, "Access"). After pairing, every request carries
//   X-Device  the device id the agent gave this phone at pairing
//   X-Time    now, unix ms (the agent accepts +-60 s and refuses a replay within 60 s)
//   X-Sig     ECDSA P-256 / SHA-256 over  METHOD "\n" PATH "\n" X-Time "\n" sha256(body)
// PATH is the request's path with its query string, exactly as sent (e.g. /api/containers/web/logs?tail=200); sha256(body) is lower-case
// hex of the body's bytes (of no bytes for a GET). The signature is the standard DER encoding, in base64. The private key lives in the
// Android Keystore (KeystoreSigner) and never leaves it; the unit tests use a software key with the same algorithm.
package com.hallow.nas.core

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/** something that signs with this phone's device key */
interface Signer {
    /** the public key, X.509 SubjectPublicKeyInfo DER (what pairing sends, in base64) */
    val publicKey: ByteArray
    /** ECDSA P-256 / SHA-256 over [data], DER encoded */
    fun sign(data: ByteArray): ByteArray
}

/** a software P-256 key (tests and the fake agent; the app itself uses the Android Keystore) */
class SoftSigner(val pair: KeyPair = generate()) : Signer {
    override val publicKey: ByteArray get() = pair.public.encoded
    override fun sign(data: ByteArray): ByteArray = Signature.getInstance(Signing.ALGORITHM).run { initSign(pair.private); update(data); sign() }
    companion object {
        fun generate(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    }
}

object Signing {
    const val ALGORITHM = "SHA256withECDSA"
    const val DEVICE = "X-Device"; const val TIME = "X-Time"; const val SIG = "X-Sig"
    /** how far the phone's clock may be from the agent's */
    const val SKEW_MS = 60_000L

    fun sha256Hex(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** the exact string that is signed */
    fun canonical(method: String, path: String, time: Long, body: ByteArray?): String =
        method.uppercase() + "\n" + path + "\n" + time + "\n" + sha256Hex(body ?: ByteArray(0))

    /** the three headers for one request */
    fun headers(deviceId: String, signer: Signer, method: String, path: String, time: Long, body: ByteArray?): Map<String, String> {
        val sig = signer.sign(canonical(method, path, time, body).toByteArray(Charsets.UTF_8))
        return linkedMapOf(DEVICE to deviceId, TIME to time.toString(), SIG to Base64.getEncoder().encodeToString(sig))
    }

    fun publicKeyBase64(signer: Signer): String = Base64.getEncoder().encodeToString(signer.publicKey)

    /** the agent's side of the check (used by the tests' fake agent): signature, clock, nothing else */
    fun verify(key: PublicKey, method: String, path: String, time: Long, body: ByteArray?, sigBase64: String, now: Long): Boolean {
        if (Math.abs(now - time) > SKEW_MS) return false
        val sig = try { Base64.getDecoder().decode(sigBase64) } catch (e: IllegalArgumentException) { return false }
        return try {
            Signature.getInstance(ALGORITHM).run { initVerify(key); update(canonical(method, path, time, body).toByteArray(Charsets.UTF_8)); verify(sig) }
        } catch (e: Exception) { false }
    }

    fun publicKeyOf(spkiBase64: String): PublicKey =
        java.security.KeyFactory.getInstance("EC").generatePublic(java.security.spec.X509EncodedKeySpec(Base64.getDecoder().decode(spkiBase64)))
}
