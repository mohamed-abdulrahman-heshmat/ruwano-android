package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CoverOffRouteTest {
    @Test fun aCoverThatIsOffHasNothingToTurnOff() {
        for (m in Mode.entries + listOf(null)) assertEquals(CoverOffRoute.AlreadyOff, CoverOffRoute.of(running = false, mode = m))
    }
}
