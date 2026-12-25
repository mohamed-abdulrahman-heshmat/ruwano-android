package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationQuietTest {
    private val now = 1_700_000_000_000L
    private val app = AppInfo("Game", "com.game")
    private val on = AppPrefs()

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
    fun openAppsAreLeftAlone() {
        assertFalse(silence(on))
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

    private val off = AppPrefs(otherNotices = false)

    private fun turnedOff(notice: NoticeTraits, prefs: AppPrefs = off, pkg: String = "com.game", isApp: Boolean = true) =
        NotificationQuiet.turnedOff(pkg, "com.ruwano.launcher", prefs, notice, isApp)

    @Test
    fun withTheSwitchOffEveryOtherAppIsSilent() {
        assertTrue(turnedOff(NoticeTraits("msg")))
        assertTrue(turnedOff(NoticeTraits(null), pkg = "com.other"))
        assertFalse(turnedOff(NoticeTraits("msg"), pkg = "com.ruwano.launcher"))
        // Android's own warnings are not another app's.
        assertFalse(turnedOff(NoticeTraits("sys"), pkg = "android", isApp = false))
        // On, which is the default: nothing is removed for it.
        assertFalse(turnedOff(NoticeTraits("msg"), prefs = on))
    }

    @Test
    fun callsAlarmsAndWhatRunsNowStayFromAChosenApp() {
        // Android's own values of these kinds.
        assertEquals("call", android.app.Notification.CATEGORY_CALL)
        assertEquals("missed_call", android.app.Notification.CATEGORY_MISSED_CALL)
        assertEquals("alarm", android.app.Notification.CATEGORY_ALARM)
        for (kind in listOf("call", "missed_call", "alarm")) assertFalse(kind, turnedOff(NoticeTraits(kind)))
        assertFalse(turnedOff(NoticeTraits("msg", fullScreen = true)))
        assertFalse(turnedOff(NoticeTraits("transport", ongoing = true)))
    }

    @Test
    fun aMissedCallIsNeverRemovedForGood() {
        assertFalse(NotificationQuiet.removedForGood(android.app.Notification.CATEGORY_MISSED_CALL))
        assertTrue(NotificationQuiet.removedForGood("msg"))
        assertTrue(NotificationQuiet.removedForGood(null))
    }

    @Test
    fun aGroupsSummaryStaysWithWhatStaysInIt() {
        assertTrue(NotificationQuiet.summaryGoes(emptyList()))
        assertTrue(NotificationQuiet.summaryGoes(listOf(NoticeTraits("msg"), NoticeTraits(null))))
        assertFalse(NotificationQuiet.summaryGoes(listOf(NoticeTraits("msg"), NoticeTraits("missed_call"))))
    }

    @Test
    fun theSwitchIsSavedAndOnForSomeoneWhoUpdates() {
        assertFalse(AppPrefsCodec.decode(AppPrefsCodec.encode(off)).otherNotices)
        // Ticks and Quiet notifications saved before are dropped, and the switch starts on.
        assertTrue(AppPrefsCodec.decode("quiet=true\nsilent=com.game").otherNotices)
        // Ending protection does not undo it: it is not a lock.
        assertFalse(off.clearRestrictions().otherNotices)
    }
}
