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

    @Test fun looseningFollowsTheMode() {
        for (c in listOf(Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden)) {
            assertEquals(Friction.Instant, FrictionPolicy.of(c, Mode.Test))
            assertEquals(Friction.Instant, FrictionPolicy.of(c, Mode.SelfLock))
            assertEquals(Friction.Pin, FrictionPolicy.of(c, Mode.Guardian))
        }
    }

    @Test fun uninstallUsesTheChosenWait() {
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Uninstall, Mode.SelfLock))
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Uninstall, Mode.Test))
        assertEquals(Friction.Pin, FrictionPolicy.of(Change.Uninstall, Mode.Guardian))
    }

    @Test fun firstRunIsInstant() {
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Loosen, null))
    }

    @Test fun everySwitchPair() {
        val expected = mapOf(
            (Mode.Test to Mode.Test) to Friction.Instant,
            (Mode.Test to Mode.SelfLock) to Friction.Instant,
            (Mode.Test to Mode.Guardian) to Friction.Instant,
            (Mode.SelfLock to Mode.Test) to Friction.Instant,
            (Mode.SelfLock to Mode.SelfLock) to Friction.Instant,
            (Mode.SelfLock to Mode.Guardian) to Friction.Instant,
            (Mode.Guardian to Mode.Test) to Friction.Pin,
            (Mode.Guardian to Mode.SelfLock) to Friction.Pin,
            (Mode.Guardian to Mode.Guardian) to Friction.Instant,
        )
        for ((pair, f) in expected) assertEquals("$pair", f, FrictionPolicy.switch(pair.first, pair.second))
    }

    @Test fun waitMsIsZeroWhenNotAWait() {
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Test))
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Guardian))
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.SelfLock))
    }
}
