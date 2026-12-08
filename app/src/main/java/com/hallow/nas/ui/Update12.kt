// Hallow NAS for Android 1.2 - the "update ready" popup from Hallow Hub (the shared com/hallow/hubupdate/HubUpdate.kt): its colours from
// the app's palette, and where it may show - only on the unlocked main tabs (not Settings), never over the lock screen, pairing, a
// container, Graphs, Storage, the live log, a question or a choice sheet.
package com.hallow.nas.ui

import com.hallow.hubupdate.HubUpdateLook

fun hubLook(p: Palette) = HubUpdateLook(p.panel, p.panelHi, p.text, p.muted, p.accent, p.onAccent, p.warn)

object HubPopup {
    /** [screen] = MainActivity's screen name (LOCK, PAIR, MAIN, DETAIL, GRAPHS, STORAGE, LOGS) */
    fun allowed(unlocked: Boolean, paired: Boolean, screen: String, tab: String, dialog: Boolean): Boolean =
        unlocked && paired && screen == "MAIN" && tab != "settings" && !dialog
}
