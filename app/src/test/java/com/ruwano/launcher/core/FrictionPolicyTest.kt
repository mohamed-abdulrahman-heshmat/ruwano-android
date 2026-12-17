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

    @Test fun everyLooseningNeedsTheGuardianPin() {
        for (c in listOf(Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden)) {
            assertEquals("$c", Friction.Pin, FrictionPolicy.of(c, Mode.Guardian))
        }
    }

    @Test fun firstRunIsInstant() {
        for (c in Change.entries) assertEquals("$c", Friction.Instant, FrictionPolicy.of(c, null))
    }
}
