package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun aNetworkCorrectionSetsTheCalendarRight() {
        val moved = CalendarClock.next(start(), t0 + day + hour, 1_000 + hour, "b1")
        // Automatic date and time turned on: Android sets the real date back, and the calendar follows it.
        val fixed = CalendarClock.next(moved, t0 + 2 * hour, 1_000 + 2 * hour, "b1", networkTime = true)
        assertEquals(0L, fixed.offsetMs)
        assertEquals(t0 + 2 * hour, CalendarClock.now(fixed))
    }

    @Test fun aJumpAheadWithAutoTimeOnIsStillTakenOut() {
        // Auto-time off, date set a week ahead, auto-time on again offline: the setting is on, but this jump is no
        // correction, so the calendar does not move.
        val m = CalendarClock.next(start(), t0 + 7 * day + hour, 1_000 + hour, "b1", networkTime = true)
        assertEquals(7 * day, m.offsetMs)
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

    @Test fun aJumpOfMonthsIsTakenOutToo() {
        // No size limit: before, a jump of more than 30 days was dropped and started a fresh day.
        val m = CalendarClock.next(start(), t0 + 40 * day + hour, 1_000 + hour, "b1")
        assertEquals(40 * day, m.offsetMs)
        assertEquals(t0 + hour, CalendarClock.now(m))
    }

    @Test fun settingTheDateRightAgainTakesTheOffsetBack() {
        val jumped = CalendarClock.next(start(), t0 + day + hour, 1_000 + hour, "b1")
        // By hand or by "Automatic date and time": the jump back cancels the jump ahead.
        val fixed = CalendarClock.next(jumped, t0 + 2 * hour, 1_000 + 2 * hour, "b1")
        assertEquals(0L, fixed.offsetMs)
        assertEquals(t0 + 2 * hour, CalendarClock.now(fixed))
    }

    @Test fun aClockLostAcrossARestartIsSetRightByTheNextJump() {
        // A flat battery: the phone comes back on an old date of this year, then the person sets today by hand.
        val lost = CalendarClock.next(start(), t0 - 200 * day, 500, "b2")
        assertTrue(lost.untrusted)
        val fixed = CalendarClock.next(lost, t0 + 2 * day, 500 + hour, "b2")
        assertEquals(0L, fixed.offsetMs)
        assertFalse(fixed.untrusted)
        assertEquals(t0 + 2 * day, CalendarClock.now(fixed))
    }

    @Test fun aLostClockSetRightKeepsTheMorning() {
        // Morning on the right date, then a flat battery brings the phone back on an old date; the date is set right.
        val midnight = t0 - 5 * hour
        val morning = CalendarClock.next(start(), t0 + 2 * hour, 1_000 + 2 * hour, "b1")
        val lost = CalendarClock.next(morning, t0 - 200 * day, 500, "b2")
        val fixed = CalendarClock.next(lost, t0 + 4 * hour, 500 + hour, "b2")
        val r = CalendarClock.todayRanges(fixed, midnight)
        assertTrue(r.any { t0 + hour in it })
        assertTrue(r.any { t0 + 4 * hour in it })
    }

    @Test fun manyJumpsInADayKeepTheMorning() {
        val midnight = t0 - 5 * hour
        var m = start()
        for (i in 1..20) {
            val ahead = if (i % 2 == 1) 2 * 60_000L else 0L
            m = CalendarClock.next(m, t0 + i * 60_000L + ahead, 1_000 + i * 60_000L, "b1")
        }
        assertTrue(CalendarClock.todayRanges(m, midnight).any { t0 - hour in it })
    }

    @Test fun aRestartAfterTimePassesIsNotALostClock() {
        assertFalse(CalendarClock.next(start(), t0 + 8 * hour, 500, "b2").untrusted)
    }

    @Test fun aDateMovedBackByHandThenARestartKeepsTheOffset() {
        // The time-set broadcast measured it before the restart, so the restart sees no date going back.
        val back = CalendarClock.next(start(), t0 - day + hour, 1_000 + hour, "b1")
        val rebooted = CalendarClock.next(back, t0 - day + 2 * hour, 500, "b2")
        assertFalse(rebooted.untrusted)
        assertEquals(t0 + 2 * hour, CalendarClock.now(rebooted))
    }

    @Test fun todayIsOneRangeWithoutAJump() {
        val m = CalendarClock.next(start(), t0 + hour, 1_000 + hour, "b1")
        assertEquals(listOf(t0 - 5 * hour..t0 + hour), CalendarClock.todayRanges(m, t0 - 5 * hour))
    }

    @Test fun afterAJumpTodayIsTwoRangesAndTheDaysBetweenAreLeftOut() {
        // Midnight was 5 hours before t0. At t0 + 1h the phone is moved 9 days ahead, now it is t0 + 2h.
        val midnight = t0 - 5 * hour
        val jumped = CalendarClock.next(start(), t0 + 9 * day + hour, 1_000 + hour, "b1")
        val m = CalendarClock.next(jumped, t0 + 9 * day + 2 * hour, 1_000 + 2 * hour, "b1")
        val r = CalendarClock.todayRanges(m, midnight)
        // Before the jump on the calendar's date; after it on the moved date, from the jump on.
        assertEquals(listOf(midnight..t0 + hour, t0 + 9 * day + hour..t0 + 9 * day + 2 * hour), r)
        assertFalse(r.any { t0 + 3 * day in it })
    }

    @Test fun aDateMovedBackDoesNotCountYesterday() {
        // At t0 the date goes back a day: the phone's dates of yesterday before t0 - 1 day are yesterday's own.
        val midnight = t0 - 5 * hour
        val back = CalendarClock.next(start(), t0 - day + hour, 1_000 + hour, "b1")
        val r = CalendarClock.todayRanges(back, midnight)
        assertEquals(listOf(midnight..t0 + hour, t0 - day + hour..t0 - day + hour), r)
        assertFalse(r.any { t0 - day - hour in it })
    }

    @Test fun usageBetweenAJumpAheadAndBackStaysToday() {
        // Ahead a day at t0 + 1h, back at t0 + 3h: the two hours in between carry tomorrow's date and still count.
        val midnight = t0 - 5 * hour
        val ahead = CalendarClock.next(start(), t0 + day + hour, 1_000 + hour, "b1")
        val back = CalendarClock.next(ahead, t0 + 3 * hour, 1_000 + 3 * hour, "b1")
        val r = CalendarClock.todayRanges(back, midnight)
        assertTrue(r.any { t0 + day + 2 * hour in it })
        assertTrue(r.any { t0 + 3 * hour in it })
        assertTrue(r.any { t0 - hour in it })
    }

    @Test fun anOffsetFromAnEarlierDayHoldsAllOfToday() {
        val jumped = CalendarClock.next(start(), t0 + day + hour, 1_000 + hour, "b1")
        // Two days later, same run of the phone: today's events all carry the moved date.
        val m = CalendarClock.next(jumped, t0 + 3 * day + hour, 1_000 + 2 * day + hour, "b1")
        val midnight = t0 + 2 * day - 5 * hour
        assertEquals(listOf(midnight + day..t0 + 3 * day + hour), CalendarClock.todayRanges(m, midnight))
    }

    @Test fun aPhoneWithAnUnsetDateIsSetRight() {
        val unset = CalendarClock.next(null, 0L, 1_000, "b1")
        val fixed = CalendarClock.next(unset, t0, 1_000 + hour, "b1")
        assertEquals(0L, fixed.offsetMs)
        assertEquals(t0, CalendarClock.now(fixed))
    }

    @Test fun aDateSetToAnOldYearAndBackIsStillTakenOut() {
        // Set back to 2020 (measured), then to tomorrow: the calendar never left today, so it is not "unset".
        val back = CalendarClock.next(start(), 1_577_836_800_000L, 1_000 + hour, "b1")
        assertEquals(t0 + hour, CalendarClock.now(back))
        val ahead = CalendarClock.next(back, t0 + day + 2 * hour, 1_000 + 2 * hour, "b1")
        assertEquals(t0 + 2 * hour, CalendarClock.now(ahead))
    }

    @Test fun noJumpIsMeasuredAcrossARestart() {
        assertEquals(0L, CalendarClock.jump(start(), t0 + day, 500, "b2"))
        assertEquals(day, CalendarClock.jump(start(), t0 + day + hour, 1_000 + hour, "b1"))
        assertEquals(0L, CalendarClock.jump(null, t0, 1_000, "b1"))
    }

    @Test fun marksRoundTrip() {
        val m = CalendarMark(t0, 5, "bc7", day)
        assertEquals(m, CalendarClock.decode(CalendarClock.encode(m)))
        val lost = m.copy(untrusted = true, sinceMs = t0, earlier = listOf(CalendarSegment(1, 2, 3), CalendarSegment(4, 5, -6)))
        assertEquals(lost, CalendarClock.decode(CalendarClock.encode(lost)))
        // The 0.6.13 form, without the flag, and the 5-field form of this branch's first builds.
        assertEquals(m, CalendarClock.decode("$t0|5|$day|bc7"))
        assertEquals(m.copy(untrusted = true), CalendarClock.decode("$t0|5|$day|1|bc7"))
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

    @Test fun aStayOpenNowEndsAtThePhonesDate() {
        // Date moved back: today's events run to the calendar's later date, but the open stay ends now.
        val used = TimeLimits.usedMs(listOf(ev(true, 1_000)), 0, 100_000, TimeLimits.MAX_SESSION_MS, openUntilMs = 4_000)
        assertEquals(3_000L, used["a"])
    }

    @Test fun withoutACapNothingChanges() {
        val used = TimeLimits.usedMs(listOf(ev(true, 1_000), ev(false, 5_000)), 0, 10_000)
        assertEquals(4_000L, used["a"])
    }
}

/** An app opened before midnight and still in front counts from midnight (it counted nothing before). */
class OpenAtMidnightTest {
    private fun ev(pkg: String, resumed: Boolean, at: Long) = TimeLimits.Event(pkg, "S", resumed, at)

    @Test fun anAppStillOpenSinceBeforeMidnightCountsFromMidnight() {
        val used = TimeLimits.usedMs(listOf(ev("a", true, 500)), startMs = 1_000, nowMs = 5_000)
        assertEquals(4_000L, used["a"])
    }

    @Test fun anAppClosedBeforeMidnightCountsNothing() {
        val used = TimeLimits.usedMs(listOf(ev("a", true, 300), ev("a", false, 600)), startMs = 1_000, nowMs = 5_000)
        assertNull(used["a"])
    }

    @Test fun aScreenLeftOpenByACrashIsNotCounted() {
        // Resumed at 500, never paused: the phone died, and started again after midnight.
        val e = listOf(ev("a", true, 500), TimeLimits.Event(TimeLimits.RESTART, null, false, 2_000), ev("home", true, 2_100))
        assertNull(TimeLimits.usedMs(e, startMs = 1_000, nowMs = 5_000)["a"])
        val before = listOf(ev("a", true, 300), TimeLimits.Event(TimeLimits.RESTART, null, false, 600))
        assertNull(TimeLimits.usedMs(before, startMs = 1_000, nowMs = 5_000)["a"])
    }

    @Test fun aScreenOpenedTodayAndLeftOpenByACrashIsNotCountedPastTheRestart() {
        // Opened after midnight, never paused: the phone died. It counted until now (or six hours) before.
        val e = listOf(ev("a", true, 2_000), TimeLimits.Event(TimeLimits.RESTART, null, false, 30_000), ev("home", true, 30_100))
        assertNull(TimeLimits.usedMs(e, startMs = 1_000, nowMs = 90_000)["a"])
    }

    @Test fun aScreenOpenAtAShutdownCountsUntilTheShutdown() {
        val e = listOf(
            ev("a", true, 2_000),
            TimeLimits.Event(TimeLimits.SHUTDOWN, null, false, 5_000),
            TimeLimits.Event(TimeLimits.RESTART, null, false, 60_000),
            ev("home", true, 60_100),
        )
        assertEquals(3_000L, TimeLimits.usedMs(e, startMs = 1_000, nowMs = 90_000)["a"])
        // Open since before midnight: from midnight to the shutdown.
        val carried = listOf(ev("b", true, 500), TimeLimits.Event(TimeLimits.SHUTDOWN, null, false, 4_000))
        assertEquals(3_000L, TimeLimits.usedMs(carried, startMs = 1_000, nowMs = 90_000)["b"])
    }

    @Test fun anAppOpenAtMidnightCountsUntilAnotherComesToTheFront() {
        // Another app's leftover screen stops after midnight: that is not a new app in front.
        val e = listOf(ev("a", true, 500), ev("b", false, 1_100), ev("home", true, 3_000))
        assertEquals(2_000L, TimeLimits.usedMs(e, startMs = 1_000, nowMs = 5_000)["a"])
    }

    @Test fun anAppOpenAtMidnightKeepsItsTimeAcrossItsOwnScreens() {
        val e = listOf(
            TimeLimits.Event("a", "S1", true, 500),
            TimeLimits.Event("a", "S2", true, 2_000),
            TimeLimits.Event("a", "S2", false, 4_000),
        )
        assertEquals(3_000L, TimeLimits.usedMs(e, startMs = 1_000, nowMs = 5_000)["a"])
    }

    @Test fun anAppOpenAtMidnightThatLeavesCountsUntilItLeaves() {
        val used = TimeLimits.usedMs(listOf(ev("a", true, 500), ev("a", false, 3_000)), startMs = 1_000, nowMs = 5_000)
        assertEquals(2_000L, used["a"])
    }
}

class NegativeStayTest {
    @Test fun aStayThatEndsBeforeItStartedCountsNothing() {
        val e = listOf(TimeLimits.Event("a", "A1", true, 5_000), TimeLimits.Event("a", "A1", false, 4_000))
        assertEquals(0L, TimeLimits.usedMs(e, 0, 10_000, TimeLimits.MAX_SESSION_MS)["a"] ?: 0L)
    }
}
