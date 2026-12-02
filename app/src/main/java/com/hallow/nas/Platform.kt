// Hallow NAS for Android - the phone's side of things: the device key in the Android Keystore (ECDSA P-256, made on this phone, never
// exportable - the agent only ever sees the public key), the app's private preferences, and the unlocked session (in memory only).
package com.hallow.nas

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.hallow.nas.core.Kv
import com.hallow.nas.core.Settings
import com.hallow.nas.core.Signer
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** the device key: made in the Android Keystore (StrongBox when the phone has it), signing only, never exportable. Each pairing makes a new
 *  key under a new alias; the old one is deleted only once the new pairing worked. */
class KeystoreSigner private constructor(val alias: String) : Signer {
    private fun ks() = KeyStore.getInstance(STORE).apply { load(null) }
    override val publicKey: ByteArray get() = ks().getCertificate(alias).publicKey.encoded
    override fun sign(data: ByteArray): ByteArray {
        val k = ks().getKey(alias, null) as PrivateKey
        return Signature.getInstance("SHA256withECDSA").run { initSign(k); update(data); sign() }
    }

    companion object {
        const val STORE = "AndroidKeyStore"

        fun exists(alias: String): Boolean = try { KeyStore.getInstance(STORE).apply { load(null) }.containsAlias(alias) } catch (e: Exception) { false }
        fun get(alias: String?): KeystoreSigner? = if (alias != null && exists(alias)) KeystoreSigner(alias) else null

        /** a NEW key under a new alias */
        fun create(): KeystoreSigner {
            val alias = "hallow-nas-device-" + java.util.UUID.randomUUID().toString().take(8)
            fun spec(strongBox: Boolean) = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .apply { if (strongBox && Build.VERSION.SDK_INT >= 28) setIsStrongBoxBacked(true) }
                .build()
            try {
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply { initialize(spec(true)) }.generateKeyPair()
            } catch (e: Exception) {   // no StrongBox on this phone: the Keystore's usual (TEE) key
                delete(alias)
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, STORE).apply { initialize(spec(false)) }.generateKeyPair()
            }
            return KeystoreSigner(alias)
        }

        fun delete(alias: String?) { if (alias != null) try { KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(alias) } catch (_: Exception) { } }
        /** every key this app made (Forget) */
        fun deleteAll() { try { val ks = KeyStore.getInstance(STORE).apply { load(null) }; for (a in ks.aliases().toList()) if (a.startsWith("hallow-nas-device")) ks.deleteEntry(a) } catch (_: Exception) { } }
    }
}

class PrefsKv(ctx: Context) : Kv {
    private val p = ctx.getSharedPreferences("nas", Context.MODE_PRIVATE)
    override fun str(k: String): String? = try { p.getString(k, null) } catch (e: ClassCastException) { null }
    override fun long(k: String): Long? = if (!p.contains(k)) null else try { p.getLong(k, 0) } catch (e: ClassCastException) { null }
    override fun put(k: String, v: Any?) {
        val e = p.edit()
        when (v) { null -> e.remove(k); is String -> e.putString(k, v); is Long -> e.putLong(k, v); is Int -> e.putLong(k, v.toLong()); is Boolean -> e.putBoolean(k, v); else -> e.putString(k, v.toString()) }
        e.apply()
    }
    override fun clear() { p.edit().clear().apply() }
}

object Stores {
    @Volatile private var s: Settings? = null
    fun settings(ctx: Context): Settings = s ?: synchronized(this) { s ?: Settings(PrefsKv(ctx.applicationContext)).also { s = it } }
}

/** unlocked or not - in memory only, so a new process always starts locked */
object Session {
    @Volatile var unlocked = false
    /** when the app last went to the background (locks again after [GRACE_MS]) */
    @Volatile var backgroundAt = 0L
    const val GRACE_MS = 60_000L
}
