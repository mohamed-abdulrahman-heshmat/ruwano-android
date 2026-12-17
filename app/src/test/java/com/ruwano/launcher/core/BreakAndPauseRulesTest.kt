package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A break (step away) and a pause only ever get longer while they run; only their own end call shortens them. */
class BreakAndPauseRulesTest {
    private val minute = 60_000L

    @Test fun aShorterBreakStartedDuringALongerOneDoesNotEndItEarly() {
        val long = AppPrefs().startStepAway(60, 0)
        val p = long.startStepAway(15, 10 * minute)
        assertEquals(60 * minute, p.stepAwayUntil)
        assertEquals(60, p.stepAwayMinutes)
        assertTrue(p.stepAwayActive(59 * minute))
    }

    @Test fun aLongerBreakStartedDuringAShorterOneRunsFromNow() {
        val p = AppPrefs().startStepAway(15, 0).startStepAway(30, 10 * minute)
        assertEquals(40 * minute, p.stepAwayUntil)
        assertEquals(30, p.stepAwayMinutes)
        assertTrue(p.stepAwayActive(39 * minute))
        assertEquals(30, p.stepAwayDone(40 * minute))
    }

    @Test fun aBreakAfterTheLastOneEndedStartsFresh() {
        val p = AppPrefs().startStepAway(60, 0).startStepAway(15, 60 * minute)
        assertEquals(75 * minute, p.stepAwayUntil)
        assertEquals(15, p.stepAwayMinutes)
    }

    @Test fun anUnlistedLengthChangesNothingDuringABreak() {
        val running = AppPrefs().startStepAway(30, 0)
        assertEquals(running, running.startStepAway(5, minute))
        assertEquals(running, running.startStepAway(0, minute))
    }

    @Test fun aPauseIsNeverInThePast() {
        assertEquals(1_001L, AppPrefs().pause("x", 0, 1_000).pausedUntil["x"])
        assertEquals(1_001L, AppPrefs().pause("x", -minute, 1_000).pausedUntil["x"])
    }

    @Test fun aShorterPauseKeepsTheLaterEndAndEndPauseIsTheOnlyWayOut() {
        val p = AppPrefs().pause("x", 60 * minute, 0)
        val again = p.pause("x", 5 * minute, 10 * minute)
        assertEquals(60 * minute, again.pausedUntil("x", 10 * minute))
        assertFalse(again.endPause("x").pausedUntil.containsKey("x"))
    }
}
