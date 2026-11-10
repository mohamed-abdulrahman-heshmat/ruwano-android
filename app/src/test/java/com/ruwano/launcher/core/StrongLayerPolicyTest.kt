package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StrongLayerPolicyTest {
    private val apps = mapOf(
        "game" to AppInfo("Game", "game"),
        "school" to AppInfo("School", "school"),
        "phone" to AppInfo("Phone", "phone", essential = true),
    )
    private val own = "com.ruwano.launcher"

    private fun check(pkg: String?, prefs: AppPrefs, mode: Mode, gate: Boolean = true, now: Long = 0) =
        ForegroundPolicy.check(pkg, own, apps, prefs, mode, gate, now)

    @Test fun ignoresOwnSystemAndUnknownPackages() {
        assertEquals(ForegroundVerdict.Ignore, check(own, AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.Ignore, check("com.android.systemui", AppPrefs(), Mode.Guardian))
        assertEquals(ForegroundVerdict.Ignore, check(null, AppPrefs(), Mode.Guardian))
    }

    @Test fun accessibilityAppGateIgnoresNonLaunchableSystemPackages() {
        assertFalse(AccessibilityAppPolicy.shouldBlock("com.android.systemui", own, apps, AppPrefs(), Mode.Guardian, true, 0))
        assertFalse(AccessibilityAppPolicy.shouldBlock("com.google.android.inputmethod.latin", own, apps, AppPrefs(), Mode.Guardian, true, 0))
        assertTrue(AccessibilityAppPolicy.shouldBlock("game", own, apps, AppPrefs(), Mode.Guardian, true, 0))
    }

    @Test fun guardianCoversUnapprovedAppsAndClosedGate() {
        assertEquals(ForegroundVerdict.NotAvailable, check("game", AppPrefs(), Mode.Guardian))
        val approved = AppPrefs().setAllowed("school", true)
        assertEquals(ForegroundVerdict.Ignore, check("school", approved, Mode.Guardian))
        assertEquals(ForegroundVerdict.NotAvailable, check("school", approved, Mode.Guardian, gate = false))
    }

    @Test fun essentialsAreNeverCovered() {
        assertEquals(ForegroundVerdict.Ignore, check("phone", AppPrefs(), Mode.Guardian, gate = false))
        assertEquals(ForegroundVerdict.Ignore, check("phone", AppPrefs().pause("phone", 1_000, 0), Mode.SelfLock, now = 5))
    }

    @Test fun pausedAppsAreCoveredInBothModes() {
        val prefs = AppPrefs().setAllowed("game", true).pause("game", 10_000, 0)
        assertEquals(ForegroundVerdict.Paused, check("game", prefs, Mode.Guardian, now = 5))
        assertEquals(ForegroundVerdict.Paused, check("game", prefs, Mode.SelfLock, now = 5))
        assertEquals(ForegroundVerdict.Ignore, check("game", prefs, Mode.SelfLock, now = 20_000))
    }

    @Test fun hiddenAppsAreCoveredInBothModes() {
        assertEquals(ForegroundVerdict.NotAvailable, check("game", AppPrefs().hide("game"), Mode.SelfLock))
    }

    @Test fun settingsGuardBlocksPermissionScreensByClassName() {
        val s = "com.android.settings"
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.DeviceAdminSettings", true, false))
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.accessibility.AccessibilitySettings", true, false))
        assertTrue(SettingsGuard.shouldBlock("com.samsung.android.settings", "x.vpn2.VpnSettings", true, false))
        assertTrue(SettingsGuard.shouldBlock(s, "com.android.settings.Settings\$PrivateDnsSettingsActivity", true, false))
    }

    @Test fun settingsGuardNeverTouchesUninstallOrOtherApps() {
        assertFalse(SettingsGuard.shouldBlock("com.google.android.packageinstaller", "UninstallerActivity", true, false))
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.applications.InstalledAppDetails", true, false))
        assertFalse(SettingsGuard.shouldBlock("com.android.settings", "com.android.settings.DeviceAdminAdd", true, false))
        assertFalse(SettingsGuard.shouldBlock("com.some.app", "com.some.app.VpnSettings", true, false))
    }

    @Test fun settingsGuardStandsDownDuringRemovalOrWhenOff() {
        val s = "com.android.settings"
        val c = "com.android.settings.DeviceAdminSettings"
        assertFalse(SettingsGuard.shouldBlock(s, c, protectionOn = true, removalRunning = true))
        assertFalse(SettingsGuard.shouldBlock(s, c, protectionOn = false, removalRunning = false))
        assertFalse(SettingsGuard.shouldBlock(null, c, true, false))
        assertFalse(SettingsGuard.shouldBlock(s, null, true, false))
    }
}
