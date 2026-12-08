// 1.2 tests: where the "update ready" popup may show, and that 1.1's settings screen state still works with the new switch defaulting on.
package com.hallow.nas.ui

import com.hallow.hubupdate.HubUpdateState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Update12Test {
    @Test fun onlyOnTheUnlockedMainTabs() {
        for (t in listOf("overview", "containers", "alerts", "backups")) assertTrue(t, HubPopup.allowed(true, true, "MAIN", t, false))
        assertFalse(HubPopup.allowed(false, true, "MAIN", "overview", false))      // locked
        assertFalse(HubPopup.allowed(true, false, "MAIN", "overview", false))      // not paired
        assertFalse(HubPopup.allowed(true, true, "MAIN", "settings", false))
        assertFalse(HubPopup.allowed(true, true, "MAIN", "overview", true))        // a question or a choice sheet is open
        for (s in listOf("LOCK", "PAIR", "DETAIL", "GRAPHS", "STORAGE", "LOGS")) assertFalse(s, HubPopup.allowed(true, true, s, "overview", false))
    }

    @Test fun oldSettingsLoad() {
        // a 1.1 SettingsView (no new field) shows the switch on; 1.1 had no popup state at all - on, nothing snoozed
        val v = SettingsView("http://192.168.1.20:8095", "", "home", "Pixel 9", 1L, true, false, false, "1.1", 2L)
        assertTrue(v.updatePopup)
        assertTrue(HubUpdateState.parse(null).notify)
    }
}
