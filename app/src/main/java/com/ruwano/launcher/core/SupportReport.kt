package com.ruwano.launcher.core

/**
 * What Ruwano can read about its own state, for the support report on Help (owner's decision, 2026-12-04, from the
 * Windows version). States and counts only: never which apps or sites, never the PIN, the journal, the note or the
 * trusted person. A null value was not readable on this phone.
 */
data class ReportFacts(
    val appVersion: String,
    val androidVersion: String,
    val sdk: Int,
    val maker: String,
    val model: String,
    val mode: Mode?,
    val removal: String,
    val isHome: Boolean,
    val uninstallGuard: String,
    val batteryUnrestricted: Boolean?,
    val filterWanted: Boolean,
    val filterRunning: Boolean,
    val lookupsReachFilter: Boolean?,
    val settingsGuard: Boolean?,
    val watcherWanted: Boolean,
    val watcherRunning: Boolean,
    val coverRunning: Boolean,
    val quietNotifications: Boolean,
    val closeSharing: Boolean,
    val closeAi: Boolean,
    val bedtimeOn: Boolean,
    val approvedApps: Int,
    val hiddenApps: Int,
    val pausedApps: Int,
    val dailyLimits: Int,
    val pendingWaits: Int,
    val language: String,
)

object SupportReport {
    /**
     * The report as plain lines, in English in every language, like the Windows report: whoever helps reads it, and a
     * line looks the same from every phone.
     */
    fun text(f: ReportFacts): String {
        fun yes(b: Boolean) = if (b) "yes" else "no"
        fun known(b: Boolean?) = b?.let(::yes) ?: "unknown"
        val mode = when (f.mode) {
            Mode.Guardian -> "guardian"
            Mode.SelfLock -> "on my own"
            Mode.Test -> "trial"
            null -> "not set up"
        }
        val filter = when {
            !f.filterWanted -> "off"
            !f.filterRunning -> "wanted, not running"
            f.lookupsReachFilter == false -> "running, lookups go around it"
            f.lookupsReachFilter == true -> "running, lookups checked"
            else -> "running, not checked yet"
        }
        val watcher = when {
            !f.watcherWanted -> "off"
            f.watcherRunning -> "on"
            else -> "wanted, permission missing"
        }
        return listOf(
            "Ruwano ${f.appVersion} for Android",
            "phone: ${f.maker} ${f.model}, Android ${f.androidVersion} (API ${f.sdk}), language ${f.language}",
            "mode: $mode · turning off: ${f.removal}",
            "home app: ${yes(f.isHome)} · uninstall protection: ${f.uninstallGuard} · battery unrestricted: ${known(f.batteryUnrestricted)}",
            "website filter: $filter",
            "settings guard: ${known(f.settingsGuard)} · app watcher: $watcher · screen cover: ${if (f.coverRunning) "on" else "off"}",
            "quiet notifications: ${yes(f.quietNotifications)} · sharing apps closed: ${yes(f.closeSharing)} · " +
                "AI sites closed: ${yes(f.closeAi)} · bedtime: ${if (f.bedtimeOn) "on" else "off"}",
            // How many, not which: the lists are the person's own.
            "apps: ${f.approvedApps} approved, ${f.hiddenApps} hidden, ${f.pausedApps} paused, ${f.dailyLimits} with a daily limit",
            "waits running: ${f.pendingWaits}",
        ).joinToString("\n")
    }
}
