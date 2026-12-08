package com.ruwano.launcher.data

import android.content.Context
import android.os.Build
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.core.ReportFacts
import com.ruwano.launcher.core.SupportReport

/**
 * The support report on Help ([SupportReport]): read from the same places the Protection page reads, at the moment
 * the button is pressed. Off the main thread: several of these are calls into Android.
 */
object SupportReportFacts {
    fun text(context: Context): String = SupportReport.text(read(context.applicationContext))

    private fun read(c: Context): ReportFacts {
        val engine = runCatching { LockEngineProvider.get(c) }.getOrNull()
        val prefs = AppPrefsStore.prefs.value
        // Paused apps end on the guarded clock, so a date changed in settings does not count them as ended.
        val now = runCatching { WaitClock.now(c) }.getOrDefault(System.currentTimeMillis())
        val removal = when (val r = engine?.removalStatus()) {
            null, RemovalStatus.NotStarted -> "not started"
            is RemovalStatus.Counting -> "waiting, ${(r.remainingMs + 3_599_999L) / 3_600_000L} h left"
            RemovalStatus.Eligible -> "wait over, not confirmed"
        }
        val waits = listOfNotNull(
            prefs.dnsOffAtMs,
            prefs.closeSharingOffAtMs,
            prefs.closeAiOffAtMs,
            prefs.bedtimePendingAtMs,
            prefs.pendingLimit.values.maxOfOrNull { it.atMs },
            runCatching { StrongLayer.watcherOffAt(c) }.getOrNull(),
            runCatching { com.ruwano.launcher.data.screen.CoverSettingsStore.pendingAt(c) }.getOrNull(),
            runCatching { com.ruwano.launcher.data.screen.CoverSettingsStore.offAt(c) }.getOrNull(),
        ).size
        return ReportFacts(
            appVersion = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "unknown",
            androidVersion = Build.VERSION.RELEASE ?: "unknown",
            sdk = Build.VERSION.SDK_INT,
            maker = Build.MANUFACTURER ?: "unknown",
            model = Build.MODEL ?: "unknown",
            mode = engine?.mode,
            removal = removal,
            isHome = runCatching { com.ruwano.launcher.AppRepository.isDefaultHome(c) }.getOrDefault(false),
            uninstallGuard = runCatching { DeviceProtection.status(c).name.lowercase() }.getOrDefault("unknown"),
            batteryUnrestricted = runCatching {
                c.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(c.packageName)
            }.getOrNull(),
            filterWanted = runCatching { VpnController.wanted(c) }.getOrDefault(prefs.dnsEnabled),
            filterRunning = VpnStatus.running.value,
            lookupsReachFilter = VpnStatus.lookupsReachFilter.value,
            settingsGuard = runCatching { StrongLayer.guardWorking(c) }.getOrNull(),
            watcherWanted = runCatching { StrongLayer.watcherWanted(c) }.getOrDefault(false),
            watcherRunning = runCatching { StrongLayer.watcherRunning(c) }.getOrDefault(false),
            coverRunning = com.ruwano.launcher.data.screen.ScreenCoverService.running.value,
            quietNotifications = prefs.quietNotifications,
            closeSharing = prefs.closeSharing,
            closeAi = prefs.closeAi,
            bedtimeOn = prefs.bedtime.on,
            approvedApps = prefs.allowed.size,
            hiddenApps = prefs.hidden.size,
            pausedApps = prefs.pausedUntil.values.count { it > now },
            dailyLimits = prefs.dailyLimitMin.count { it.value > 0 },
            pendingWaits = waits,
            language = runCatching { AppLanguage.current(c) }.getOrNull() ?: "system",
        )
    }
}
