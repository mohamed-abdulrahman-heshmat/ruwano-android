package com.ruwano.launcher.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import com.ruwano.launcher.MainActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.TestReminders

/**
 * MD-01: "You are still in Test mode" after 3 and 7 days. Run from the periodic [CheckpointWorker]. The day count
 * starts when the phone is first seen in Test mode and resets when it leaves it.
 */
object TestModeReminder {
    private const val FILE = "test_mode"
    private const val KEY_SINCE = "since"
    private const val KEY_SHOWN = "shown"
    internal const val CHANNEL = "ruwano_test_mode"
    private const val ID = NoticeIds.TEST_MODE
    private const val TAG = "TestModeReminder"

    fun check(c: Context) {
        val prefs = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (LockEngineProvider.get(c).mode != Mode.Test) {
            if (prefs.contains(KEY_SINCE)) prefs.edit().clear().apply()
            return
        }
        val now = System.currentTimeMillis()
        val since = prefs.getLong(KEY_SINCE, 0L)
        if (since == 0L) {
            prefs.edit().putLong(KEY_SINCE, now).apply()
            return
        }
        val day = TestReminders.due(since, now, prefs.getInt(KEY_SHOWN, 0)) ?: return
        // Ruwano's reminders switched off in Settings: this one is passed over, not saved for later.
        AppPrefsStore.init(c)
        if (!AppPrefsStore.prefs.value.ownReminders) return prefs.edit().putInt(KEY_SHOWN, day).apply()
        prefs.edit().putInt(KEY_SHOWN, day).apply()
        notify(c)
    }

    private fun notify(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.test_reminder_channel), NotificationManager.IMPORTANCE_LOW)
                .apply { description = c.getString(R.string.test_reminder_channel_desc) },
        )
        val open = PendingIntent.getActivity(c, ID, MainActivity.homeIntent(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val body = c.getString(R.string.test_reminder_body)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
            .setContentTitle(c.getString(R.string.test_reminder_title))
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(ID, n)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications not allowed", e)
        }
    }
}
