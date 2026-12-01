package com.ruwano.launcher.core

/**
 * Quiet notifications: an app that is not available right now (hidden, not approved, paused, closed, or closed by the
 * gate) should not reach the person through its notifications either. Pure, so it is unit-tested.
 */
object NotificationQuiet {
    /**
     * True when the notification of [pkg] should be removed. Never for Ruwano itself, for an app Ruwano does not
     * list (system parts such as the dialer of an incoming call or Android's own warnings), for an essential app,
     * or for a call.
     */
    fun silence(
        pkg: String,
        isCall: Boolean,
        ownPackage: String,
        app: AppInfo?,
        prefs: AppPrefs,
        mode: Mode,
        gateHealthy: Boolean,
        nowMs: Long,
    ): Boolean {
        if (!prefs.quietNotifications || isCall || pkg == ownPackage) return false
        if (app == null || app.essential) return false
        return AppVisibility.decide(app, prefs, mode, gateHealthy, nowMs) != Decision.Open
    }
}
