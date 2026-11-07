package com.ruwano.launcher.core

enum class VpnState { Running, Revoked, NotConsented, Stopped, Unknown }

enum class Reason { NotDefaultHome, VpnRevoked, VpnNotConsented, VpnStopped, ResolverUnreachable, PinNotSet }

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
)

/** Seam 4 of the brief. */
object ProtectionHealth {
    fun evaluate(i: HealthInputs): ProtectionStatus {
        val reasons = buildList {
            if (i.isDefaultHome == false) add(Reason.NotDefaultHome)
            when (i.vpn) {
                VpnState.Revoked -> add(Reason.VpnRevoked)
                VpnState.NotConsented -> add(Reason.VpnNotConsented)
                VpnState.Stopped -> add(Reason.VpnStopped)
                else -> {}
            }
            if (i.resolverReachable == false) add(Reason.ResolverUnreachable)
            if (i.mode == Mode.Guardian && !i.pinSet) add(Reason.PinNotSet)
        }
        if (reasons.isNotEmpty()) return ProtectionStatus.NeedsAttention(reasons)
        val unknown = i.isDefaultHome == null || i.resolverReachable == null || i.vpn == VpnState.Unknown
        return if (unknown) ProtectionStatus.Checking else ProtectionStatus.Active
    }
}
