package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The place a person was heading when the "not available" page stopped them: handed out once, and only while fresh. */
class PendingTargetsTest {
    private var now = 0L
    private val targets = PendingTargets { now }

    @Test fun nothingSetIsNone() {
        assertEquals(PendingScreen.None, targets.take())
    }

    @Test fun aTargetIsHandedOutOnce() {
        targets.set(PendingScreen.Accessibility)
        now = 1_000
        assertEquals(PendingScreen.Accessibility, targets.take())
        assertEquals(PendingScreen.None, targets.take())
    }

    @Test fun aTargetLastsFiveMinutesToTheMillisecond() {
        targets.set(PendingScreen.UsageAccess)
        now = PendingTargets.TTL_MS
        assertEquals(PendingScreen.UsageAccess, targets.take())

        now = 0
        targets.set(PendingScreen.UsageAccess)
        now = PendingTargets.TTL_MS + 1
        assertEquals(PendingScreen.None, targets.take())
        now = 0 // a stale target was dropped, not kept for later
        assertEquals(PendingScreen.None, targets.take())
    }

    @Test fun aClockThatRunsBackHandsOutNothing() {
        now = 10_000
        targets.set(PendingScreen.Overlay)
        now = 5_000
        assertEquals(PendingScreen.None, targets.take())
    }

    @Test fun aNewerTargetReplacesTheOlderAndStartsItsOwnFiveMinutes() {
        targets.set(PendingScreen.UsageAccess)
        now = PendingTargets.TTL_MS - 1
        targets.set(PendingScreen.Overlay)
        now = PendingTargets.TTL_MS + 100
        assertEquals(PendingScreen.Overlay, targets.take())
    }

    @Test fun clearDropsTheTarget() {
        targets.set(PendingScreen.ApprovedApps)
        targets.clear()
        assertEquals(PendingScreen.None, targets.take())
    }

    @Test fun onlyAndroidScreensOpenAGuardWindow() {
        assertEquals(GuardPass.Kind.Accessibility, PendingScreen.Accessibility.passKind)
        assertEquals(GuardPass.ACCESSIBILITY_MS, PendingScreen.Accessibility.passMs)
        assertEquals(GuardPass.Kind.UsageAccess, PendingScreen.UsageAccess.passKind)
        assertEquals(GuardPass.USAGE_MS, PendingScreen.UsageAccess.passMs)
        for (s in listOf(PendingScreen.None, PendingScreen.ApprovedApps)) {
            assertNull("$s", s.passKind)
            assertEquals("$s", 0L, s.passMs)
        }
    }

    @Test fun theApprovedListOpensOnTheAppThatWasClosed() {
        targets.set(PendingScreen.ApprovedApps, "Calculator")
        assertEquals(PendingScreen.ApprovedApps, targets.take())
        assertEquals("Calculator", targets.takenApp)
        // Asked again with nothing pending: the old name is not used a second time.
        targets.take()
        assertNull(targets.takenApp)
    }

    @Test fun anAppNameTooOldOrForAnotherScreenIsDropped() {
        targets.set(PendingScreen.ApprovedApps, "Calculator")
        now += PendingTargets.TTL_MS + 1
        targets.take()
        assertNull(targets.takenApp)
        targets.set(PendingScreen.Overlay, "Calculator")
        targets.take()
        assertNull(targets.takenApp)
    }
}
