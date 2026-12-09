// Hallow NAS for Android - what the phone keeps (in its own private preferences, excluded from backups): the agent's addresses, this
// phone's device id (the private key itself stays in the Android Keystore), the notification switches, the last status (shown after
// unlocking, until a fresh one comes) and the plain facts Hallow Hub's status line is made from.
package com.hallow.nas.core

/** a tiny key-value store (SharedPreferences in the app, a map in tests) */
interface Kv {
    fun str(k: String): String?
    fun long(k: String): Long?
    fun put(k: String, v: Any?)
    fun clear()
}

class MemoryKv : Kv {
    val m = HashMap<String, Any?>()
    override fun str(k: String) = m[k] as? String
    override fun long(k: String) = m[k] as? Long
    override fun put(k: String, v: Any?) { if (v == null) m.remove(k) else m[k] = v }
    override fun clear() = m.clear()
}

class Settings(private val kv: Kv) {
    var home: String? get() = kv.str("home"); set(v) = kv.put("home", v)
    var tunnel: String? get() = kv.str("tunnel"); set(v) = kv.put("tunnel", v)
    /** the address that answered last (tried first) */
    var preferred: String? get() = kv.str("preferred"); set(v) = kv.put("preferred", v)
    var deviceId: String? get() = kv.str("deviceId"); set(v) = kv.put("deviceId", v)
    var deviceName: String? get() = kv.str("deviceName"); set(v) = kv.put("deviceName", v)
    /** the Android Keystore alias of this pairing's device key */
    var keyAlias: String? get() = kv.str("keyAlias"); set(v) = kv.put("keyAlias", v)
    var pairedAt: Long? get() = kv.long("pairedAt"); set(v) = kv.put("pairedAt", v)

    var notify: Boolean get() = kv.str("notify") != "off"; set(v) = kv.put("notify", if (v) null else "off")
    /** "an image update is available" and other info alerts as notifications too (off by default) */
    var notifyInfo: Boolean get() = kv.str("notifyInfo") == "on"; set(v) = kv.put("notifyInfo", if (v) "on" else null)

    /** the last /api/status, as the agent sent it (shown after unlocking until a fresh one comes) */
    var statusJson: String? get() = kv.str("status"); set(v) = kv.put("status", v)
    /** when the agent last answered / when the phone last tried */
    var lastOk: Long? get() = kv.long("lastOk"); set(v) = kv.put("lastOk", v)
    var lastTry: Long? get() = kv.long("lastTry"); set(v) = kv.put("lastTry", v)
    /** the last try's problem: null (it answered), "unreachable", "unpaired" */
    var problem: String? get() = kv.str("problem"); set(v) = kv.put("problem", v)
    /** how many alerts need you (not info), from the last status - Hallow Hub's line */
    var alertCount: Long get() = kv.long("alertCount") ?: 0; set(v) = kv.put("alertCount", v)
    /** alert id -> since, for the alerts already notified (AlertBook) */
    var notifiedJson: String? get() = kv.str("notified"); set(v) = kv.put("notified", v)
    /** the long-poll's position */
    var eventsSince: String? get() = kv.str("eventsSince"); set(v) = kv.put("eventsSince", v)

    // 1.1
    /** alerts that need you and nobody has acknowledged or muted (-1: an agent 1.0, which doesn't say) - Hallow Hub's "1 new alert" */
    var newAlerts: Long get() = kv.long("newAlerts") ?: -1; set(v) = kv.put("newAlerts", v)
    /** the soonest a volume would be full at its growth (agent 1.1) - Hallow Hub's "Full around 12 Mar" */
    var fullSoonAt: Long? get() = kv.long("fullSoonAt"); set(v) = kv.put("fullSoonAt", v)
    /** reaching the agent: failed check-ins in a row, the open outage and the local history (Reachability) */
    var reachJson: String? get() = kv.str("reach"); set(v) = kv.put("reach", v)
    var reach: Reach get() = Reach.parse(reachJson); set(v) { reachJson = v.toJson() }

    val paired: Boolean get() = deviceId != null && addresses().isNotEmpty()

    /** the addresses to try: the one that answered last first, then home, then tunnel */
    fun addresses(): List<String> {
        val all = listOfNotNull(home, tunnel).filter { it.isNotEmpty() }
        val p = preferred
        return if (p != null && p in all) listOf(p) + all.filter { it != p } else all
    }

    var notified: Map<String, Long>
        get() = try { Json.obj(notifiedJson ?: "{}").mapNotNull { (k, v) -> (v as? Number)?.let { k to it.toLong() } }.toMap() } catch (e: Exception) { emptyMap() }
        set(v) { notifiedJson = Json.write(v) }

    fun status(): Status? = statusJson?.let { t -> parsedStatus?.takeIf { it.first == t }?.second ?: (try { Status.parse(t) } catch (e: Exception) { null }).also { parsedStatus = t to it } }
    // 1.3: the saved status is parsed once and kept until it changes (the app read it again on every change it heard about)
    @Volatile private var parsedStatus: Pair<String, Status?>? = null

    /** a fresh status from the agent */
    fun answered(text: String, s: Status, now: Long) {
        statusJson = text; lastOk = now; lastTry = now; problem = null; alertCount = s.attention.size.toLong()
        newAlerts = if (s.can("alerts-centre")) s.attention.count { !it.ack && !it.muted }.toLong() else -1
        fullSoonAt = s.volumes.mapNotNull { it.fullAt }.minOrNull()
    }
    fun failed(problem: String, now: Long) { lastTry = now; this.problem = problem }

    /** a new pairing: its device id and key alias, the addresses as normalized, and a fresh start for everything learned before */
    fun savePairing(p: Paired, alias: String, home: String?, tunnel: String?, name: String, now: Long) {
        this.home = home; this.tunnel = tunnel; preferred = p.base
        deviceId = p.deviceId; keyAlias = alias; deviceName = name; pairedAt = now
        statusJson = null; lastOk = null; lastTry = null; problem = null; alertCount = 0; notifiedJson = null; eventsSince = null
        newAlerts = -1; fullSoonAt = null; reachJson = null
    }

    /** forget: everything this phone knows about the NAS (the caller deletes the Keystore key too) */
    fun forget() = kv.clear()
}
