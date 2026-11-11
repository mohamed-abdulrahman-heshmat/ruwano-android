package com.ruwano.launcher.core

/** Per-app facts the policy needs. Times are wall-clock epoch milliseconds. */
data class AppRule(
    val packageName: String,
    val essential: Boolean = false,
    val allowed: Boolean = false, // Guardian allowlist
    val hidden: Boolean = false,
    val pausedUntilMs: Long? = null,
)

enum class Decision { Open, ShowPause, Hidden, GateClosed }

/**
 * The Guardian gate (brief D-09) closes non-essential apps while the DNS filter is down. The DNS filter is
 * opt-in (finding P5), so the gate applies only when the guardian switched it on; otherwise an opt-in
 * feature would silently close every app.
 */
object Gate {
    fun healthy(dnsWanted: Boolean, vpnRunning: Boolean): Boolean = !dnsWanted || vpnRunning
}

/** Seam 1 of the brief: (mode, app, gate state, now) to what happens when the app is opened. */
object AccessPolicy {
    fun decide(mode: Mode, app: AppRule, gateHealthy: Boolean, nowMs: Long): Decision {
        if (app.essential) return Decision.Open // essentials are never hidden or paused
        if (app.hidden) return Decision.Hidden
        if (mode == Mode.Guardian) {
            if (!app.allowed) return Decision.Hidden
            if (!gateHealthy) return Decision.GateClosed
        }
        val until = app.pausedUntilMs
        if (until != null && nowMs < until) return Decision.ShowPause
        return Decision.Open
    }
}
