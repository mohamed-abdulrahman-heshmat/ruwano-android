package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Moving the phone's date ahead must not end a pause, a break or a wait for a longer daily limit. */
class DateChangeWaitsTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val boot = "b"

    /** What the app sees one minute after the start, when the date was set [jump] ahead. */
    private fun guardedAfterJump(jump: Long): Long {
        val start = 1_000_000_000_000L
        val mark = ClockMark(start, 0L, boot)
        return GuardedClock.now(mark, wallMs = start + 60_000 + jump, elapsedMs = 60_000, boot = boot)
    }

    @Test fun aPauseSurvivesADateJump() {
        val start = 1_000_000_000_000L
        val p = AppPrefs().pause("a.b", hour, start)
        assertNotNull(p.pausedUntil("a.b", guardedAfterJump(30 * day)))
    }

    @Test fun aBreakSurvivesADateJump() {
        val start = 1_000_000_000_000L
        val p = AppPrefs().startStepAway(30, start)
        assertTrue(p.stepAwayActive(guardedAfterJump(30 * day)))
    }

    @Test fun aLongerLimitStillWaitsAfterADateJump() {
        val start = 1_000_000_000_000L
        val p = AppPrefs().setDailyLimit("a.b", 30, immediate = true, nowMs = start)
            .setDailyLimit("a.b", 120, immediate = false, nowMs = start, effectiveAtMs = start + 5 * hour)
        val now = guardedAfterJump(30 * day)
        assertEquals(30, p.limitFor("a.b", now))
        assertNotNull(p.waitingLimit("a.b", now))
    }

    @Test fun theDateGoingBackNeverEndsThemEarlier() {
        val start = 1_000_000_000_000L
        val mark = ClockMark(start, 0L, boot)
        val p = AppPrefs().pause("a.b", hour, start)
        val now = GuardedClock.now(mark, wallMs = start - 5 * day, elapsedMs = 60_000, boot = boot)
        assertTrue(now <= start)
        assertNotNull(p.pausedUntil("a.b", now))
    }

    @Test fun theyEndWhenTheRealTimeHasPassed() {
        val start = 1_000_000_000_000L
        val mark = ClockMark(start, 0L, boot)
        val p = AppPrefs().pause("a.b", hour, start)
        val now = GuardedClock.now(mark, wallMs = start + hour + 1, elapsedMs = hour + 1, boot = boot)
        assertNull(p.pausedUntil("a.b", now))
    }
}
