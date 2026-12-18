package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** An app in front at midnight that stays on screen beside another app (split screen) is counted once. */
class TimeLimitsSplitScreenTest {
    private fun ev(pkg: String, resumed: Boolean, at: Long, screen: String = "S") = TimeLimits.Event(pkg, screen, resumed, at)

    @Test fun anAppInFrontAtMidnightThatStaysBesideAnotherCountsOnlyUntilTheOtherComesToTheFront() {
        // Split screen: "a" was in front before midnight, "b" comes to the front at 2 000 while "a" stays resumed and
        // only reports its pause at 3 000. "a" counts from midnight until "b" came, once, not a second time from midnight.
        val e = listOf(ev("a", true, 500), ev("b", true, 2_000), ev("a", false, 3_000), ev("b", false, 4_000))
        val used = TimeLimits.usedMs(e, startMs = 1_000, nowMs = 5_000)
        assertEquals(1_000L, used["a"])
        assertEquals(2_000L, used["b"])
    }

    @Test fun theCarriedAppCountedOnceStillCountsWhenItComesBackLater() {
        val e = listOf(
            ev("a", true, 500),
            ev("b", true, 2_000),
            ev("a", false, 3_000),
            ev("a", true, 6_000),
            ev("a", false, 7_000),
        )
        assertEquals(2_000L, TimeLimits.usedMs(e, startMs = 1_000, nowMs = 9_000)["a"])
    }

    @Test fun aRestartStillMeansTheCarriedAppWasNeverInFront() {
        val e = listOf(ev("a", true, 500), TimeLimits.Event(TimeLimits.RESTART, null, false, 2_000), ev("a", false, 3_000))
        assertNull(TimeLimits.usedMs(e, startMs = 1_000, nowMs = 5_000)["a"])
    }
}
