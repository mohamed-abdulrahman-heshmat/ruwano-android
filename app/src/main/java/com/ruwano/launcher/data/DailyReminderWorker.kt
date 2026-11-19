package com.ruwano.launcher.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.ruwano.launcher.MainActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.core.CalmLines
import com.ruwano.launcher.ui.calmLinesFor
import java.util.concurrent.TimeUnit

/** Opt-in: one calm line a day as a quiet notification. Turned on and off in Support. */
class DailyReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        AppPrefsStore.init(applicationContext)
        if (!AppPrefsStore.prefs.value.dailyReminder) return Result.success()
        val c = applicationContext
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.remind_channel), NotificationManager.IMPORTANCE_LOW))
        val lines = calmLinesFor(LockEngineProvider.get(c).mode == com.ruwano.launcher.core.Mode.Guardian)
        val line = c.getString(lines[Math.floorMod(CalmLines.forDay(System.currentTimeMillis() / 86_400_000L), lines.size)])
        val open = PendingIntent.getActivity(c, ID, MainActivity.homeIntent(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(c.getString(R.string.remind_title))
            .setContentText(line)
            .setStyle(Notification.BigTextStyle().bigText(line))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            nm.notify(ID, n)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications not allowed", e)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "daily-reminder"
        private const val CHANNEL = "ruwano_reminder"
        private const val ID = 45

        fun set(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (on) {
                val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS).build()
                wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } else {
                wm.cancelUniqueWork(NAME)
            }
        }
    }
}
