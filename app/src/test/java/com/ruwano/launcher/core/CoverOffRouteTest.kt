package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverOffRouteTest {
    @Test fun aCoverThatIsOffHasNothingToTurnOff() {
        for (m in Mode.entries + listOf(null)) assertEquals(CoverOffRoute.AlreadyOff, CoverOffRoute.of(running = false, mode = m))
    }

    @Test fun theButtonCostsWhatTheSwitchCosts() {
        assertEquals(CoverOffRoute.Now, CoverOffRoute.of(running = true, mode = Mode.Test))
        assertEquals(CoverOffRoute.Now, CoverOffRoute.of(running = true, mode = null))
        assertEquals(CoverOffRoute.Wait, CoverOffRoute.of(running = true, mode = Mode.SelfLock))
        assertEquals(CoverOffRoute.Guardian, CoverOffRoute.of(running = true, mode = Mode.Guardian))
    }
}
