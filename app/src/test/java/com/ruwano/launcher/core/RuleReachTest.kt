package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RuleReachTest {
    @Test fun oneOfTheTwoIsEnough() {
        assertEquals(RuleReach.Everywhere, RuleReach.of(guardOn = true, watcherOn = false, usageAccess = false))
        assertEquals(RuleReach.Everywhere, RuleReach.of(guardOn = false, watcherOn = true, usageAccess = true))
    }

    @Test fun withNeitherOnlyRuwanosOwnHomeKeepsTheRule() {
        assertEquals(RuleReach.FromRuwanoOnly, RuleReach.of(guardOn = false, watcherOn = false, usageAccess = true))
        assertEquals(RuleReach.FromRuwanoOnly, RuleReach.of(guardOn = false, watcherOn = false, usageAccess = true, countsTime = true))
    }

    @Test fun aDailyLimitNeedsUsageAccessWhateverElseRuns() {
        assertEquals(RuleReach.TimeNotCounted, RuleReach.of(guardOn = true, watcherOn = false, usageAccess = false, countsTime = true))
        assertEquals(RuleReach.TimeNotCounted, RuleReach.of(guardOn = false, watcherOn = false, usageAccess = false, countsTime = true))
        assertEquals(RuleReach.Everywhere, RuleReach.of(guardOn = true, watcherOn = false, usageAccess = true, countsTime = true))
    }
}
