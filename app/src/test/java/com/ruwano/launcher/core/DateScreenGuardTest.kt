package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Test

/** Android's date and time screen stays open in both modes: waits, pauses and limits run on the guarded clock, and a guardian must be able to fix the time zone. */
class DateScreenGuardTest {
    private val pkg = "com.android.settings"

    @Test fun guardianLeavesItOpen() {
        for (c in listOf("com.android.settings.Settings\$DateTimeSettingsActivity", "com.android.settings.datetime.DateTimeSettings")) {
            assertFalse(c, SettingsGuard.shouldBlock(pkg, c, guardian = true))
        }
    }

    @Test fun selfLockLeavesItOpen() {
        assertFalse(SettingsGuard.shouldBlock(pkg, "com.android.settings.datetime.DateTimeSettings", guardian = false))
    }
}
