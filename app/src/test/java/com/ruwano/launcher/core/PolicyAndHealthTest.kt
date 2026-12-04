package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PolicyAndHealthTest {
    private val app = AppRule("com.example.app", allowed = true)
    private val now = 1_000L

    @Test fun phoneCameraAndSettingsFollowTheRulesButSkipTheGate() {
        val hidden = AppRule("dialer", essential = true, hidden = true)
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.SelfLock, hidden, gateHealthy = true, nowMs = now))
        val paused = AppRule("dialer", essential = true, allowed = true, pausedUntilMs = now + 10)
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Guardian, paused, gateHealthy = true, nowMs = now))
        val notApproved = AppRule("dialer", essential = true, allowed = false)
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Guardian, notApproved, gateHealthy = true, nowMs = now))
        // A filter that is down does not close the phone.
        val approved = AppRule("dialer", essential = true, allowed = true)
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, approved, gateHealthy = false, nowMs = now))
    }

    @Test fun guardianHidesNonAllowlisted() {
        val a = AppRule("x", allowed = false)
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Guardian, a, true, now))
    }

    @Test fun selfLockShowsFullList() {
        val a = AppRule("x", allowed = false)
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.SelfLock, a, true, now))
    }

    @Test fun gateClosesGuardianAppsWhenUnhealthy() {
        assertEquals(Decision.GateClosed, AccessPolicy.decide(Mode.Guardian, app, false, now))
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, app, true, now))
    }

    @Test fun selfLockIgnoresGate() {
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.SelfLock, app, false, now))
    }

    @Test fun pausedAppShowsPauseUntilExpiry() {
        val p = app.copy(pausedUntilMs = now + 500)
        assertEquals(Decision.ShowPause, AccessPolicy.decide(Mode.Guardian, p, true, now))
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, p, true, now + 500))
    }

    @Test fun hiddenBeatsEverythingForNonEssentials() {
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.SelfLock, app.copy(hidden = true), true, now))
    }

    // Owner's test of 0.6.9: an app hidden in Self-lock stayed hidden in Guardian mode after the guardian
    // approved it, until it was shown again from Self-lock. In Guardian mode the Approved list alone decides.
    @Test fun guardianApprovalShowsAnAppHiddenInSelfLock() {
        val hiddenInSelfLock = app.copy(hidden = true)
        assertEquals(Decision.Open, AccessPolicy.decide(Mode.Guardian, hiddenInSelfLock, true, now))
        assertEquals(Decision.Hidden, AccessPolicy.decide(Mode.Guardian, hiddenInSelfLock.copy(allowed = false), true, now))
    }

    @Test fun guardianStillPausesAndGatesAnAppHiddenInSelfLock() {
        val hiddenInSelfLock = app.copy(hidden = true)
        assertEquals(Decision.GateClosed, AccessPolicy.decide(Mode.Guardian, hiddenInSelfLock, false, now))
        assertEquals(
            Decision.ShowPause,
            AccessPolicy.decide(Mode.Guardian, hiddenInSelfLock.copy(pausedUntilMs = now + 500), true, now),
        )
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

    @Test fun guardianNeedsPinSelfLockDoesNot() {
        assertEquals(
            ProtectionStatus.NeedsAttention(listOf(Reason.PinNotSet)),
            ProtectionHealth.evaluate(inputs(pin = false)),
        )
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(inputs(mode = Mode.SelfLock, pin = false)))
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

    @Test fun guardianWithoutUninstallProtectionIsNotActive() {
        val i = inputs(mode = Mode.Guardian).copy(uninstallGuardOn = false)
        assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.UninstallUnprotected)), ProtectionHealth.evaluate(i))
        // Self-lock does not need it.
        assertEquals(ProtectionStatus.Active, ProtectionHealth.evaluate(inputs(mode = Mode.SelfLock).copy(uninstallGuardOn = false)))
    }

    @Test fun aWatcherWhosePermissionWasTakenIsSaidInEveryMode() {
        for (m in Mode.values()) {
            val i = inputs(mode = m).copy(watcherLost = true)
            assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.WatcherPermissionLost)), ProtectionHealth.evaluate(i))
        }
    }
}
