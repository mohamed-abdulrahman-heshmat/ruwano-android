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

/** Foreground notification ids, one per service. */
internal object NoticeIds {
    const val APP_WATCHER = 41
    const val DNS_FILTER = 42
}

/**
 * Puts [service] in the foreground with a silent, ongoing notice ([title]) on its own channel.
 * Returns false when Android refuses, so the caller can stop instead of crashing later.
 */
internal fun startForegroundNotice(service: Service, id: Int, channelId: String, channelName: String, title: String): Boolean {
    val nm = service.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.createNotificationChannel(NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_MIN))
    // Tapping the notice opens Ruwano, where the real state is shown and changes ask for the PIN.
    val open = android.app.PendingIntent.getActivity(
        service, id, com.ruwano.launcher.MainActivity.homeIntent(service),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val notification = Notification.Builder(service, channelId)
        .setContentTitle(title)
        .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
        .setContentIntent(open)
        .setOngoing(true)
        .build()
    return try {
        // The "special use" type exists from Android 14; older versions take no type.
        val type = if (android.os.Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(service, id, notification, type)
        true
    } catch (e: RuntimeException) {
        Log.e(TAG, "Foreground start refused for ${service.javaClass.simpleName}", e)
        false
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
