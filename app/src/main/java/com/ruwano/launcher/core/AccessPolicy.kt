package com.ruwano.launcher.core

/** Per-app facts the policy needs. Times are wall-clock epoch milliseconds. */
data class AppRule(
    val packageName: String,
    val essential: Boolean = false,
    val allowed: Boolean = false, // Guardian allowlist
    val hidden: Boolean = false,
    /** Closed in every mode, even when approved: an app of [SharingApps]. */
    val closed: Boolean = false,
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

/**
 * Seam 1 of the brief: (mode, app, gate state, now) to what happens when the app is opened.
 *
 * Each mode has one control for what is shown. Self-lock: "Hide" in the app menu, undone on the Hidden apps
 * page. Guardian: the Approved apps list (hiding is not offered there, and the Hidden apps page is not shown).
 * So [AppRule.hidden] counts in Self-lock only. Otherwise an app hidden in Self-lock stayed hidden in Guardian
 * mode after the guardian approved it, and only switching back to Self-lock could show it again.
 */
object AccessPolicy {
    fun decide(mode: Mode, app: AppRule, gateHealthy: Boolean, nowMs: Long): Decision {
        if (app.essential) return Decision.Open // essentials are never hidden or paused
        if (app.closed) return Decision.Hidden
        if (mode != Mode.Guardian && app.hidden) return Decision.Hidden // Delay lock and Test
        if (mode == Mode.Guardian) {
            if (!app.allowed) return Decision.Hidden
            if (!gateHealthy) return Decision.GateClosed
        }
        val until = app.pausedUntilMs
        if (until != null && nowMs < until) return Decision.ShowPause
        return Decision.Open
    }
}
