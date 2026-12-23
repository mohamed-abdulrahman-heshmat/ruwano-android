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

    /**
     * How long the notification of an app that is closed only for a while is set aside, so that it is there when the app
     * opens again; null when it is removed instead. A message that came while an app was paused for an hour, or after its
     * time was up, was gone for good (council, 2026-12-23). Longer than a day is old news: removed, as for a hidden app.
     *
     * @param opensOtherwise nothing else closes the app: not hidden, approved, the gate open.
     * @param pausedLeftMs the rest of its pause; 0 when none runs.
     * @param limitLeftMs the time until its daily time starts again; 0 when it is not used up.
     * @param holdLeftMs the rest of a break or bedtime; 0 when none runs.
     */
    fun setAsideMs(opensOtherwise: Boolean, pausedLeftMs: Long, limitLeftMs: Long, holdLeftMs: Long): Long? =
        maxOf(pausedLeftMs, limitLeftMs, holdLeftMs).takeIf { opensOtherwise && it in 1..MAX_ASIDE_MS }

    private const val MAX_ASIDE_MS = 24 * 3_600_000L
}
