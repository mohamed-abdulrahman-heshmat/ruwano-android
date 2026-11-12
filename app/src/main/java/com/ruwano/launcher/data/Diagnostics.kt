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
}

private const val PROTECTION_CHANNEL = "ruwano_protection"
private const val ALERT_CHANNEL = "ruwano_alert"

/** The one silent, ongoing notice shared by the website filter, the app watcher and the screen cover. */
internal fun protectionNotice(context: Context): Notification {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(
        NotificationChannel(PROTECTION_CHANNEL, context.getString(com.ruwano.launcher.R.string.watcher_channel), NotificationManager.IMPORTANCE_MIN),
    )
    // Channels of earlier versions, one per service.
    listOf("ruwano_dns", "ruwano_watcher", "ruwano_cover").forEach { runCatching { nm.deleteNotificationChannel(it) } }
    // Tapping the notice opens Ruwano, where the real state is shown and changes ask for the PIN.
    val open = android.app.PendingIntent.getActivity(
        context, NoticeIds.PROTECTION, com.ruwano.launcher.MainActivity.homeIntent(context),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return Notification.Builder(context, PROTECTION_CHANNEL)
        .setContentTitle(context.getString(com.ruwano.launcher.R.string.protection_notification))
        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
        .setContentIntent(open)
        .setOngoing(true)
        .build()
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
 * The website filter was disconnected from Android's own screens while it should be on. The person holding
 * the phone, and the guardian who picks it up later, see it; nothing is sent anywhere.
 */
internal object FilterOffAlert {
    fun show(context: Context) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL, context.getString(com.ruwano.launcher.R.string.alert_channel), NotificationManager.IMPORTANCE_HIGH),
            )
            val open = android.app.PendingIntent.getActivity(
                context, NoticeIds.FILTER_OFF, com.ruwano.launcher.MainActivity.homeIntent(context),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
            nm.notify(
                NoticeIds.FILTER_OFF,
                Notification.Builder(context, ALERT_CHANNEL)
                    .setContentTitle(context.getString(com.ruwano.launcher.R.string.vpn_off_title))
                    .setContentText(context.getString(com.ruwano.launcher.R.string.vpn_off_body))
                    .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show the filter alert", e)
        }
    }

    fun clear(context: Context) {
        runCatching { (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NoticeIds.FILTER_OFF) }
    }
}

/** Starts a foreground service; a refusal from the background is logged and retried at the next app start. */
internal fun startServiceSafely(context: Context, intent: android.content.Intent, what: String) {
    try {
        androidx.core.content.ContextCompat.startForegroundService(context.applicationContext, intent)
    } catch (e: IllegalStateException) {
        Log.w(TAG, "$what start refused", e)
    } catch (e: SecurityException) {
        Log.w(TAG, "$what start refused", e)
    }
}
