package com.ruwano.launcher.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.core.app.ServiceCompat

/** Log tag for Ruwano's own failures. Never log names of sites or apps (brief D-21). */
internal const val TAG = "Ruwano"

/**
 * Notification ids. Every protection service shows the SAME notice with the same id, so Android draws one
 * line however many of them run (user test 3, item 8).
 */
internal object NoticeIds {
    const val PROTECTION = 41
    const val FILTER_OFF = 46
    const val COVER_OFF = 47
    const val COVER_REMIND = 48

    /** "Still in Test mode" ([TestModeReminder]). It used 46 before, the same id as [FILTER_OFF]. */
    const val TEST_MODE = 49

    /** Uninstall protection (device admin) was switched off ([showGuardOffNotice]). */
    const val GUARD_OFF = 50

    /** The app watcher stopped because a permission was taken away ([showWatcherLostNotice]). */
    const val WATCHER_LOST = 52
}

internal const val PROTECTION_CHANNEL = "ruwano_protection"

/** The language the protection channel was last made in; null until it was made in this process. */
@Volatile private var channelsLocale: String? = null
internal const val ALERT_CHANNEL = "ruwano_alert"

/** The cover's reminder over a chosen app. It was on [ALERT_CHANNEL]: two switches would have shared one channel. */
internal const val COVER_REMIND_CHANNEL = "ruwano_cover_reminder"

/**
 * The channel of the alerts that protection stopped or needs the person. Made again before each alert: Android keeps
 * its settings and only takes the new name and description, so both follow the phone's language.
 */
internal fun alertChannel(context: Context) =
    NotificationChannel(ALERT_CHANNEL, context.getString(com.ruwano.launcher.R.string.alert_channel), NotificationManager.IMPORTANCE_HIGH)
        .apply { description = context.getString(com.ruwano.launcher.R.string.alert_channel_desc) }

/**
 * Whether Ruwano's alerts can reach the person: wanted in Ruwano, notifications allowed for the app (on Android 13+ this
 * is the permission too) and the alerts channel not switched off on its own. A channel not made yet counts as allowed.
 */
internal fun alertsAllowed(context: Context): Boolean =
    com.ruwano.launcher.core.NoticeRules.alertsOn(OwnNotices.alertsWanted(context), OwnNotices.access(context))

/** Makes the channel of the shared notice, in the phone's language. */
internal fun ensureProtectionChannel(context: Context) {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
        NotificationChannel(PROTECTION_CHANNEL, context.getString(com.ruwano.launcher.R.string.watcher_channel), NotificationManager.IMPORTANCE_MIN)
            .apply { description = context.getString(com.ruwano.launcher.R.string.watcher_channel_desc) },
    )
}

/** The one silent, ongoing notice shared by the website filter, the app watcher and the screen cover. */
internal fun protectionNotice(context: Context): Notification {
    // The channel is made, and the channels of earlier versions removed, once per process and again when the
    // language changes (the channel's name is translated): each is a call into Android, and this notice is
    // built on the main thread every time a protection service starts. Marked done only once it worked.
    val locale = context.resources.configuration.locales[0].toLanguageTag()
    if (channelsLocale != locale) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureProtectionChannel(context)
        // Channels of earlier versions, one per service.
        listOf("ruwano_dns", "ruwano_watcher", "ruwano_cover").forEach { runCatching { nm.deleteNotificationChannel(it) } }
        channelsLocale = locale
    }
    // The notice is shared: the app watcher or the screen cover can keep it up while the website filter is
    // down. It then says so, and a tap goes straight to turning the filter on. It never says "on" for a
    // filter that is wanted and not running.
    val filterDown = AppPrefsStore.prefs.value.dnsEnabled && !VpnStatus.running.value
    // Tapping the notice opens Ruwano, where the real state is shown and changes ask for the PIN.
    val open = android.app.PendingIntent.getActivity(
        context, NoticeIds.PROTECTION,
        if (filterDown) com.ruwano.launcher.MainActivity.fixFilterIntent(context) else com.ruwano.launcher.MainActivity.homeIntent(context),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )
    // The filter runs but the phone's lookups go around it (Private DNS, for one): never "on" then either.
    val goesAround = !filterDown && AppPrefsStore.prefs.value.dnsEnabled && VpnStatus.lookupsReachFilter.value == false
    val title = when {
        filterDown -> com.ruwano.launcher.R.string.protection_notification_filter_off
        goesAround -> com.ruwano.launcher.R.string.protection_notification_check
        else -> com.ruwano.launcher.R.string.protection_notification
    }
    val builder = Notification.Builder(context, PROTECTION_CHANNEL)
        .setContentTitle(context.getString(title))
        .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
        .setContentIntent(open)
        .setOngoing(true)
    // A way out of the screen cover besides its button and the tile, at the switch's price (wait or PIN). The notice
    // is written again when the cover starts and stops ([relabelProtectionNotice]), so the action is there only then.
    if (com.ruwano.launcher.data.screen.ScreenCoverService.running.value) {
        val off = android.app.PendingIntent.getActivity(
            context, NoticeIds.PROTECTION + 1, com.ruwano.launcher.CoverOffActivity.intent(context),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        builder.addAction(
            Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(context, com.ruwano.launcher.R.drawable.ic_notification),
                context.getString(com.ruwano.launcher.R.string.cover_off_action),
                off,
            ).build(),
        )
    }
    return builder.build()
}

