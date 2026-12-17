package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PolicyAndHealthTest {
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

    // ---- protection health ----
    private fun inputs(
        mode: Mode = Mode.Guardian,
        home: Boolean? = true,
        vpn: VpnState = VpnState.Running,
        resolver: Boolean? = true,
        pin: Boolean = true,
    ) = HealthInputs(mode, home, vpn, resolver, pin, lookupsReachFilter = true)

    @Test fun aRunningFilterWhoseBypassCheckDidNotRunIsChecking() {
        val i = inputs().copy(lookupsReachFilter = null)
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(i))
    }

    @Test fun activeOnlyWhenEverythingVerified() {
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(inputs()))
    }

    @Test fun unknownIsCheckingNeverActive() {
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(inputs(home = null)))
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(inputs(resolver = null)))
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(inputs(vpn = VpnState.Unknown)))
    }

    @Test fun failureBeatsUnknown() {
        val s = ProtectionHealth.evaluate(inputs(home = false, resolver = null))
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.NotDefaultHome)), s)
    }

    @Test fun revokedVpnNeedsAttention() {
        val s = ProtectionHealth.evaluate(inputs(vpn = VpnState.Revoked))
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.VpnRevoked)), s)
    }

    @Test fun reasonsAreAllListed() {
        val s = ProtectionHealth.evaluate(inputs(home = false, vpn = VpnState.NotConsented, resolver = false, pin = false))
        assertEquals(
            ProtectionStatus.NeedsAttention(
                listOf(Reason.NotDefaultHome, Reason.VpnNotConsented, Reason.ResolverUnreachable, Reason.PinNotSet),
            ),
            s,
        )
    }

    /** A tunnel that runs is not a filter that works while the phone's lookups go around it. */
    @Test fun lookupsAroundTheFilterAreNeverActive() {
        val bypassed = inputs().copy(lookupsReachFilter = false)
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.LookupsBypassFilter)), ProtectionHealth.evaluate(bypassed))
        // The filter is opt-in: with it off, how the phone looks names up is the person's own choice.
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(bypassed.copy(dnsWanted = false)))
        // Not checked yet is Checking (never Active without a real check, as the filter card says); checked and fine is Active.
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(inputs().copy(lookupsReachFilter = null)))
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(inputs().copy(lookupsReachFilter = true)))
        // A stopped tunnel is its own problem, not a bypass.
        val stopped = inputs(vpn = VpnState.Stopped).copy(lookupsReachFilter = false)
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.VpnStopped)), ProtectionHealth.evaluate(stopped))
    }

    @Test fun guardianModeWithoutUninstallProtectionNeedsAttention() {
        val i = inputs().copy(uninstallGuardOn = false)
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.UninstallUnprotected)), ProtectionHealth.evaluate(i))
    }

    @Test fun everyGuardianGapIsListedInOrder() {
        val i = inputs(pin = false).copy(guardOn = false, uninstallGuardOn = false, watcherLost = true)
        assertEquals(
            ProtectionStatus.NeedsAttention(
                listOf(Reason.PinNotSet, Reason.LockPartial, Reason.UninstallUnprotected, Reason.WatcherPermissionLost),
            ),
            ProtectionHealth.evaluate(i),
        )
    }

    @Test fun theTrialNeedsNoPinGuardOrUninstallProtection() {
        val trial = inputs(mode = Mode.Test, pin = false).copy(guardOn = false, uninstallGuardOn = false)
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(trial))
        // An unchecked guard is Checking only where the mode needs the guard.
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(trial.copy(guardOn = null)))
        assertEquals(ProtectionStatus.Checking, ProtectionHealth.evaluate(inputs().copy(guardOn = null)))
    }

    @Test fun withTheFilterOffItsUncheckedPartsDoNotHoldBackActive() {
        val off = inputs(vpn = VpnState.Unknown, resolver = null).copy(dnsWanted = false, lookupsReachFilter = null)
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(off))
        // A resolver that fails counts only while the filter is wanted.
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(off.copy(resolverReachable = false)))
    }

    @Test fun aStoppedTunnelAndAnUnreachableResolverAreBothListed() {
        val i = inputs(vpn = VpnState.Stopped, resolver = false)
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.VpnStopped, Reason.ResolverUnreachable)), ProtectionHealth.evaluate(i))
    }

    @Test fun aWatcherWhosePermissionWasTakenIsSaidInEveryMode() {
        for (m in Mode.values()) {
            val i = inputs(mode = m).copy(watcherLost = true)
            assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.WatcherPermissionLost)), ProtectionHealth.evaluate(i))
        }
    }
}
