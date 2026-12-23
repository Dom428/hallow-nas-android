// Hallow NAS for Android - the one activity: locked until you unlock with your fingerprint, face or the phone's screen lock (nothing is
// shown before that, FLAG_SECURE keeps it out of screenshots and the recent-apps preview), then pairing or the five tabs and a container's
// details. While it's open and unlocked a long-poll on /api/events brings new alerts at once.
// 1.1 (agent 1.1): Graphs, Storage (trends and the warning threshold), the alerts centre (acknowledge, mute) and a container's live log
// (polled every 4 s only while that screen is shown and the app is in front) - MainActivity11.kt.
// 1.2: the "update ready" popup from Hallow Hub (com/hallow/hubupdate/HubUpdate.kt), only on the unlocked main tabs - ui/Update12.kt.
// 1.5: the Containers tab's search and filters, only the actions your NAS will take, the alerts centre's 7 / 30 days, and Forget this NAS also
// removes this phone from your NAS - core/Containers15.kt.
package com.hallow.nas

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hallow.nas.core.Actions
import com.hallow.nas.core.Forget
import com.hallow.nas.core.Unpair
import com.hallow.nas.core.removeSelf
import com.hallow.nas.core.Address
import com.hallow.nas.core.NotPaired
import com.hallow.nas.core.Pairing
import com.hallow.nas.core.Refused
import com.hallow.nas.core.Status
import com.hallow.nas.ui.Ask
import com.hallow.nas.ui.AlertsCentreScreen
import com.hallow.nas.ui.CentreView
import com.hallow.nas.ui.Choice
import com.hallow.nas.ui.ChoiceSheet
import com.hallow.nas.ui.GraphsView
import com.hallow.nas.ui.LogView
import com.hallow.nas.ui.StorageView
import com.hallow.nas.ui.AlertsScreen
import com.hallow.nas.ui.BackupsScreen
import com.hallow.nas.ui.ContainerScreen
import com.hallow.nas.ui.ContainersScreen
import com.hallow.nas.ui.Detail
import com.hallow.nas.ui.FindView
import com.hallow.nas.ui.HallowTheme
import com.hallow.nas.ui.LockScreen
import com.hallow.nas.ui.Main
import com.hallow.nas.ui.OverviewScreen
import com.hallow.nas.ui.PairForm
import com.hallow.nas.ui.PairScreen
import com.hallow.nas.ui.Root
import com.hallow.nas.ui.SettingsScreen
import com.hallow.nas.ui.SettingsView
import com.hallow.nas.ui.Shell
import com.hallow.nas.ui.HubPopup
import com.hallow.nas.ui.P
import com.hallow.nas.ui.hubLook
import com.hallow.hubupdate.HubUpdatePrompt
import com.hallow.hubupdate.HubUpdates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import kotlin.concurrent.thread

class MainActivity : FragmentActivity() {
    internal enum class Screen { LOCK, PAIR, MAIN, DETAIL, GRAPHS, STORAGE, LOGS }

