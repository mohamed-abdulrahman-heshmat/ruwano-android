package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The date the daily limits count in: a date moved in Android's settings is measured and taken out. */
class CalendarClockTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val t0 = 1_800_000_000_000L

    private fun start() = CalendarClock.next(null, t0, 1_000, "b1")

    @Test fun firstCallTakesThePhonesDate() {
        assertEquals(t0, CalendarClock.now(start()))
    }

    @Test fun timePassingNormallyAddsNoJump() {
        val m = CalendarClock.next(start(), t0 + hour, 1_000 + hour, "b1")
        assertEquals(0L, m.offsetMs)
        assertEquals(t0 + hour, CalendarClock.now(m))
    }

    @Test fun smallClockCorrectionsAreIgnored() {
        val m = CalendarClock.next(start(), t0 + hour + 5_000, 1_000 + hour, "b1")
        assertEquals(0L, m.offsetMs)
    }

    @Test fun aDayMovedAheadDoesNotStartANewDay() {
        val m = CalendarClock.next(start(), t0 + day + hour, 1_000 + hour, "b1")
        assertEquals(day, m.offsetMs)
        assertEquals(t0 + hour, CalendarClock.now(m))
    }

    @Test fun aDateMovedBackIsTakenOutToo() {
        val m = CalendarClock.next(start(), t0 - day + hour, 1_000 + hour, "b1")
        assertEquals(t0 + hour, CalendarClock.now(m))
    }

    @Test fun theJumpIsKeptAfterARestart() {
        val jumped = CalendarClock.next(start(), t0 + day + hour, 1_000 + hour, "b1")
        val rebooted = CalendarClock.next(jumped, t0 + day + 2 * hour, 500, "b2")
        assertEquals(day, rebooted.offsetMs)
        assertEquals(t0 + 2 * hour, CalendarClock.now(rebooted))
    }

    @Test fun aTimeTheRestartTookDoesNotLagTheDay() {
        // Eight hours off: the date is the phone's date, not eight hours behind it.
        val rebooted = CalendarClock.next(start(), t0 + 8 * hour, 500, "b2")
        assertEquals(t0 + 8 * hour, CalendarClock.now(rebooted))
    }

    @Test fun aWrongDateSetRightIsNotKept() {
        val fixed = CalendarClock.next(start(), t0 + 40 * day, 1_000 + hour, "b1")
        assertEquals(0L, fixed.offsetMs)
    }

    @Test fun marksRoundTrip() {
        val m = CalendarMark(t0, 5, "bc7", day)
        assertEquals(m, CalendarClock.decode(CalendarClock.encode(m)))
        assertNull(CalendarClock.decode("nonsense"))
        assertNull(CalendarClock.decode(null))
    }
}

/** A screen left open while the date was moved counts for a bounded stay, not for the whole jump. */
class SessionCapTest {
    private fun ev(resumed: Boolean, at: Long) = TimeLimits.Event("a", "A1", resumed, at)

    @Test fun aStayIsCapped() {
        val day = 24 * 3_600_000L
        val used = TimeLimits.usedMs(listOf(ev(true, 1_000), ev(false, 1_000 + day)), 0, 2 * day, TimeLimits.MAX_SESSION_MS)
        assertEquals(TimeLimits.MAX_SESSION_MS, used["a"])
    }

    @Test fun anOpenStayIsCapped() {
        val used = TimeLimits.usedMs(listOf(ev(true, 1_000)), 0, 100 * 3_600_000L, TimeLimits.MAX_SESSION_MS)
        assertEquals(TimeLimits.MAX_SESSION_MS, used["a"])
    }

    @Test fun withoutACapNothingChanges() {
        val used = TimeLimits.usedMs(listOf(ev(true, 1_000), ev(false, 5_000)), 0, 10_000)
        assertEquals(4_000L, used["a"])
    }
}

class NegativeStayTest {
    @Test fun aStayThatEndsBeforeItStartedCountsNothing() {
        val e = listOf(TimeLimits.Event("a", "A1", true, 5_000), TimeLimits.Event("a", "A1", false, 4_000))
        assertEquals(0L, TimeLimits.usedMs(e, 0, 10_000, TimeLimits.MAX_SESSION_MS)["a"] ?: 0L)
    }
}
