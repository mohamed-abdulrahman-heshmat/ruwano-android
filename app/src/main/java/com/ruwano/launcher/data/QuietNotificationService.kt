package com.ruwano.launcher.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.core.Gate
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.NoticeTraits
import com.ruwano.launcher.core.NotificationQuiet

/**
 * Ruwano's Notification access (asked for when the person turns "Other apps' notifications" off). Android hands every new
 * notification to this listener; Ruwano looks only at which app posted it and what kind it is, such as a call. It removes it when
 * the person turned other apps' notifications off, or when that app is not available right now. It never reads the title or text,
 * and stores and sends nothing.
 */
class QuietNotificationService : NotificationListenerService() {
    // The callbacks run on the main thread, which is also the home screen's: the check runs here instead, one at a
    // time, and never throws (an error in a service would take the launcher, the filter and the guard down with it).
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ruwano-quiet") }

    override fun onListenerConnected() {
        connected = this
        // Notifications that arrived before the switch was turned on, or while the listener was not bound.
        checkShowing()
    }

    private fun checkShowing() {
        val active = runCatching { activeNotifications?.toList() }.getOrNull() ?: return
        active.forEach(::later)
    }

    override fun onListenerDisconnected() {
        connected = null
        // Some phones unbind a listener and never bind it again: asked back while the access is there (council review).
        if (hasAccess(this)) {
            runCatching { requestRebind(ComponentName(this, QuietNotificationService::class.java)) }
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let(::later)
    }

    override fun onDestroy() {
        if (connected === this) connected = null
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun later(sbn: StatusBarNotification) {
        runCatching {
            worker.execute {
                // Logged, not silent: a check that keeps failing lets every notice through, and the log is the only sign.
                // The kind of failure only: the message could name the app (no app names in the log).
                runCatching { check(sbn) }.onFailure { android.util.Log.w(TAG, "Notification check failed: " + it.javaClass.simpleName) }
            }
        }
    }

    @Volatile private var ownList: List<com.ruwano.launcher.core.AppInfo>? = null

    private fun check(sbn: StatusBarNotification) {
        AppPrefsStore.init(this)
        val prefs = AppPrefsStore.prefs.value
        // First, and also while all protection is off: removed for good, never set aside.
        if (turnedOff(sbn, prefs)) {
            runCatching { cancelNotification(sbn.key) }
            return
        }
        if (nothingClosed()) return
        val app = appOf(sbn.packageName)
        val mode = LockEngineProvider.get(applicationContext).mode ?: Mode.Test
        val gate = Gate.healthy(prefs.dnsEnabled, VpnStatus.running.value, VpnStatus.lookupsReachFilter.value == false)
        val isCall = sbn.notification?.category == Notification.CATEGORY_CALL
        val now = WaitClock.now(this)
        val limit = prefs.dailyLimitMin[sbn.packageName]
        val usedUp = limit != null && UsageToday.usedMs(this, sbn.packageName) >= limit * MS_PER_MINUTE
        // An alarm's notification stays at night and in a break (it is how the alarm is stopped), but a hidden or
        // paused app's "alarm" is still quiet, as by day (council review).
        val isAlarm = sbn.notification?.category == Notification.CATEGORY_ALARM
        val unlisted = app == null && isUnlistedUserApp(sbn.packageName)
        val bedtime = BedtimeNow.active(this)
        if (!NotificationQuiet.silence(sbn.packageName, isCall, packageName, app, prefs, mode, gate, now, usedUp, bedtime, isAlarm, unlisted)) return
        val byGateOnly = !gate &&
            !NotificationQuiet.silence(sbn.packageName, isCall, packageName, app, prefs, mode, true, now, usedUp, bedtime, isAlarm, unlisted)
        if (byGateOnly) {
            // Closed only because the filter is down. Right after a start the filter is still coming up: a message removed
            // then was gone for good. And later it is set aside for a while, not removed, so it comes back once the
            // filter runs again (Android posts it again when the time is over, and it is checked once more).
            val sinceStart = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
            if (sinceStart < START_GRACE_MS) return
            runCatching { snoozeNotification(sbn.key, GATE_SNOOZE_MS) }
            return
        }
        // Closed only because a break or bedtime holds every app: set aside until it ends, not removed, so a missed call
        // or a reminder is there afterwards (council review). Android posts it again then, and it is checked once more.
        val heldLeft = maxOf(
            if (prefs.stepAwayActive(now)) leftOf(prefs.stepAwayUntil, now) else 0L,
            if (bedtime) leftOf(BedtimeNow.endsAtWait(this), now) else 0L,
        )
        // The same for a pause of its own and for a daily time used up, when nothing else closes the app.
        val free = prefs.endStepAway().endPause(sbn.packageName)
        val aside = NotificationQuiet.setAsideMs(
            opensOtherwise =
            !NotificationQuiet.silence(sbn.packageName, isCall, packageName, app, free, mode, gate, now, false, false, isAlarm, unlisted),
            pausedLeftMs = leftOf(prefs.pausedUntil(sbn.packageName, now), now),
            limitLeftMs = if (usedUp) UsageToday.nextMidnight(this, now) - now else 0L,
            holdLeftMs = heldLeft,
        )
        when {
            aside != null -> runCatching { snoozeNotification(sbn.key, aside) }
            NotificationQuiet.removedForGood(sbn.notification?.category) -> runCatching { cancelNotification(sbn.key) }
        }
    }

    // Loaded once for this service when the app list is not in memory (the listener runs without the UI): a burst of
    // chat notifications scanned every installed app once per notification.
    private fun appOf(pkg: String): com.ruwano.launcher.core.AppInfo? {
        val apps = AppCatalog.apps.value.ifEmpty { ownList ?: AppRepository.loadApps(this).also { ownList = it } }
        return apps.firstOrNull { it.packageName == pkg }
    }

    /** "Other apps' notifications" is off, and this one goes. A work profile's app is another user's: left alone. */
    private fun turnedOff(sbn: StatusBarNotification, prefs: com.ruwano.launcher.core.AppPrefs): Boolean {
        if (prefs.otherNotices || sbn.user != android.os.Process.myUserHandle()) return false
        val isApp = appOf(sbn.packageName) != null || isUnlistedUserApp(sbn.packageName)
        if (!NotificationQuiet.turnedOff(sbn.packageName, packageName, prefs, traits(sbn), isApp)) return false
        if (!isSummary(sbn)) return true
        // Not known what else is in the group: the summary stays.
        val group = runCatching { activeNotifications?.filter { it.groupKey == sbn.groupKey && !isSummary(it) } }.getOrNull() ?: return false
        return NotificationQuiet.summaryGoes(group.map(::traits))
    }

    private fun isSummary(sbn: StatusBarNotification): Boolean = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun traits(sbn: StatusBarNotification) = NoticeTraits(
        category = sbn.notification.category,
        fullScreen = sbn.notification.fullScreenIntent != null,
        ongoing = sbn.isOngoing || sbn.notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
    )

    /** Protection is turned off: nothing is closed, so nothing is quieted either. */
    private fun nothingClosed(): Boolean = LockEngineProvider.get(applicationContext).mode == null && ProtectionOff.on(applicationContext)

    private fun leftOf(untilMs: Long?, nowMs: Long): Long = (untilMs ?: nowMs) - nowMs

    companion object {
        private const val MS_PER_MINUTE = 60_000L

        /** After the process starts, the filter's own start: notices are not touched for being closed by the gate. */
        private const val START_GRACE_MS = 30_000L

        /** How long a notice closed by the gate is set aside before Android shows it again (and it is checked again). */
        private const val GATE_SNOOZE_MS = 10 * 60_000L

        /** The listener Android has bound now; null while it is not. */
        @Volatile private var connected: QuietNotificationService? = null

        /**
         * Looks again at what already shows, after a switch changed: Android calls the listener for new notifications only,
         * so the ones in the shade stayed and the switch seemed to do nothing (owner, 2026-12-25). When the listener is not
         * bound, although the access is there (seen on some phones after an update), Android is asked to bind it; it looks
         * then.
         */
        fun refresh(c: Context) {
            if (!hasAccess(c)) return
            connected?.checkShowing()
                ?: runCatching { requestRebind(ComponentName(c, QuietNotificationService::class.java)) }
        }

        /** True when the person allowed Notification access for Ruwano in Android settings. */
        fun hasAccess(c: Context): Boolean {
            val me = ComponentName(c, QuietNotificationService::class.java).flattenToString()
            val list = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            return list.split(':').any { it == me }
        }
    }
}
