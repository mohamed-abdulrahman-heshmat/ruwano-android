package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TestRemindersTest {
    private val day = 24L * 3600 * 1000

    @Test fun nothingBeforeThreeDays() = assertNull(TestReminders.due(0, 2 * day + day / 2, 0))

    @Test fun threeThenSeven() {
        assertEquals(3, TestReminders.due(0, 3 * day, 0))
        assertNull(TestReminders.due(0, 5 * day, 3))
        assertEquals(7, TestReminders.due(0, 7 * day, 3))
        assertNull(TestReminders.due(0, 30 * day, 7))
    }

    @Test fun aLateCheckSkipsToSeven() = assertEquals(7, TestReminders.due(0, 9 * day, 0))

    @Test fun clockBackwardsShowsNothing() = assertNull(TestReminders.due(10 * day, 0, 0))
}
