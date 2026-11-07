package com.ruwano.launcher.core

enum class ForegroundVerdict { Ignore, Paused, NotAvailable }

/**
 * Seam 6 of the brief: (foreground package, pauses, mode) to intercept or not.
 * Only launchable user apps are ever intercepted: system surfaces, the keyboard and Ruwano itself are ignored.
 */
object ForegroundPolicy {
    fun check(
        pkg: String?,
        ownPackage: String,
        apps: Map<String, AppInfo>,
        prefs: AppPrefs,
        mode: Mode,
        gateHealthy: Boolean,
        nowMs: Long,
    ): ForegroundVerdict {
        if (pkg == null || pkg == ownPackage) return ForegroundVerdict.Ignore
        val app = apps[pkg] ?: return ForegroundVerdict.Ignore
        return when (AppVisibility.decide(app, prefs, mode, gateHealthy, nowMs)) {
            Decision.Open -> ForegroundVerdict.Ignore
            Decision.ShowPause -> ForegroundVerdict.Paused
            Decision.GateClosed -> ForegroundVerdict.NotAvailable
            // Hidden only means "not listed". A person hiding an app for themself can still reach it by other
            // routes (brief 7.3); in Guardian mode an unapproved app is not available at all.
            Decision.Hidden -> if (mode == Mode.Guardian) ForegroundVerdict.NotAvailable else ForegroundVerdict.Ignore
        }
    }
}

/**
 * Brief D-14 and 9.2: the settings guard covers permission screens only, matched by screen class name and
 * never by on-screen text (text fails in Arabic and across OEMs). It never covers uninstall or system essentials,
 * and it stands down while a removal wait runs, so a person leaving through the documented path can do so.
 */
object SettingsGuard {
    /** Class-name fragments of the screens that can switch protection off. */
    private val guardedScreens = listOf(
        "DeviceAdminSettings", // the list where the device admin can be removed (the add screen is not listed)
        "AccessibilitySettings",
        "UsageAccessSettings",
        "UsageAccess",
        "VpnSettings",
        "PrivateDnsSettings",
        "DevelopmentSettings",
    )

    fun shouldBlock(packageName: String?, className: String?, protectionOn: Boolean, removalRunning: Boolean): Boolean {
        if (!protectionOn || removalRunning) return false
        if (packageName == null || className == null) return false
        if (!packageName.contains("settings", ignoreCase = true)) return false
        return guardedScreens.any { className.contains(it, ignoreCase = true) }
    }
}
