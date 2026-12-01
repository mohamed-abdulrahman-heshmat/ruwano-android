package com.ruwano.launcher.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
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
        // One line a day: the one shown when it was turned on (or at an hour moved later) counts for today.
        val today = java.time.LocalDate.now().toEpochDay()
        val shown = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (shown.getLong(KEY_SHOWN_DAY, Long.MIN_VALUE) == today) return Result.success()
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.remind_channel), NotificationManager.IMPORTANCE_LOW))
        val lines = calmLinesFor(LockEngineProvider.get(c).mode == com.ruwano.launcher.core.Mode.Guardian)
        // The local day, so the line shown when it is turned on and the one at the chosen hour are the same line.
        val line = c.getString(lines[Math.floorMod(CalmLines.forDay(today), lines.size)])
        val open = PendingIntent.getActivity(c, ID, MainActivity.homeIntent(c), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(c.getString(R.string.remind_title))
            .setContentText(line)
            .setStyle(Notification.BigTextStyle().bigText(line))
            .setContentIntent(open)
            .setAutoCancel(true)
            // SU-08: on the lock screen only "Ruwano" shows; the line itself shows once the phone is unlocked.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(
                Notification.Builder(c, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                    .setContentTitle(c.getString(R.string.app_name))
                    .build(),
            )
            .build()
        try {
            nm.notify(ID, n)
            shown.edit().putLong(KEY_SHOWN_DAY, today).apply()
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications not allowed", e)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "daily-reminder"
        private const val NAME_NOW = "daily-reminder-now"
        private const val CHANNEL = "ruwano_reminder"
        private const val ID = 45

        private const val PREFS = "ruwano_reminder"
        private const val KEY_HOUR = "hour"
        private const val KEY_SHOWN_DAY = "shown_day"

        /** SU-08: the hours offered for the daily line: morning, afternoon, evening. */
        val HOURS = listOf(9, 14, 20)

        fun hour(context: Context): Int =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_HOUR, HOURS.first())

        /** Changes the time; a running reminder moves to it at once. */
        fun setHour(context: Context, hour: Int, on: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_HOUR, hour).apply()
            if (on) set(context, true)
        }

        /**
         * Today's line at once, when the person turns the daily line on and Android allows it. Without it nothing
         * happened until the next morning, and the switch read as one that does nothing (owner, 2026-11-30). A day
         * never gets two: the worker skips a day that already had its line.
         */
        fun showNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NAME_NOW,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<DailyReminderWorker>().build(),
            )
        }

        fun set(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (on) {
                // The first one comes at the chosen hour, then every 24 hours. Android may shift it a little to save
                // battery; it is a calm line, not an alarm.
                val now = java.util.Calendar.getInstance()
                val next = (now.clone() as java.util.Calendar).apply {
                    set(java.util.Calendar.HOUR_OF_DAY, hour(context))
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                    if (!after(now)) add(java.util.Calendar.DAY_OF_YEAR, 1)
                }
                val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(next.timeInMillis - now.timeInMillis, TimeUnit.MILLISECONDS)
                    .build()
                wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
            } else {
                wm.cancelUniqueWork(NAME)
            }
        }
    }
}
