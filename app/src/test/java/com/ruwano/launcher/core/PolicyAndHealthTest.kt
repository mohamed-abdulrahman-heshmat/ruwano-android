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

    @Test fun aWatcherWhosePermissionWasTakenIsSaidInEveryMode() {
        for (m in Mode.values()) {
            val i = inputs(mode = m).copy(watcherLost = true)
            assertEquals(ProtectionStatus.NeedsAttention(listOf(Reason.WatcherPermissionLost)), ProtectionHealth.evaluate(i))
        }
    }
}
