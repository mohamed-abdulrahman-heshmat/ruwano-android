package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        mode: Mode = Mode.Test,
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
    fun aMessageOfAnAppClosedForAWhileComesBackLater() {
        val hour = 3_600_000L
        assertEquals(hour, NotificationQuiet.setAsideMs(opensOtherwise = true, pausedLeftMs = hour, limitLeftMs = 0, holdLeftMs = 0))
        // The longest of what holds it: back only when the app really opens.
        assertEquals(5 * hour, NotificationQuiet.setAsideMs(true, pausedLeftMs = hour, limitLeftMs = 5 * hour, holdLeftMs = 2 * hour))
    }

    @Test
    fun aMessageOfAnAppClosedForGoodOrForDaysIsRemoved() {
        val hour = 3_600_000L
        assertNull(NotificationQuiet.setAsideMs(opensOtherwise = false, pausedLeftMs = hour, limitLeftMs = 0, holdLeftMs = 0))
        assertNull(NotificationQuiet.setAsideMs(true, pausedLeftMs = 7 * 24 * hour, limitLeftMs = 0, holdLeftMs = 0))
        assertNull(NotificationQuiet.setAsideMs(true, pausedLeftMs = 0, limitLeftMs = 0, holdLeftMs = 0))
    }
}
