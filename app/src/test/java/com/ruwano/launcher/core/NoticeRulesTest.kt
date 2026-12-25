package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeRulesTest {
    private val all = NoticeAccess(app = true, reminders = true, alerts = true)
    private val none = all.copy(app = false)

    @Test fun theSwitchIsOnOnlyWhenEverythingLetsBothKindsThrough() {
        assertTrue(NoticeRules.ownOn(true, all))
        assertFalse(NoticeRules.ownOn(false, all))
        assertFalse(NoticeRules.ownOn(true, none))
        assertFalse(NoticeRules.ownOn(true, all.copy(alerts = false)))
        assertFalse(NoticeRules.ownOn(true, all.copy(reminders = false)))
    }

    @Test fun theAlertsStateDoesNotFollowTheReminders() {
        assertTrue(NoticeRules.alertsOn(true, all.copy(reminders = false)))
        assertFalse(NoticeRules.alertsOn(true, all.copy(alerts = false)))
        assertFalse(NoticeRules.alertsOn(false, all))
    }

    @Test fun theLogGetsOneLineEachTimeTheAlertsAreTurnedOffInAndroid() {
        assertTrue(NoticeRules.turnedOffInAndroid(before = true, access = none))
        assertTrue(NoticeRules.turnedOffInAndroid(before = true, access = all.copy(alerts = false)))
        assertFalse(NoticeRules.turnedOffInAndroid(before = true, access = all))
        // Still off, and never allowed at all (Android 13 and newer before its question).
        assertFalse(NoticeRules.turnedOffInAndroid(before = false, access = none))
        assertFalse(NoticeRules.turnedOffInAndroid(before = null, access = none))
        // Only the alerts matter to the guardian here.
        assertFalse(NoticeRules.turnedOffInAndroid(before = true, access = all.copy(reminders = false)))
    }
}
