package com.ruwano.launcher.core

/** What Android lets Ruwano show, read now: the app's notifications, then each kind (its channel, or any of its channels). */
data class NoticeAccess(val app: Boolean, val reminders: Boolean, val alerts: Boolean, val protectionNotice: Boolean)

/** What a tap on one of Ruwano's notification switches does. */
enum class NoticeTap {
    /** Saves the choice; nothing else is in the way. */
    Save,

    /** Saves the choice, then opens Android's page: this kind is off there, and only the person can turn it on. */
    SaveAndOpenAndroid,

    /** Asks first: protection could stop and nothing would say so. */
    AskFirst,

    /** Everything is off in Android: the switch cannot be changed. */
    Nothing,
}

/**
 * Ruwano's own notifications (owner, 2026-12-25). A switch is on only when a notice can really come: the saved choice, the
 * app's notifications and the channel in Android all allow it. The saved choice is kept while Android has them off, so it
 * comes back with them. The notice of a running protection service has no switch here: only Android can hide it.
 */
object NoticeRules {
    fun remindersOn(saved: Boolean, access: NoticeAccess): Boolean = saved && access.app && access.reminders

    fun alertsOn(saved: Boolean, access: NoticeAccess): Boolean = saved && access.app && access.alerts

    fun noticeShows(access: NoticeAccess): Boolean = access.app && access.protectionNotice

    /** [channel]: Android allows this kind of notice. [guards]: turning it off can hide that protection stopped. */
    fun tap(turnOn: Boolean, access: NoticeAccess, channel: Boolean, guards: Boolean): NoticeTap = when {
        !access.app -> NoticeTap.Nothing
        !turnOn -> if (guards) NoticeTap.AskFirst else NoticeTap.Save
        channel -> NoticeTap.Save
        else -> NoticeTap.SaveAndOpenAndroid
    }

    /**
     * The alerts were turned off in Android since the last look: worth a line in the guardian's activity log. [before] is
     * null on the first look ever: a phone where they were never allowed did not have them turned off.
     */
    fun turnedOffInAndroid(before: Boolean?, access: NoticeAccess): Boolean = before == true && !(access.app && access.alerts)
}
