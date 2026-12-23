package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardedClockTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val start = 1_800_000_000_000L

    @Test fun withoutAMarkItIsThePhonesTime() {
        assertEquals(start, GuardedClock.now(null, start, 5 * hour, "bc1"))
    }

    @Test fun itFollowsThePhoneWhileNothingIsChanged() {
        val m = GuardedClock.mark(null, start, 5 * hour, "bc1")
        assertEquals(start + 3 * hour, GuardedClock.now(m, start + 3 * hour, 8 * hour, "bc1"))
    }

    @Test fun settingTheDateADayAheadDoesNotEndAWait() {
        val m = GuardedClock.mark(null, start, 5 * hour, "bc1")
        val dueAt = start + day
        // One minute later the date is set a day ahead.
        val now = GuardedClock.now(m, start + day + 60_000, 5 * hour + 60_000, "bc1")
        assertEquals(start + 60_000, now)
        assertEquals(false, now >= dueAt)
        // After 24 real hours the wait is over, whatever the date says.
        assertEquals(true, GuardedClock.now(m, start + 2 * day, 5 * hour + day, "bc1") >= dueAt)
    }

    @Test fun settingTheDateBackOnlyMakesAWaitLonger() {
        val m = GuardedClock.mark(null, start, 5 * hour, "bc1")
        assertEquals(start - day, GuardedClock.now(m, start - day, 6 * hour, "bc1"))
    }

    @Test fun aRestartAddsNothingForTheTimeThePhoneWasOff() {
        var m = GuardedClock.mark(null, start, 5 * hour, "bc1")
        m = GuardedClock.mark(m, start + 2 * hour, 7 * hour, "bc1")
        // Restarted with the date set a day ahead: guarded time stays where the last mark left it.
        assertEquals(start + 2 * hour, GuardedClock.now(m, start + day, 60_000, "bc2"))
        // From the first mark after the restart it runs again.
        val after = GuardedClock.mark(m, start + day, 60_000, "bc2")
        assertEquals(start + 3 * hour, GuardedClock.now(after, start + day + hour, 60_000 + hour, "bc2"))
    }

    @Test fun aMarkSurvivesSaving() {
        val m = ClockMark(start, 123, "bc7")
        assertEquals(m, GuardedClock.decode(GuardedClock.encode(m)))
        assertNull(GuardedClock.decode(null))
        assertNull(GuardedClock.decode("x|y"))
    }

    @Test fun aDateSetBackIsKeptAtOnce() {
        val mark = ClockMark(guardedMs = 10_000_000, elapsedMs = 1_000, boot = "b")
        val back = GuardedClock.now(mark, wallMs = 10_000_000 - 7_200_000, elapsedMs = 2_000, boot = "b")
        assertTrue(GuardedClock.lowered(mark, back, elapsedMs = 2_000, boot = "b"))
        val running = GuardedClock.now(mark, wallMs = 20_000_000, elapsedMs = 2_000, boot = "b")
        assertFalse(GuardedClock.lowered(mark, running, elapsedMs = 2_000, boot = "b"))
    }

    @Test fun aRunningClockThatGoesBackAddsNothing() {
        val mark = ClockMark(guardedMs = 10_000_000, elapsedMs = 5_000, boot = "b")
        assertEquals(10_000_000L, GuardedClock.now(mark, wallMs = 20_000_000, elapsedMs = 1_000, boot = "b"))
        // A date that went back across the restart is a lost clock: the time stays where it was.
        assertEquals(10_000_000L, GuardedClock.now(mark, wallMs = 9_000_000, elapsedMs = 1_000, boot = "b"))
    }

    @Test fun aFlatBatteryDoesNotStretchAWaitByYears() {
        val before = GuardedClock.mark(null, start, 5 * hour, "bc1")
        val until = start + hour / 2 // a break of 30 minutes
        // The phone starts again with the date it left the factory with.
        var m = GuardedClock.mark(before, 0L, 20_000, "bc2")
        assertEquals(start, m.guardedMs)
        m = requireNotNull(GuardedClock.decode(GuardedClock.encode(m)))
        // The break goes on as the phone runs, on the wrong date too, and nothing reads as a date set back by hand.
        val later = GuardedClock.now(m, 10 * 60_000L, 20_000 + 10 * 60_000L, "bc2")
        assertEquals(start + 10 * 60_000L, later)
        assertFalse(GuardedClock.lowered(m, later, 20_000 + 10 * 60_000L, "bc2"))
        // The network sets the date right: no jump, and the wrong start is forgotten.
        m = GuardedClock.mark(m, start + 3 * hour, 20_000 + 20 * 60_000L, "bc2")
        assertEquals(start + 20 * 60_000L, m.guardedMs)
        assertEquals(0L, m.behindMs)
        assertTrue(GuardedClock.now(m, start + 4 * hour, 20_000 + 31 * 60_000L, "bc2") >= until)
    }

    @Test fun aDateSetBackByHandAfterALostClockStillCounts() {
        val lost = GuardedClock.mark(GuardedClock.mark(null, start, 5 * hour, "bc1"), 0L, 1_000, "bc2")
        val right = GuardedClock.mark(lost, start + hour, 2_000, "bc2")
        assertEquals(start - day, GuardedClock.now(right, start - day, 3_000, "bc2"))
    }

    @Test fun aDateSetBackByLessThanASecondIsNotLowered() {
        val mark = ClockMark(guardedMs = 10_000_000, elapsedMs = 1_000, boot = "b")
        // At elapsed 2,000 the mark runs to 10,001,000; the slack is one second.
        assertFalse(GuardedClock.lowered(mark, 10_000_000, elapsedMs = 2_000, boot = "b"))
        assertTrue(GuardedClock.lowered(mark, 9_999_999, elapsedMs = 2_000, boot = "b"))
        // After a restart, or with no mark, nothing can be said.
        assertFalse(GuardedClock.lowered(mark, 0, elapsedMs = 2_000, boot = "b2"))
        assertFalse(GuardedClock.lowered(null, 0, elapsedMs = 2_000, boot = "b"))
    }
}
