package com.ruwano.launcher.core

enum class Mode { Guardian, SelfLock }

/** Per-app facts the policy needs. Times are on the monotonic clock (see [Clock]). */
data class AppRule(
    val packageName: String,
    val essential: Boolean = false,
    val allowed: Boolean = false, // Guardian allowlist
    val hidden: Boolean = false,
    val pausedUntilMs: Long? = null,
)

enum class Decision { Open, ShowPause, Hidden, GateClosed }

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
