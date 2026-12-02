// Hallow NAS for Android - set up once per start: the "NAS alerts" channel, the 30-minute check when paired, and locking again when the
// app has been in the background for a minute.
package com.hallow.nas

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

class NasApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notices.channels(this)
        if (Stores.settings(this).paired) try { Work.schedule(this) } catch (_: Exception) { }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { Session.backgroundAt = System.currentTimeMillis() }
            override fun onStart(owner: LifecycleOwner) {
                if (Session.unlocked && Session.backgroundAt > 0 && System.currentTimeMillis() - Session.backgroundAt > Session.GRACE_MS) Session.unlocked = false
            }
        })
    }
}
