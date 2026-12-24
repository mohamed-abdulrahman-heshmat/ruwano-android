package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What the day counter heads for, and the days that a setback leaves. */
class CounterStopsTest {
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L

    @Test fun theNextStopIsAlwaysAhead() {
        assertEquals(3L, CounterStops.next(0))
        assertEquals(7L, CounterStops.next(3))
        assertEquals(30L, CounterStops.next(19))
        assertEquals(60L, CounterStops.next(30))
        assertEquals(365L, CounterStops.next(364))
        // After the first year, every full year.
        assertEquals(730L, CounterStops.next(365))
        assertEquals(730L, CounterStops.next(729))
        assertEquals(1095L, CounterStops.next(730))
    }

    @Test fun aSetbackKeepsTheDaysCountedBeforeIt() {
        val first = AppPrefs().startCounter(t0)
        assertEquals(12L, first.allDays(t0 + 12 * day))
        val relapse = first.relapse(t0 + 12 * day)
        assertEquals(12L, relapse.allDays(t0 + 12 * day))
        // Real days, not the faster ones of the count that is won back.
        assertEquals(17L, relapse.allDays(t0 + 17 * day))
        val reversal = relapse.reversal(t0 + 17 * day)
        assertEquals(0L, reversal.counterDays(t0 + 17 * day))
        assertEquals(20L, reversal.allDays(t0 + 20 * day))
        assertEquals(20L, reversal.slip().allDays(t0 + 20 * day))
    }

    @Test fun aStartDayMovedBackIsNotCountedTwice() {
        val second = AppPrefs().startCounter(t0).reversal(t0 + 10 * day)
        val now = t0 + 14 * day
        // Back over the first run: 14 days have passed since it began, not 10 + 12.
        val moved = second.counterFrom(t0 + 2 * day, now)!!
        assertEquals(14L, moved.allDays(now))
        assertEquals(15L, moved.reversal(now).allDays(now + day))
        // A wrong year, then corrected: nothing is lost and nothing is added.
        val wrong = second.counterFrom(t0 - 365 * day, now)!!
        assertEquals(14L, wrong.counterFrom(t0 + 10 * day, now)!!.allDays(now))
    }

    @Test fun aSaveFromBeforeKeepsAtLeastItsBestRun() {
        val old = AppPrefsCodec.decode("counter=$t0\nbest=87")
        assertEquals(90L, old.allDays(t0 + 3 * day))
        // And goes on from there.
        assertEquals(92L, old.reversal(t0 + 3 * day).allDays(t0 + 5 * day))
    }

    @Test fun noCounterNoDays() {
        assertNull(AppPrefs().allDays(t0))
        assertEquals(0L, AppPrefs().relapse(t0).earlierDays)
    }
}
