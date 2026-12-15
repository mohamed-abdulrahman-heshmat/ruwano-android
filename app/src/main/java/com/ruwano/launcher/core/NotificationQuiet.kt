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
     * @param unlistedUserApp [pkg] has no icon in the launcher and was installed by the person (not a system part).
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
        unlistedUserApp: Boolean = false,
    ): Boolean {
        if (!prefs.quietNotifications || isCall || pkg == ownPackage) return false
        // An app the person installed with no icon here: quiet when the app watcher closes it too (a break, bedtime,
        // Guardian mode), so a hidden-icon chat app cannot be used from the shade (council review, 2026-12-15).
        if (app == null) return unlistedUserApp && (((prefs.stepAwayActive(nowMs) || bedtimeNow) && !isAlarm) || mode == Mode.Guardian)
        if (timeUsedUp) return true
        // A break quiets every app like bedtime, Phone and Camera too (owner, 2026-12-11); a call is never quieted.
        if ((prefs.stepAwayActive(nowMs) || bedtimeNow) && !isAlarm) return true
        return AppVisibility.decide(app, prefs, mode, gateHealthy, nowMs) != Decision.Open
    }
}