/**
 * The website filter stopped: when the app watcher or the screen cover keeps the shared notice up, it now
 * says that the filter is off. With no other service running the notice goes away with the filter.
 */
internal fun refreshProtectionNotice(context: Context) {
    if (!ForegroundWatcherService.alive && !com.ruwano.launcher.data.screen.ScreenCoverService.running.value) return
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NoticeIds.PROTECTION, protectionNotice(context))
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not refresh the protection notice", e)
    }
}

/** A protection service is running, so the shared notice is up. */
internal fun protectionNoticeHeld(): Boolean = VpnStatus.running.value || ForegroundWatcherService.alive ||
    com.ruwano.launcher.data.screen.ScreenCoverService.running.value

/**
 * The phone's language changed. The shared notice keeps the text it was written with until a protection service
 * starts again, which can be days for the website filter: write it again in the new language. Only while a
 * service holds it up; posted with no service running, it would stay as a notice that nothing removes.
 */
internal fun relabelProtectionNotice(context: Context) {
    if (!protectionNoticeHeld()) return
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NoticeIds.PROTECTION, protectionNotice(context))
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not write the protection notice in the new language", e)
    }
}

/**
 * Puts [service] in the foreground behind the shared notice.
 * Returns false when Android refuses, so the caller can stop instead of crashing later.
 */
internal fun startForegroundNotice(service: Service): Boolean {
    return try {
        // The "special use" type exists from Android 14; older versions take no type.
        val type = if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(service, NoticeIds.PROTECTION, protectionNotice(service), type)
        true
    } catch (e: RuntimeException) {
        Log.e(TAG, "Foreground start refused for ${service.javaClass.simpleName}", e)
        false
    }
}

/**
 * The website filter should be on and is not: it was disconnected or forgotten in Android's own screens, or
 * Android no longer allows Ruwano's VPN. The notice stays until the filter runs again or is turned off inside
 * Ruwano, and a tap goes straight to turning it on. The person holding the phone, and the guardian who picks
 * it up later, see it; nothing is sent anywhere.
 */
internal object FilterOffAlert {
    /** When the alert was last posted in this off period; 0 once the filter runs again or is turned off. */
    @Volatile private var postedAt = 0L

    /**
     * Posts the alert once per off period, and again only after [REPEAT_MS]. The checks call this every few
     * seconds, and since Android 14 the alert can be swiped away: it came back with sound every five seconds
     * (council review of 0.6.12).
     */
    fun show(context: Context) {
        // The guardian's activity log: once per off stretch (ActivityStore keeps it so across restarts).
        ActivityStore.filterDown(context)
        // Only the notice stops when the person turned the alerts off: the log above goes on.
        if (!OwnNotices.alertsWanted(context)) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (postedAt != 0L && now - postedAt < REPEAT_MS) return
        postedAt = now
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(alertChannel(context))
            val open = android.app.PendingIntent.getActivity(
                context, NoticeIds.FILTER_OFF, com.ruwano.launcher.MainActivity.fixFilterIntent(context),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            nm.notify(
                NoticeIds.FILTER_OFF,
                Notification.Builder(context, ALERT_CHANNEL)
                    .setContentTitle(context.getString(com.ruwano.launcher.R.string.vpn_off_title))
                    .setContentText(context.getString(com.ruwano.launcher.R.string.vpn_off_body))
                    .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                    .setContentIntent(open)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .build(),
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show the filter alert", e)
        }
    }

    fun clear(context: Context) {
        postedAt = 0L
        runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NoticeIds.FILTER_OFF) }
    }

    private const val REPEAT_MS = 30 * 60_000L
}

/** Uninstall protection was switched off in Android settings; a tap opens Ruwano, where Protection turns it on. */
internal fun showGuardOffNotice(context: Context) {
    // Turned off by the person in Ruwano. What happened is in the activity log all the same.
    if (!OwnNotices.alertsWanted(context)) return
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(alertChannel(context))
        val open = android.app.PendingIntent.getActivity(
            context, NoticeIds.GUARD_OFF, com.ruwano.launcher.MainActivity.homeIntent(context),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            NoticeIds.GUARD_OFF,
            Notification.Builder(context, ALERT_CHANNEL)
                .setContentTitle(context.getString(com.ruwano.launcher.R.string.guard_off_title))
                .setContentText(context.getString(com.ruwano.launcher.R.string.guard_off_body))
                .setStyle(Notification.BigTextStyle().bigText(context.getString(com.ruwano.launcher.R.string.guard_off_body)))
                .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not show the uninstall-protection notice", e)
    }
}

