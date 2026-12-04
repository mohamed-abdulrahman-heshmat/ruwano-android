package com.ruwano.launcher.core

enum class VpnState { Running, Revoked, NotConsented, Stopped, Unknown }

enum class Reason {
    NotDefaultHome,
    VpnRevoked,
    VpnNotConsented,
    VpnStopped,
    ResolverUnreachable,

    /** The filter runs, but the phone's lookups go around it (Android's Private DNS, another app). */
    LookupsBypassFilter,
    PinNotSet,

    /** Guardian mode without the Settings guard: blocked apps still open, and apps still install, from inside other apps (P2, P3). */
    LockPartial,

    /** Guardian mode without uninstall protection (device admin): Android's app page can stop, clear or remove Ruwano. */
    UninstallUnprotected,

    /** The app watcher is wanted but a permission it needs was taken away in Android settings. */
    WatcherPermissionLost,
}

sealed interface ProtectionStatus {
    data object Active : ProtectionStatus
    data object Checking : ProtectionStatus
    data class NeedsAttention(val reasons: List<Reason>) : ProtectionStatus
}

/** `null` means "not checked yet". Active is returned only when every check really passed. */
data class HealthInputs(
    val mode: Mode,
    val isDefaultHome: Boolean?,
    val vpn: VpnState,
    val resolverReachable: Boolean?,
    val pinSet: Boolean,
    /** The DNS filter is opt-in (P5): when it is off, the tunnel and resolver are not checked. */
    val dnsWanted: Boolean = true,
    /** Settings guard on; `null` means not checked yet. Only Guardian mode needs it. */
    val guardOn: Boolean? = true,
    /** The real check that lookups reach the running filter; `null` means not checked. */
    val lookupsReachFilter: Boolean? = null,
    /** Uninstall protection (device admin or owner) on. Only Guardian mode needs it. */
    val uninstallGuardOn: Boolean = true,
    /** The app watcher is wanted but cannot run: a permission was taken away. */
    val watcherLost: Boolean = false,
)

/** Seam 4 of the brief. */
object ProtectionHealth {
    fun evaluate(i: HealthInputs): ProtectionStatus {
        val reasons = buildList {
            if (i.isDefaultHome == false) add(Reason.NotDefaultHome)
            if (i.dnsWanted) {
                when (i.vpn) {
                    VpnState.Revoked -> add(Reason.VpnRevoked)
                    VpnState.NotConsented -> add(Reason.VpnNotConsented)
                    VpnState.Stopped -> add(Reason.VpnStopped)
                    else -> {}
                }
                if (i.resolverReachable == false) add(Reason.ResolverUnreachable)
                if (i.vpn == VpnState.Running && i.lookupsReachFilter == false) add(Reason.LookupsBypassFilter)
            }
            if (i.mode == Mode.Guardian && !i.pinSet) add(Reason.PinNotSet)
            if (i.mode == Mode.Guardian && i.guardOn == false) add(Reason.LockPartial)
            if (i.mode == Mode.Guardian && !i.uninstallGuardOn) add(Reason.UninstallUnprotected)
            if (i.watcherLost) add(Reason.WatcherPermissionLost)
        }
        if (reasons.isNotEmpty()) return ProtectionStatus.NeedsAttention(reasons)
        val unknown = i.isDefaultHome == null || dnsUnknown(i) || (i.mode == Mode.Guardian && i.guardOn == null)
        return if (unknown) ProtectionStatus.Checking else ProtectionStatus.Active
    }

    /** The filter is wanted and not checked yet. The bypass check has to have run too: "Active" needs a real check. */
    private fun dnsUnknown(i: HealthInputs): Boolean = i.dnsWanted &&
        (i.resolverReachable == null || i.vpn == VpnState.Unknown || (i.vpn == VpnState.Running && i.lookupsReachFilter == null))
}
