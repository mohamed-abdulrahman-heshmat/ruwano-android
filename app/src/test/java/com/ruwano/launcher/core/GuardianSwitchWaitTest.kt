package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianSwitchWaitTest {
    private val day = 24L * 3600 * 1000

    @Test fun theWaitIsThePersonsOwnDelay() {
        assertEquals(1_000 + 7 * day, GuardianSwitchWait.start(null, 1_000, 7 * day))
    }

    @Test fun aRunningWaitIsNeverRestartedOrShortened() {
        val at = GuardianSwitchWait.start(null, 0, day)
        assertEquals(at, GuardianSwitchWait.start(at, day / 2, day))
        assertEquals(at, GuardianSwitchWait.start(at, day / 2, 1))
    }

    @Test fun readyOnlyOnceTheWaitEnds() {
        assertFalse(GuardianSwitchWait.ready(null, Long.MAX_VALUE))
        assertFalse(GuardianSwitchWait.ready(day, day - 1))
        assertTrue(GuardianSwitchWait.ready(day, day))
    }
}
