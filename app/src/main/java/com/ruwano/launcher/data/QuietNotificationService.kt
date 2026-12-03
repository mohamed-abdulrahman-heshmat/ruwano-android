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
import com.ruwano.launcher.core.NotificationQuiet

/**
 * Quiet notifications (opt-in, General settings). Android hands every new notification to this listener; Ruwano looks
 * only at which app posted it and whether it is a call, and removes it when that app is not available right now. It
 * never reads the title or text, and stores and sends nothing.
 */
class QuietNotificationService : NotificationListenerService() {
    // The callbacks run on the main thread, which is also the home screen's: the check runs here instead, one at a
    // time, and never throws (an error in a service would take the launcher, the filter and the guard down with it).
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ruwano-quiet") }

    override fun onListenerConnected() {
        // Notifications that arrived before the switch was turned on, or while the listener was not bound.
        val active = runCatching { activeNotifications?.toList() }.getOrNull() ?: return
        active.forEach(::later)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let(::later)
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun later(sbn: StatusBarNotification) {
        runCatching { worker.execute { runCatching { check(sbn) } } }
    }

    @Volatile private var ownList: List<com.ruwano.launcher.core.AppInfo>? = null

    private fun check(sbn: StatusBarNotification) {
        AppPrefsStore.init(this)
        val prefs = AppPrefsStore.prefs.value
        if (!prefs.quietNotifications) return
        // Loaded once for this service when the app list is not in memory (the listener runs without the UI): a burst of
        // chat notifications scanned every installed app once per notification.
        val apps = AppCatalog.apps.value.ifEmpty { ownList ?: AppRepository.loadApps(this).also { ownList = it } }
        val app = apps.firstOrNull { it.packageName == sbn.packageName }
        val mode = LockEngineProvider.get(applicationContext).mode ?: Mode.SelfLock
        val gate = Gate.healthy(prefs.dnsEnabled, VpnStatus.running.value, VpnStatus.lookupsReachFilter.value == false)
        val isCall = sbn.notification?.category == Notification.CATEGORY_CALL
        val now = WaitClock.now(this)
        val limit = prefs.limitFor(sbn.packageName, now)
        val usedUp = limit != null && UsageToday.usedMs(this, sbn.packageName) >= limit * MS_PER_MINUTE
        if (NotificationQuiet.silence(sbn.packageName, isCall, packageName, app, prefs, mode, gate, now, usedUp)) {
            runCatching { cancelNotification(sbn.key) }
        }
    }

    companion object {
        private const val MS_PER_MINUTE = 60_000L

        /** True when the person allowed Notification access for Ruwano in Android settings. */
        fun hasAccess(c: Context): Boolean {
            val me = ComponentName(c, QuietNotificationService::class.java).flattenToString()
            val list = Settings.Secure.getString(c.contentResolver, "enabled_notification_listeners") ?: return false
            return list.split(':').any { it == me }
        }
    }
}
