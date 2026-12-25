package com.ruwano.launcher.data

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Records elapsed time for delay and removal countdowns, so a reboot loses at most one interval. */
class CheckpointWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        // A checkpoint that fails is logged and the health check below still runs: before, one exception here (a
        // settings file Android could not read) skipped every restart of the filter and the watcher for good.
        try {
            LockEngineProvider.get(applicationContext).checkpoint()
        } catch (e: RuntimeException) {
            android.util.Log.w(TAG, "Could not save the protection checkpoint", e)
        }
        try {
            WaitClock.checkpoint(applicationContext)
        } catch (e: RuntimeException) {
            android.util.Log.w(TAG, "Could not save the clock checkpoint", e)
        }
        // Also the periodic health check: a filter or watcher that should run and does not is started again.
        runCatching { VpnController.ensureQuietly(applicationContext) }
        runCatching { StrongLayer.ensure(applicationContext) }
        runCatching { TestModeReminder.check(applicationContext) }
        runCatching { OwnNotices.noteAndroidState(applicationContext) }
        runCatching { QuietNotificationService.refresh(applicationContext) }
        // The lookups check also runs while Ruwano is closed, so a filter that is gone around is seen (the gate
        // closes on it) and one that is fine again is seen too.
        if (VpnStatus.running.value) runCatching { VpnStatus.lookupsChecked(FilterCheck.lookupsReachFilter(applicationContext)) }
        RuwanoVpnService.askResolverAgain()
        return Result.success()
    }

    companion object {
        private const val NAME = "lock-checkpoint"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CheckpointWorker>(15, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
