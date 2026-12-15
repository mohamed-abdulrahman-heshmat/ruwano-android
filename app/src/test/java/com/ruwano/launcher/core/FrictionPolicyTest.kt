package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FrictionPolicyTest {
    @Test fun stricterAndCosmeticAndCancelAreInstantEverywhere() {
        for (m in Mode.entries) {
            for (c in listOf(Change.Tighten, Change.Cosmetic, Change.CancelPending)) {
                assertEquals("$c in $m", Friction.Instant, FrictionPolicy.of(c, m))
            }
        }
    }

    @Test fun firstRunIsInstant() {
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Loosen, null))
    }
}
