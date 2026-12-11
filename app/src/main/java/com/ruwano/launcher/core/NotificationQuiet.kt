package com.ruwano.launcher.core

/**
 * Quiet notifications: an app that is not available right now (hidden, not approved, paused, closed, or closed by the
 * gate) should not reach the person through its notifications either. Pure, so it is unit-tested.
 */
object NotificationQuiet {
    /**
     * True when the notification of [pkg] should be removed. Never for Ruwano itself, for an app Ruwano does not
     * list (system parts such as the dialer of an incoming call or Android's own warnings), or for a call. Phone,
     * Camera and Settings are apps like any other (owner, 2026-11-25), so they are quieted when they are not
     * available; a call itself always comes through. An app whose daily time is used up, and every app
     * during a break ([AppPrefs.stepAwayActive]), are quiet too (audit U18).
     *
     * @param timeUsedUp today's time of [pkg] is used up.
     * @param isAlarm the notification is an alarm's: a break and bedtime leave it, so the alarm can be stopped; the
     * app's own rules (hidden, paused, time used up) still apply.
     */
    @Suppress("LongParameterList")
    fun silence(
        pkg: String,
        isCall: Boolean,
        ownPackage: String,
        app: AppInfo?,
        prefs: AppPrefs,
        mode: Mode,
        gateHealthy: Boolean,
        nowMs: Long,
        timeUsedUp: Boolean = false,
        bedtimeNow: Boolean = false,
        isAlarm: Boolean = false,
    ): Boolean {
        if (!prefs.quietNotifications || isCall || pkg == ownPackage) return false
        if (app == null) return false
        if (timeUsedUp) return true
        // A break quiets every app like bedtime, Phone and Camera too (owner, 2026-12-11); a call is never quieted.
        if ((prefs.stepAwayActive(nowMs) || bedtimeNow) && !isAlarm) return true
        return AppVisibility.decide(app, prefs, mode, gateHealthy, nowMs) != Decision.Open
    }
}
