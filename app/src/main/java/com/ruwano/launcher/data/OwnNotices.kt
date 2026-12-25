package com.ruwano.launcher.data

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.ruwano.launcher.core.ActivityKind
import com.ruwano.launcher.core.NoticeAccess
import com.ruwano.launcher.core.NoticeRules

/** Ruwano's own notifications as Android has them now, and the pages of Android where they are changed ([NoticeRules]). */
object OwnNotices {
    private const val FILE = "ruwano_notices"
    private const val KEY_ALERTS_SEEN = "alerts_allowed_seen"

    /** The channels of the "Reminders" switch. */
    private val REMINDER_CHANNELS = listOf(TestModeReminder.CHANNEL, UsageToday.CHANNEL, COVER_REMIND_CHANNEL)

    private fun manager(c: Context) = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    /** A channel not made yet counts as allowed: Android makes it on, and only the person turns it off. */
    internal fun channelAllowed(c: Context, id: String): Boolean {
        val channel = runCatching { manager(c).getNotificationChannel(id) }.getOrNull()
        return channel == null || channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun access(c: Context) = NoticeAccess(
        // On Android 13 and newer this is the permission too.
        app = androidx.core.app.NotificationManagerCompat.from(c).areNotificationsEnabled(),
        reminders = REMINDER_CHANNELS.any { channelAllowed(c, it) },
        alerts = channelAllowed(c, ALERT_CHANNEL),
        protectionNotice = channelAllowed(c, PROTECTION_CHANNEL),
    )

    /** The person's own choice, whatever Android says. */
    fun alertsWanted(c: Context): Boolean {
        AppPrefsStore.init(c)
        return AppPrefsStore.prefs.value.protectionAlerts
    }

    /** Off also takes away an alert that is showing. The notice of a running service is never touched here. */
    fun setAlerts(c: Context, on: Boolean) {
        AppPrefsStore.update { it.setProtectionAlerts(on) }
        if (on) return
        val app = c.applicationContext
        FilterOffAlert.clear(app)
        clearGuardOffNotice(app)
        clearWatcherLostNotice(app)
        clearCoverOffNotice(app)
    }

    fun setReminders(c: Context, on: Boolean) {
        AppPrefsStore.update { it.setOwnReminders(on) }
        if (!on) clearCoverRemindNotice(c.applicationContext)
    }

    /** Android's page for all of Ruwano's notifications. */
    fun appPage(c: Context): List<Intent> =
        listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))

    /** Android's page for the alerts. The channel is made first: Android shows no page for one it does not know. */
    fun alertsPage(c: Context): List<Intent> {
        runCatching { manager(c).createNotificationChannel(alertChannel(c)) }
        return channelPage(c, ALERT_CHANNEL)
    }

    /** Android's page for the quiet notice of a running protection service. */
    fun protectionPage(c: Context): List<Intent> {
        runCatching { ensureProtectionChannel(c) }
        return channelPage(c, PROTECTION_CHANNEL)
    }

    private fun channelPage(c: Context, id: String): List<Intent> = listOf(
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, id),
    ) + appPage(c)

    /**
     * Writes in the activity log that the alerts were turned off in Android, once each time. The PIN guards Ruwano's own
     * switches only, so this is how the guardian finds out. Seen when Ruwano looks (its checks run every 15 minutes), not
     * at the moment it happens.
     */
    @Synchronized
    fun noteAndroidState(c: Context) {
        val sp = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val before = if (sp.contains(KEY_ALERTS_SEEN)) sp.getBoolean(KEY_ALERTS_SEEN, false) else null
        val access = access(c)
        val now = access.app && access.alerts
        if (NoticeRules.turnedOffInAndroid(before, access)) ActivityStore.record(c, ActivityKind.AlertsOff)
        if (before != now) sp.edit().putBoolean(KEY_ALERTS_SEEN, now).apply()
    }
}
