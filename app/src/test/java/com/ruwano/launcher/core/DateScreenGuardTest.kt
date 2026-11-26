package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Android's date and time screen: closed in Guardian mode, open in Self-lock (the guarded clock covers it). */
class DateScreenGuardTest {
    private val pkg = "com.android.settings"

    @Test fun guardianClosesIt() {
        for (c in listOf("com.android.settings.Settings\$DateTimeSettingsActivity", "com.android.settings.datetime.DateTimeSettings")) {
            assertTrue(c, SettingsGuard.shouldBlock(pkg, c, guardian = true))
        }
    }

    @Test fun selfLockLeavesItOpen() {
        assertFalse(SettingsGuard.shouldBlock(pkg, "com.android.settings.datetime.DateTimeSettings", guardian = false))
    }
}
