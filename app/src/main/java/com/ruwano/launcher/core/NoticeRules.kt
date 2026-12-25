package com.ruwano.launcher.core

/** What Android lets Ruwano show, read now: the app's notifications, then each kind (its channel, or any of its channels). */
data class NoticeAccess(
    val app: Boolean,
    val reminders: Boolean,
    val alerts: Boolean,
    /** The notice of a running protection shows now: a service holds it up and Android allows it. */
    val protectionNotice: Boolean = false,
)

/**
 * Ruwano's own notifications (owner, 2026-12-25). The switch is on only when a notice can really come: the saved choice, the
 * app's notifications and the channels in Android all allow it. The saved choice is kept while Android has them off, so it
 * comes back with them. The notice of a running protection service has no switch here: only Android can hide it.
 */
object NoticeRules {
    fun ownOn(saved: Boolean, access: NoticeAccess): Boolean = saved && access.app && access.reminders && access.alerts

    fun alertsOn(saved: Boolean, access: NoticeAccess): Boolean = saved && access.app && access.alerts

    /**
     * The alerts were turned off in Android since the last look: worth a line in the guardian's activity log. [before] is
     * null on the first look ever: a phone where they were never allowed did not have them turned off.
     */
    fun turnedOffInAndroid(before: Boolean?, access: NoticeAccess): Boolean = before == true && !(access.app && access.alerts)
}