    internal val settings by lazy { Stores.settings(this) }
    internal var screen by mutableStateOf(Screen.LOCK)
    internal var tab by mutableStateOf("overview")
    internal var status by mutableStateOf<Status?>(null)
    internal var link by mutableStateOf("trying")
    private var tick by mutableStateOf(0)
    private var pair by mutableStateOf(PairForm())
    internal var detail by mutableStateOf<Detail?>(null)
    internal var ask by mutableStateOf<Ask?>(null)
    internal var toast by mutableStateOf<String?>(null)
    // 1.1
    internal var graphs by mutableStateOf(GraphsView())
    internal var storage by mutableStateOf(StorageView())
    internal var centre by mutableStateOf(CentreView())
    internal var logs by mutableStateOf<LogView?>(null)
    internal var choice by mutableStateOf<Choice?>(null)
    // 1.5: the Containers tab's search and filter (kept while the app is open)
    internal var find by mutableStateOf(FindView())
    private var forgetting = false
    internal var centreAt = 0L
    @Volatile internal var logsDue = 0L
    private var lockError by mutableStateOf<String?>(null)
    private var home by mutableStateOf("")
    private var tunnel by mutableStateOf("")
    private var addrError by mutableStateOf<String?>(null)

    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        intent?.getStringExtra("tab")?.let { tab = it }
        Nas.onChange = { runOnUiThread { fromSettings() } }
        setContent { HallowTheme(isSystemInDarkTheme()) { Root {
            Ui()
            HubUpdatePrompt("Hallow NAS", hubLook(P), HubPopup.allowed(Session.unlocked, settings.paired, screen.name, tab, ask != null || choice != null))   // 1.2
        } } }
        lifecycleScope.launchWhenStartedCompat()
        lifecycleScope.launchLogTail(this)
        thread { HubUpdates.enabled(applicationContext) }   // 1.2: the Settings switch's value
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra("tab")?.let { tab = it; if (screen != Screen.LOCK && screen != Screen.PAIR) { screen = Screen.MAIN; logs = null; choice = null }; if (it == "alerts") loadCentre() }
    }

    override fun onStart() {
        super.onStart()
        if (!Session.unlocked) { screen = Screen.LOCK; detail = null; ask = null; logs = null; choice = null; unlock() }
        else if (screen == Screen.LOCK) afterUnlock()
    }

    override fun onDestroy() { if (Nas.onChange != null) Nas.onChange = null; super.onDestroy() }

    // ------------------------------------------------------------------ the screens
    @androidx.compose.runtime.Composable
    private fun Ui() {
        @Suppress("UNUSED_EXPRESSION") tick
        val now = System.currentTimeMillis()
        when (screen) {
            Screen.LOCK -> LockScreen(canAuth(), lockError, onUnlock = { unlock() }, onSettings = { startActivity(Intent(AndroidSettings.ACTION_SECURITY_SETTINGS)) })
            Screen.PAIR -> {
                val again = settings.paired
                if (again) BackHandler { screen = Screen.MAIN }
                PairScreen(pair, { pair = it }, { doPair() }, onCancel = if (again) ({ screen = Screen.MAIN }) else null)
            }
            Screen.GRAPHS, Screen.STORAGE, Screen.LOGS -> Ui11(Main(status, link, settings.lastOk, now, serverLabel()), now)
            Screen.MAIN, Screen.DETAIL -> {
                val m = Main(status, link, settings.lastOk, now, serverLabel())
                val d = detail
                if (screen == Screen.DETAIL && d != null) {
                    BackHandler { screen = Screen.MAIN; detail = null }
                    Shell(tab, m.server, link, { }, toast, nav = false, title = d.name, onBack = { screen = Screen.MAIN; detail = null }, ask = ask, onAskDone = { ask = null }) {
                        ContainerScreen(d.copy(container = status?.containers?.firstOrNull { it.name == d.name } ?: d.container, readOnly = status?.actions == false), now, { askAction(d.name, it) }, { loadLogs(d.name) },
                            onLive = if (status?.can("logs-since") == true) ({ openLogs(d.name) }) else null)
                    }
                } else {
                    if (tab != "overview") BackHandler { tab = "overview" }
                    Shell(tab, m.server, link, { tab = it; if (it != "settings") addrError = null; if (it == "alerts") loadCentre() }, toast, badge = status?.attention?.size ?: 0, ask = ask, onAskDone = { ask = null },
                        overlay = choice?.let { c -> { ChoiceSheet(c) { choice = null } } }) {
                        when (tab) {
                            "containers" -> ContainersScreen(m, { openDetail(it) }, { refresh() }, find, { find = it })
                            "alerts" -> if (status?.can("alerts-centre") == true) AlertsCentreScreen(m, centre.copy(reach = settings.reach), settings.notify, !Notices.canPost(this),
                                    onRetry = { refresh(); loadCentre() }, onSettings = { allowNotifications() }, onAlert = { alertChoice(it) }, onAckAll = { askAckAll() }, onUnmute = { unmute(it.target) }, onDays = { centre = centre.copy(days = it); loadCentre() })
                                else AlertsScreen(m, settings.notify, !Notices.canPost(this), { refresh() }, { allowNotifications() }, old = status?.needsAgentUpdate == true, reach = settings.reach)
                            "backups" -> BackupsScreen(m) { refresh() }
                            "settings" -> SettingsScreen(SettingsView(home, tunnel, answered(), settings.deviceName ?: "", settings.pairedAt, settings.notify, settings.notifyInfo,
                                !Notices.canPost(this), BuildConfig.VERSION_NAME, now, addrError, updatePopup = HubUpdates.notifyOn),
                                onHome = { home = it; addrError = null }, onTunnel = { tunnel = it; addrError = null }, onSave = { saveAddresses() },
                                onNotify = { settings.notify = it; if (it) allowNotifications(); tick++ }, onNotifyInfo = { settings.notifyInfo = it; tick++ },
                                onAllow = { allowNotifications() }, onRepair = { startRepair() }, onForget = { askForget() },
                                onUpdatePopup = { HubUpdates.setEnabled(this, it) })
                            else -> OverviewScreen(m, { refresh() }, { startRepair() }, { tab = "alerts"; loadCentre() }, onStorage = { openStorage() }, onGraphs = { openGraphs() })
                        }
                    }
                }
            }
        }
    }

    internal fun serverLabel(): String = try { settings.addresses().firstOrNull()?.let { URI(it).host } ?: "" } catch (e: Exception) { "" }
    private fun answered(): String? = settings.preferred?.let { if (it == settings.home) "home" else if (it == settings.tunnel) "tunnel" else null }

    // ------------------------------------------------------------------ unlock
    private val authenticators get() = if (Build.VERSION.SDK_INT >= 30) BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        else BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private fun canAuth() = BiometricManager.from(this).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS

    private var authenticating = false
    private fun unlock() {
        if (!canAuth()) { tick++; return }
        if (authenticating) return
        authenticating = true; lockError = null
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { authenticating = false; Session.unlocked = true; afterUnlock() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                authenticating = false
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) lockError = errString.toString()
            }
        }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Hallow NAS").setSubtitle("Your NAS's details on this phone").setAllowedAuthenticators(authenticators).build())
    }

    private fun afterUnlock() {
        if (!settings.paired) { pair = PairForm(name = Build.MODEL ?: ""); screen = Screen.PAIR; return }
        fromSettings()
        home = settings.home ?: ""; tunnel = settings.tunnel ?: ""
        screen = Screen.MAIN
        if (Notices.canPost(this).not() && settings.notify && Build.VERSION.SDK_INT >= 33 && !askedOnce) { askedOnce = true; askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        refresh()
    }

    private fun fromSettings() {
        status = settings.status() ?: status
        link = when (settings.problem) { "unpaired" -> "unpaired"; "unreachable" -> "offline"; else -> if (settings.lastOk != null) "connected" else "trying" }
        tick++
        // the alerts centre follows the status while it's shown
        if (screen == Screen.MAIN && tab == "alerts" && System.currentTimeMillis() - centreAt > 20_000) loadCentre()
    }

    internal fun refresh() { if (link == "offline") link = "trying"; thread { Nas.refresh(applicationContext, quiet = true) } }

    // ------------------------------------------------------------------ the long-poll, while open and unlocked
    private fun androidx.lifecycle.LifecycleCoroutineScope.launchWhenStartedCompat() = launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastFull = 0L
            while (isActive) {
                if (!Session.unlocked || !settings.paired || screen == Screen.LOCK || screen == Screen.PAIR) { delay(2000); continue }
                val c = Nas.client(applicationContext) ?: run { delay(5000); null } ?: continue
                val wait = try {
                    val ev = withContext(Dispatchers.IO) { c.events(settings.eventsSince) }
                    settings.eventsSince = ev.last
                    if (ev.alerts.isNotEmpty()) { Nas.alerts(applicationContext, settings, ev.open ?: ev.alerts, full = ev.open != null, quiet = true); lastFull = 0L }
                    0L
                } catch (e: NotPaired) { withContext(Dispatchers.IO) { Nas.refresh(applicationContext, quiet = true) }; 60_000L }
                catch (e: Refused) { 120_000L }   // an agent without /api/events: the status every couple of minutes is enough
                catch (e: Exception) { 20_000L }
                if (System.currentTimeMillis() - lastFull > 60_000L) { withContext(Dispatchers.IO) { Nas.refresh(applicationContext, quiet = true) }; lastFull = System.currentTimeMillis() }
                if (wait > 0) delay(wait)
            }
        }
    }

    // ------------------------------------------------------------------ pairing
    private fun doPair() {
        val f = pair
        if (Pairing.code(f.code) == null) { pair = f.copy(error = "The code is 8 digits - it's shown in Hallow NAS on your PC"); return }
        val (bases, err) = Pairing.addresses(f.home, f.tunnel)
        if (err != null) { pair = f.copy(error = err); return }
        pair = f.copy(busy = true, error = null)
        thread {
            val key = try { KeystoreSigner.create() } catch (e: Exception) { runOnUiThread { pair = pair.copy(busy = false, error = "This phone couldn't make a key in its secure hardware") }; return@thread }
            try {
                val p = Pairing.pair(bases, f.code, f.name, key)
                val old = settings.keyAlias
                val now = System.currentTimeMillis()
                settings.savePairing(p, key.alias, f.home.trim().takeIf { it.isNotEmpty() }?.let { Address.normalize(it) }, f.tunnel.trim().takeIf { it.isNotEmpty() }?.let { Address.normalize(it) },
                    f.name.trim().ifEmpty { "Android phone" }, now)
                if (old != null && old != key.alias) KeystoreSigner.delete(old)
                Work.schedule(applicationContext)
                runOnUiThread { pair = PairForm(); status = null; link = "trying"; tab = "overview"; afterUnlock(); show("Paired with your NAS") }
            } catch (e: Exception) {
                KeystoreSigner.delete(key.alias)
                runOnUiThread { pair = pair.copy(busy = false, error = e.message ?: "Pairing didn't work") }
            }
        }
    }

    private fun startRepair() {
        pair = PairForm(home = settings.home?.let { stripScheme(it) } ?: "", tunnel = settings.tunnel?.let { stripScheme(it) } ?: "", name = settings.deviceName ?: Build.MODEL ?: "", again = true)
        screen = Screen.PAIR
    }
    private fun stripScheme(u: String) = u.removePrefix("https://").removePrefix("http://")

    private fun askForget() {
        ask = Ask(Forget.QUESTION, Forget.DETAIL, "Forget", danger = true) {
            if (!forgetting) {
                forgetting = true; toast = "Removing this phone from your NAS..."
                // 1.5: first ask your NAS to remove this phone (signed with its own key, so before the key is deleted); forgotten here either way
                thread {
                    val id = settings.deviceId
                    val r = try { id?.let { Nas.client(applicationContext)?.removeSelf(it) } ?: Unpair.NOT_REACHED } catch (e: Exception) { Unpair.NOT_REACHED }
                    runOnUiThread {
                        forgetting = false; toast = null
                        Work.cancel(applicationContext); Notices.clear(applicationContext)
                        KeystoreSigner.deleteAll(); settings.forget()
                        status = null; detail = null; find = FindView()
                        pair = PairForm(name = Build.MODEL ?: "", note = Forget.words(r), noteOk = r == Unpair.REMOVED || r == Unpair.ALREADY_GONE); screen = Screen.PAIR
                    }
                }
            }
        }
    }

    private fun saveAddresses() {
        val (_, err) = Pairing.addresses(home, tunnel)
        if (err != null) { addrError = err; return }
        settings.home = home.trim().takeIf { it.isNotEmpty() }?.let { Address.normalize(it) }
        settings.tunnel = tunnel.trim().takeIf { it.isNotEmpty() }?.let { Address.normalize(it) }
        home = settings.home ?: ""; tunnel = settings.tunnel ?: ""
        addrError = null; show("Saved"); refresh()
    }

    // ------------------------------------------------------------------ containers
    private fun openDetail(name: String) {
        detail = Detail(name, status?.containers?.firstOrNull { it.name == name }, null)
        screen = Screen.DETAIL
    }

    private fun loadLogs(name: String) {
        detail = detail?.copy(logsBusy = true)
        thread {
            val text = try { Nas.client(applicationContext)?.logs(name) ?: "" } catch (e: Refused) { "(" + (e.message ?: "Your NAS said no") + ")" } catch (e: Exception) { "(Can't reach your NAS)" }
            runOnUiThread { if (detail?.name == name) detail = detail?.copy(logs = text, logsBusy = false) }
        }
    }

    internal fun askAction(name: String, action: String) {
        ask = Ask(Actions.question(action, name), Actions.detail(action), Actions.label(action), danger = action == "stop" || action == "rollback") { runAction(name, action) }
    }

    private fun runAction(name: String, action: String) {
        detail = detail?.copy(busy = action, message = null, refused = false)
        thread {
            val (msg, refused) = actionResult(name, action)
            runOnUiThread { if (detail?.name == name) detail = detail?.copy(busy = null, message = msg, refused = refused) }
            Nas.refresh(applicationContext, quiet = true)
        }
    }

    /** runs a container action (on a worker thread) -> the words to show and whether it was refused */
    internal fun actionResult(name: String, action: String): Pair<String, Boolean> = try {
        val r = Nas.client(applicationContext)?.action(name, action) ?: throw java.io.IOException("Not paired")
        val said = (r["message"] as? String)?.takeIf { it.isNotBlank() }
        when (action) {
            "check-update" -> (said ?: when (r["updateAvailable"]) { true -> "An update is available"; false -> "Up to date"; else -> "Checked" }) to false
            else -> (said ?: when (action) { "restart" -> "Restarted"; "stop" -> "Stopped"; "start" -> "Started"; "update" -> "Updated - the old image is kept for a roll back"; "rollback" -> "Rolled back"; else -> "Done" }) to false
        }
    } catch (e: Refused) { (e.message ?: "Your NAS said no") to true }
    catch (e: NotPaired) { "Your NAS doesn't know this phone any more - pair it again" to true }
    catch (e: Exception) { "Can't reach your NAS - nothing was changed" to true }

    // ------------------------------------------------------------------ small things
    internal fun allowNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            && shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS).not() && !askedOnce) { askedOnce = true; askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS); return }
        startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName))
    }
    private var askedOnce = false

    internal fun show(text: String) {
        toast = text
        window.decorView.postDelayed({ if (toast == text) toast = null }, 2500)
    }
}
