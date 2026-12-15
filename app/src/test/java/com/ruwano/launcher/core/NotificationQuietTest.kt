package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationQuietTest {
    private val now = 1_700_000_000_000L
    private val app = AppInfo("Game", "com.game")
    private val on = AppPrefs(quietNotifications = true)

    private fun silence(
        prefs: AppPrefs,
        a: AppInfo? = app,
        call: Boolean = false,
        pkg: String = "com.game",
        mode: Mode = Mode.SelfLock,
        usedUp: Boolean = false,
    ) = NotificationQuiet.silence(pkg, call, "com.ruwano.launcher", a, prefs, mode, true, now, usedUp)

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
    fun callsUnknownAndRuwanoAreNeverQuiet() {
        val hidden = on.copy(hidden = setOf("com.game", "com.dialer"))
        assertFalse(silence(hidden, call = true))
        assertFalse(silence(hidden, a = null))
        assertFalse(silence(hidden, pkg = "com.ruwano.launcher"))
    }

    @Test
    fun aHiddenPhoneAppIsQuietButItsCallsAreNot() {
        val hidden = on.copy(hidden = setOf("com.dialer"))
        val phone = AppInfo("Phone", "com.dialer", essential = true)
        assertTrue(silence(hidden, a = phone, pkg = "com.dialer"))
        assertFalse(silence(hidden, a = phone, pkg = "com.dialer", call = true))
    }

    @Test
    fun usedUpTimeAndABreakAreQuiet() {
        assertTrue(silence(on, usedUp = true))
        val away = on.startStepAway(15, now - 1_000)
        assertTrue(silence(away))
        // Phone's own notifications are quiet in a break too, like bedtime; a call itself is never quieted.
        assertTrue(silence(away, a = AppInfo("Phone", "com.dialer", essential = true), pkg = "com.dialer"))
    }

    @Test
    fun guardianQuietsAppsNotApproved() {
        assertTrue(silence(on, mode = Mode.Guardian))
        assertFalse(silence(on.copy(allowed = setOf("com.game")), mode = Mode.Guardian))
    }

    @Test
    fun anUnlistedUserAppIsQuietWhenTheWatcherClosesIt() {
        fun q(prefs: AppPrefs, mode: Mode, unlisted: Boolean = true, bedtime: Boolean = false) =
            NotificationQuiet.silence("com.vault", false, "com.ruwano.launcher", null, prefs, mode, true, now, bedtimeNow = bedtime, unlistedUserApp = unlisted)
        assertTrue(q(on, Mode.Guardian))
        assertTrue(q(on.startStepAway(15, now), Mode.SelfLock))
        assertTrue(q(on, Mode.SelfLock, bedtime = true))
        assertFalse(q(on, Mode.SelfLock))
        // A system part with no icon is never quieted for that reason.
        assertFalse(q(on, Mode.Guardian, unlisted = false))
    }
}
