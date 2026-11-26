package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            // Self-lock has no PIN: loosening waits 90 minutes (and then asks once more, see LooseningConfirm).
            assertEquals(Friction.Wait(FrictionPolicy.LOOSEN_WAIT_MS), FrictionPolicy.of(c, Mode.SelfLock))
            assertEquals(Friction.Pin, FrictionPolicy.of(c, Mode.Guardian))
        }
    }

    @Test fun uninstallIsInstantOnlyInTheTrial() {
        // The length of the full protection stop is not here: LockEngine.startRemoval uses the wait chosen at setup.
        assertTrue(FrictionPolicy.of(Change.Uninstall, Mode.SelfLock) is Friction.Wait)
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Uninstall, Mode.Test))
        assertEquals(Friction.Pin, FrictionPolicy.of(Change.Uninstall, Mode.Guardian))
    }

    @Test fun firstRunIsInstant() {
        assertEquals(Friction.Instant, FrictionPolicy.of(Change.Loosen, null))
    }

    @Test fun waitMsIsZeroOnlyWhenNotAWait() {
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Test))
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Guardian))
        assertEquals(90L * 60 * 1000, FrictionPolicy.waitMs(Change.Loosen, Mode.SelfLock))
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, null))
    }
}