/** The app watcher stopped because a permission it needs was taken away; a tap opens Ruwano. */
internal fun showWatcherLostNotice(context: Context) {
    // Turned off by the person in Ruwano. What happened is in the activity log all the same.
    if (!OwnNotices.alertsWanted(context)) return
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(alertChannel(context))
        val open = android.app.PendingIntent.getActivity(
            context, NoticeIds.WATCHER_LOST, com.ruwano.launcher.MainActivity.homeIntent(context),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            NoticeIds.WATCHER_LOST,
            Notification.Builder(context, ALERT_CHANNEL)
                .setContentTitle(context.getString(com.ruwano.launcher.R.string.watcher_lost_title))
                .setContentText(context.getString(com.ruwano.launcher.R.string.watcher_lost_body))
                .setStyle(Notification.BigTextStyle().bigText(context.getString(com.ruwano.launcher.R.string.watcher_lost_body)))
                .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not show the app-watcher notice", e)
    }
}

internal fun clearWatcherLostNotice(context: Context) {
    runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NoticeIds.WATCHER_LOST) }
}

internal fun clearGuardOffNotice(context: Context) {
    runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NoticeIds.GUARD_OFF) }
}

/** The screen cover ended without the person switching it off; see [com.ruwano.launcher.data.screen.CoverReminder]. */
internal fun showCoverOffNotice(context: Context) {
    // Turned off by the person in Ruwano. What happened is in the activity log all the same.
    if (!OwnNotices.alertsWanted(context)) return
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(alertChannel(context))
        val open = android.app.PendingIntent.getActivity(
            context, NoticeIds.COVER_OFF, com.ruwano.launcher.CoverResumeActivity.intent(context),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            NoticeIds.COVER_OFF,
            Notification.Builder(context, ALERT_CHANNEL)
                .setContentTitle(context.getString(com.ruwano.launcher.R.string.cover_off_title))
                .setContentText(context.getString(com.ruwano.launcher.R.string.cover_off_body))
                .setStyle(Notification.BigTextStyle().bigText(context.getString(com.ruwano.launcher.R.string.cover_off_body)))
                .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build(),
        )
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not show the cover notice", e)
    }
}

/**
 * One of the apps chosen for the cover opened while the cover is off ([com.ruwano.launcher.data.screen.CoverReminder]).
 * A tap turns the cover back on, without the PIN ([com.ruwano.launcher.CoverResumeActivity]).
 */
internal fun showCoverRemindNotice(context: Context, appLabel: String) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                COVER_REMIND_CHANNEL,
                context.getString(com.ruwano.launcher.R.string.cover_remind_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = context.getString(com.ruwano.launcher.R.string.cover_remind_channel_desc) },
        )
        val open = android.app.PendingIntent.getActivity(
            context, NoticeIds.COVER_REMIND, com.ruwano.launcher.CoverResumeActivity.intent(context),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val body = context.getString(com.ruwano.launcher.R.string.cover_remind_body, appLabel)
        nm.notify(
            NoticeIds.COVER_REMIND,
            Notification.Builder(context, COVER_REMIND_CHANNEL)
                .setContentTitle(context.getString(com.ruwano.launcher.R.string.cover_off_title))
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                .setContentIntent(open)
                .setAutoCancel(true)
                // The button over the app says it as well: one sound for the notice, never again on an update.
                .setOnlyAlertOnce(true)
                // The app's name stays off the lock screen: there only "Ruwano" shows.
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(
                    Notification.Builder(context, COVER_REMIND_CHANNEL)
                        .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                        .setContentTitle(context.getString(com.ruwano.launcher.R.string.app_name))
                        .build(),
                )
                .build(),
        )
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not show the cover reminder", e)
    }
}

internal fun clearCoverRemindNotice(context: Context) {
    runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NoticeIds.COVER_REMIND) }
}

internal fun clearCoverOffNotice(context: Context) {
    runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NoticeIds.COVER_OFF) }
}

/** Sent the way a start goes, to a service whose start may still be on its way: it goes foreground, then ends. */
internal const val STOP_ACTION = "com.ruwano.launcher.STOP_SERVICE"

/**
 * Starts a foreground service; a refusal from the background is logged and retried at the next app start.
 * Returns false when Android refused.
 */
internal fun startServiceSafely(context: Context, intent: android.content.Intent, what: String): Boolean {
    return try {
        androidx.core.content.ContextCompat.startForegroundService(context.applicationContext, intent)
        true
    } catch (e: IllegalStateException) {
        Log.w(TAG, "$what start refused", e)
        false
    } catch (e: SecurityException) {
        Log.w(TAG, "$what start refused", e)
        false
    }
}
