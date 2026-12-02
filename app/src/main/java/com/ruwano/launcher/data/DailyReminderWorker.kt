package com.ruwano.launcher.data

import android.content.Context
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters

/**
 * The daily calm line moved out of the app (owner, 2026-12-02). The class stays so that work queued by an older
 * version still finds it: the first run turns the old switch off and ends the repeating work, with no notice
 * (audit U21: before, it kept posting until Support was opened).
 */
class DailyReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        AppPrefsStore.init(applicationContext)
        if (AppPrefsStore.prefs.value.dailyReminder) AppPrefsStore.update { it.setDailyReminder(false) }
        set(applicationContext, on = false)
        return Result.success()
    }

    companion object {
        private const val NAME = "daily-reminder"

        /** Only turning off is left: it ends the repeating work an older version queued. */
        fun set(context: Context, on: Boolean) {
            if (!on) WorkManager.getInstance(context).cancelUniqueWork(NAME)
        }
    }
}
