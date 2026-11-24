package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FrictionPolicyTest {
    private val day = 24L * 3600 * 1000
    private val delay = 7 * day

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
            assertEquals(Friction.Wait(day), FrictionPolicy.of(c, Mode.SelfLock))
            assertEquals(Friction.Pin, FrictionPolicy.of(c, Mode.Guardian))
        }
    }

    @Test fun uninstallUsesTheChosenWait() {
        assertEquals(Friction.Wait(delay), FrictionPolicy.of(Change.Uninstall, Mode.SelfLock, delay))
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Uninstall, Mode.Test, delay))
        assertEquals(Friction.Pin, FrictionPolicy.of(Change.Uninstall, Mode.Guardian, delay))
    }

    @Test fun firstRunIsInstant() {
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Loosen, null))
    }

    @Test fun everySwitchPair() {
        val expected = mapOf(
            (Mode.Test to Mode.Test) to Friction.Instant,
            (Mode.Test to Mode.SelfLock) to Friction.Instant,
            (Mode.Test to Mode.Guardian) to Friction.Instant,
            (Mode.SelfLock to Mode.Test) to Friction.Wait(day),
            (Mode.SelfLock to Mode.SelfLock) to Friction.Instant,
            (Mode.SelfLock to Mode.Guardian) to Friction.Wait(delay),
            (Mode.Guardian to Mode.Test) to Friction.Pin,
            (Mode.Guardian to Mode.SelfLock) to Friction.Pin,
            (Mode.Guardian to Mode.Guardian) to Friction.Instant,
        )
        for ((pair, f) in expected) assertEquals("$pair", f, FrictionPolicy.switch(pair.first, pair.second, delay))
    }

    @Test fun waitMsIsZeroWhenNotAWait() {
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Test))
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Guardian))
        assertEquals(day, FrictionPolicy.waitMs(Change.Loosen, Mode.SelfLock))
    }
}
