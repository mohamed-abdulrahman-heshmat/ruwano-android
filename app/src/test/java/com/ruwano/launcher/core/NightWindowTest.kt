package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightWindowTest {
    @Test
    fun windowRunsFromElevenAtNightToOneInTheMorning() {
        assertFalse(NightWindow.contains(22 * 60 + 59))
        assertTrue(NightWindow.contains(23 * 60))
        assertTrue(NightWindow.contains(0))
        assertTrue(NightWindow.contains(59))
        assertFalse(NightWindow.contains(60))
        assertFalse(NightWindow.contains(12 * 60))
    }

    @Test
    fun theDefaultBedtimeCoversTheWindowOnlyWhenOn() {
        assertFalse(NightWindow.coveredBy(Bedtime()))
        assertTrue(NightWindow.coveredBy(Bedtime(on = true)))
    }

    @Test
    fun aBedtimeThatEndsBeforeOneOrStartsAfterElevenLeavesPartOpen() {
        assertFalse(NightWindow.coveredBy(Bedtime(on = true, startMin = 22 * 60, endMin = 30)))
        assertFalse(NightWindow.coveredBy(Bedtime(on = true, startMin = 23 * 60 + 30, endMin = 7 * 60)))
        assertTrue(NightWindow.coveredBy(Bedtime(on = true, startMin = 23 * 60, endMin = 60)))
    }

    @Test
    fun minutesOutsideOneDayWrapAround() {
        assertTrue(NightWindow.contains(-60)) // 23:00 the day before
        assertTrue(NightWindow.contains(Bedtime.DAY_MIN)) // midnight
        assertFalse(NightWindow.contains(Bedtime.DAY_MIN + 60)) // 01:00
    }

    @Test
    fun aBedtimeThatHoldsTheWholeWindowAndMoreCoversIt() {
        assertTrue(NightWindow.coveredBy(Bedtime(on = true, startMin = 21 * 60, endMin = 7 * 60)))
        assertFalse(NightWindow.coveredBy(Bedtime(on = true, startMin = 0, endMin = 7 * 60)))
    }

    @Test
    fun anInvalidPlanCoversNothing() {
        assertFalse(NightWindow.coveredBy(Bedtime(on = true, startMin = 23 * 60, endMin = 23 * 60 + 10)))
    }
}
