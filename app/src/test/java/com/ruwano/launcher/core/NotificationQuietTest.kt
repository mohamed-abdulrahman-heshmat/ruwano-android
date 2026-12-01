package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationQuietTest {
    private val now = 1_700_000_000_000L
    private val app = AppInfo("Game", "com.game")
    private val on = AppPrefs(quietNotifications = true)

    private fun silence(prefs: AppPrefs, a: AppInfo? = app, call: Boolean = false, pkg: String = "com.game", mode: Mode = Mode.SelfLock) =
        NotificationQuiet.silence(pkg, call, "com.ruwano.launcher", a, prefs, mode, true, now)

    @Test
    fun hiddenAndPausedAppsAreQuiet() {
        assertTrue(silence(on.copy(hidden = setOf("com.game"))))
        assertTrue(silence(on.copy(pausedUntil = mapOf("com.game" to now + 60_000))))
    }

    @Test
    fun openAppsAndSwitchOffAreLeftAlone() {
        assertFalse(silence(on))
        assertFalse(silence(AppPrefs(hidden = setOf("com.game"))))
    }

    @Test
    fun callsEssentialsUnknownAndRuwanoAreNeverQuiet() {
        val hidden = on.copy(hidden = setOf("com.game", "com.dialer"))
        assertFalse(silence(hidden, call = true))
        assertFalse(silence(hidden, a = AppInfo("Phone", "com.dialer", essential = true), pkg = "com.dialer"))
        assertFalse(silence(hidden, a = null))
        assertFalse(silence(hidden, pkg = "com.ruwano.launcher"))
    }

    @Test
    fun guardianQuietsAppsNotApproved() {
        assertTrue(silence(on, mode = Mode.Guardian))
        assertFalse(silence(on.copy(allowed = setOf("com.game")), mode = Mode.Guardian))
    }
}
