package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RemainingTimeTest {
    @Test fun fullWaitIs48Hours() {
        assertEquals(Remaining(48, 0), RemainingTime.of(LockEngine.REMOVAL_MS))
    }

    @Test fun roundsUpToWholeMinutes() {
        assertEquals(Remaining(0, 1), RemainingTime.of(1))
        assertEquals(Remaining(0, 1), RemainingTime.of(60_000))
        assertEquals(Remaining(0, 2), RemainingTime.of(60_001))
    }

    @Test fun splitsHoursAndMinutes() {
        assertEquals(Remaining(1, 30), RemainingTime.of(90 * 60_000L))
        assertEquals(Remaining(47, 59), RemainingTime.of(LockEngine.REMOVAL_MS - 60_000))
    }

    @Test fun roundUpToMinuteKeepsWholeMinutes() {
        assertEquals(60_000L, RemainingTime.roundUpToMinute(1))
        assertEquals(60_000L, RemainingTime.roundUpToMinute(60_000))
        assertEquals(120_000L, RemainingTime.roundUpToMinute(60_001))
        assertEquals(0L, RemainingTime.roundUpToMinute(-3))
    }

    @Test fun zeroAndNegativeAreZero() {
        assertEquals(Remaining(0, 0), RemainingTime.of(0))
        assertEquals(Remaining(0, 0), RemainingTime.of(-5))
    }
}
