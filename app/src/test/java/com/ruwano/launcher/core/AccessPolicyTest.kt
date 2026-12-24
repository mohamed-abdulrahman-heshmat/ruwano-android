package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class AccessPolicyTest {
    private val app = AppRule("com.example.app", allowed = true)
    private val now = 1_000L

    @Test fun guardianHidesNonAllowlisted() {
        val a = AppRule("x", allowed = false)
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Guardian, a, true, now))
    }

    @Test fun gateClosesGuardianAppsWhenUnhealthy() {
        assertEquals(Decision.GateClosed, AccessPolicy.decide(Mode.Guardian, app, false, now))
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, app, true, now))
    }

    @Test fun pausedAppShowsPauseUntilExpiry() {
        val p = app.copy(pausedUntilMs = now + 500)
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Guardian, p, true, now))
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, p, true, now + 500))
    }

    @Test fun aClosedAppIsHiddenInEveryModeEvenWhenApprovedOrEssential() {
        val closed = AppRule("x", essential = true, allowed = true, closed = true)
        for (m in Mode.entries) {
            for (gate in listOf(true, false)) assertEquals("$m $gate", Decision.Hidden, AccessPolicy.decide(m, closed, gate, now))
        }
    }

    @Test fun hidingCountsOnlyOutsideGuardianMode() {
        // In Guardian mode the approved list decides; an old "hidden" mark must not hide an approved app.
        val hidden = app.copy(hidden = true)
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, hidden, true, now))
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Test, hidden, true, now))
    }

    @Test fun theTrialIgnoresTheApprovedListAndTheGate() {
        val notApproved = AppRule("x", allowed = false)
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Test, notApproved, false, now))
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Test, notApproved.copy(pausedUntilMs = now + 1), false, now))
    }

    @Test fun theGateLeavesEssentialApprovedAppsOpen() {
        val phone = AppRule("phone", essential = true, allowed = true)
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, phone, false, now))
        // Essential is not approved: Phone left off the list stays hidden (owner, 2026-11-25).
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Guardian, phone.copy(allowed = false), false, now))
        // A pause still holds an essential app while the gate is down.
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Guardian, phone.copy(pausedUntilMs = now + 1), false, now))
    }

    @Test fun anAppOffTheListIsHiddenNotGateClosed() {
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Guardian, AppRule("x", allowed = false), false, now))
        // The gate is checked before a pause: a paused app reads as closed by the gate while the filter is down.
        assertEquals(Decision.GateClosed, AccessPolicy.decide(Mode.Guardian, app.copy(pausedUntilMs = now + 1), false, now))
    }
}
