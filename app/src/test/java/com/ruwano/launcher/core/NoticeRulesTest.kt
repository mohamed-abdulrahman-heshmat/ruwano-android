package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeRulesTest {
    private val all = NoticeAccess(app = true, reminders = true, alerts = true, protectionNotice = true)
    private val none = all.copy(app = false)

    @Test fun aSwitchIsOnOnlyWhenEverythingLetsTheNoticeThrough() {
        assertTrue(NoticeRules.alertsOn(true, all))
        assertFalse(NoticeRules.alertsOn(false, all))
        assertFalse(NoticeRules.alertsOn(true, none))
        assertFalse(NoticeRules.alertsOn(true, all.copy(alerts = false)))
        assertTrue(NoticeRules.remindersOn(true, all))
        assertFalse(NoticeRules.remindersOn(false, all))
        assertFalse(NoticeRules.remindersOn(true, none))
        assertFalse(NoticeRules.remindersOn(true, all.copy(reminders = false)))
    }

    @Test fun oneKindOffInAndroidDoesNotTouchTheOther() {
        assertTrue(NoticeRules.remindersOn(true, all.copy(alerts = false)))
        assertTrue(NoticeRules.alertsOn(true, all.copy(reminders = false)))
    }

    @Test fun theProtectionNoticeFollowsAndroidOnly() {
        assertTrue(NoticeRules.noticeShows(all))
        assertFalse(NoticeRules.noticeShows(none))
        assertFalse(NoticeRules.noticeShows(all.copy(protectionNotice = false)))
    }

    @Test fun turningTheAlertsOffAsksFirstAndTheRemindersDoNot() {
        assertEquals(NoticeTap.AskFirst, NoticeRules.tap(turnOn = false, access = all, channel = true, guards = true))
        assertEquals(NoticeTap.Save, NoticeRules.tap(turnOn = false, access = all, channel = true, guards = false))
    }

    @Test fun turningOnAKindThatIsOffInAndroidOpensItsPage() {
        assertEquals(NoticeTap.Save, NoticeRules.tap(turnOn = true, access = all, channel = true, guards = true))
        assertEquals(NoticeTap.SaveAndOpenAndroid, NoticeRules.tap(turnOn = true, access = all, channel = false, guards = true))
    }

    @Test fun nothingChangesWhileEverythingIsOffInAndroid() {
        for (on in listOf(true, false)) assertEquals(NoticeTap.Nothing, NoticeRules.tap(on, none, channel = true, guards = true))
    }

    @Test fun theLogGetsOneLineEachTimeTheAlertsAreTurnedOffInAndroid() {
        assertTrue(NoticeRules.turnedOffInAndroid(before = true, access = none))
        assertTrue(NoticeRules.turnedOffInAndroid(before = true, access = all.copy(alerts = false)))
        assertFalse(NoticeRules.turnedOffInAndroid(before = true, access = all))
        // Still off, and never allowed at all (Android 13 and newer before its question).
        assertFalse(NoticeRules.turnedOffInAndroid(before = false, access = none))
        assertFalse(NoticeRules.turnedOffInAndroid(before = null, access = none))
        // Only the alerts matter to the guardian here.
        assertFalse(NoticeRules.turnedOffInAndroid(before = true, access = all.copy(reminders = false, protectionNotice = false)))
    }
}
