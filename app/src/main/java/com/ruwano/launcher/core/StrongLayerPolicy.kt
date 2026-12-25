package com.ruwano.launcher.core

enum class ForegroundVerdict {
    Ignore,
    Paused,
    NotAvailable,

    /** The app's daily time limit is used up. */
    TimeUp,

    /** Guardian mode: a different home app is in front, which would show every app (user test 2, P9). */
    OtherHome,
}

/**
 * Seam 6 of the brief: (foreground package, pauses, mode) to intercept or not.
 * Only launchable user apps are ever intercepted: system surfaces, the keyboard and Ruwano itself are ignored.
 */
object ForegroundPolicy {
    /**
     * Whether a window is judged as an app being opened. A window of the phone's own system interface that is not one of
     * its screens (an overlay drawn by one of its services) is not: the phone's face unlock keeps such a window on the
     * lock screen and over apps, and bedtime covered it, so the phone could not be unlocked by face (owner's phone test,
     * Infinix `com.transsion.faceid`, which runs as the system interface and also has a launcher icon). Only the system
     * interface's own packages pass: a preinstalled browser or video app is a system app too, and its floating windows
     * are still judged. Every screen (activity) is judged, whoever draws it.
     *
     * @param systemUi the package runs as Android itself or as the system interface (it shares their user id).
     * @param isActivity the window's class is one of the package's screens; null when that cannot be told.
     */
    fun judgesWindow(systemUi: Boolean, isActivity: Boolean?): Boolean = !systemUi || isActivity != false

    /**
     * @param otherHomes packages of other home apps (never Ruwano, never an essential such as Settings).
     * @param className the screen in front, when known. The system launcher also draws the Recents screen,
     * which must stay usable, so a screen whose name says "Recents" is never treated as a home screen.
     * @param bedtimeNow bedtime is running ([AppPrefs.bedtimeActive]), read by the caller on the calendar clock.
     * @param heldPass [pkg] passes a break the way it passes bedtime: the phone app just after the trusted person's
     * Call, or the clock app ringing an alarm. The caller already leaves it out of [bedtimeNow].
     * @param unlistedUserApp [pkg] is an app the person installed that has no icon in the launcher (so it is not in
     * [apps]): in Guardian mode it is not available, or a "hidden icon" app would open past the approved list.
     */
    @Suppress("LongParameterList")
    fun check(
        pkg: String?,
        ownPackage: String,
        apps: Map<String, AppInfo>,
        prefs: AppPrefs,
        mode: Mode,
        gateHealthy: Boolean,
        nowMs: Long,
        otherHomes: Set<String> = emptySet(),
        className: String? = null,
        unlistedUserApp: Boolean = false,
        bedtimeNow: Boolean = false,
        heldPass: Boolean = false,
    ): ForegroundVerdict {
        if (pkg == null || pkg == ownPackage) return ForegroundVerdict.Ignore
        if (mode == Mode.Guardian && pkg in otherHomes && apps[pkg]?.essential != true) {
            val recents = className?.contains("recents", ignoreCase = true) == true
            // A launcher the guardian approved is the guardian's own choice; any other one is covered.
            if (!recents && pkg !in prefs.allowed) return ForegroundVerdict.OtherHome
        }
        // A break and bedtime hold every app alike; the trusted person's Call and the alarm app pass both.
        val held = prefs.stepAwayActive(nowMs) || bedtimeNow
        val app = apps[pkg] ?: return when {
            !unlistedUserApp -> ForegroundVerdict.Ignore
            // A break and bedtime hold every app, in every mode, also one with no icon here (council review).
            held && !heldPass -> ForegroundVerdict.Paused
            mode == Mode.Guardian -> ForegroundVerdict.NotAvailable
            else -> ForegroundVerdict.Ignore
        }
        // A break ("Delay your decision") holds every app, Phone, Camera and Settings too, exactly like bedtime
        // (owner, 2026-12-11): the trusted person's Call and a ringing alarm pass, and a call itself passes in the caller.
        // Bedtime holds every app the same way ([Bedtime]). A call and a screen Ruwano opened pass before this, in the caller.
        if (held && !heldPass) return ForegroundVerdict.Paused
        return when (AppVisibility.decide(app, prefs, mode, gateHealthy, nowMs)) {
            Decision.Open -> ForegroundVerdict.Ignore
            Decision.ShowPause -> ForegroundVerdict.Paused
            Decision.GateClosed -> ForegroundVerdict.NotAvailable
            Decision.Hidden -> ForegroundVerdict.NotAvailable
        }
    }
}

/**
 * Brief D-14 and 9.2: the settings guard covers permission screens only, matched by screen class name and
 * never by on-screen text (text fails in Arabic and across OEMs). It never covers uninstall or system essentials.
 *
 * It stays on during a removal wait (owner's decision after the council review of 0.6.11). It used to stand down
 * for the whole wait, and "Forgot PIN" starts the wait without a PIN, so anyone holding the phone could switch the
 * guard off at once, use the screens it covers, then take the wait back with no trace. The documented way out
 * needs none of these screens: Finish releases the device admin itself, and the uninstall screen is never covered.
 */
/**
 * A Settings page told apart by its title, for pages whose class says nothing: Android opens many pages, those reached
 * from Settings search and an accessibility service's own on/off page among them, as one generic
 * `com.android.settings.SubSettings` (checked on an Android 9 phone). The titles are Android Settings' own strings, read
 * from its resources in the phone's language, and Ruwano's own service names: no text is written into Ruwano.
 */
enum class GuardedPage { Accessibility, Vpn, PrivateDns, DeviceAdmin, Development, Users, UsageAccess, Overlay, Reset }

object SettingsGuard {
    /** Class-name fragments of the usage-access screens. The guardian needs them once, to turn on the app watcher. */
    private val usageScreens = listOf("UsageAccess")

    /**
     * Class-name fragments of Android's "Display over other apps" screens (the list and one app's page). Taking that
     * access from Ruwano stops the app watcher, so in Guardian mode the screen is covered like Usage access, and the
     * guardian gets the same short window from Protection to turn it on.
     */
    private val overlayScreens = listOf("OverlaySettings", "DrawOverlay")

    /** Class-name fragments of the screens that can switch protection off. */
    private val guardedScreens = listOf(
        "DeviceAdminSettings", // the list where the device admin can be removed (the add screen: see shouldBlock)
        "AccessibilitySettings",
        // One service's own on/off page: its name does not contain "AccessibilitySettings".
        "AccessibilityDetailsSettings",
        "VpnSettings",
        "PrivateDnsSettings",
        "DevelopmentSettings",
        // Other users and the guest: a new user has no Ruwano at all.
        "UserSettings",
        "UserDetails",
        // Erase all data, and the Reset options page that leads to it and to "Reset app preferences" (which takes
        // usage access, display over other apps and the home choice from Ruwano). Owner, 2026-12-16.
        "MasterClear",
        "ResetDashboard",
        "FactoryReset",
        "ResetAppPref",
    )

    /**
     * Android Settings' resource names for the titles of the pages in [GuardedPage]. Names differ between Android
     * versions and makers, so each page lists the ones known; a name a phone does not have is skipped.
     */
    val titleResources: Map<GuardedPage, List<String>> = mapOf(
        GuardedPage.Accessibility to listOf("accessibility_settings", "accessibility_settings_title"),
        GuardedPage.Vpn to listOf("vpn_settings_title", "vpn_title"),
        GuardedPage.PrivateDns to listOf("select_private_dns_configuration_title", "private_dns_title"),
        GuardedPage.DeviceAdmin to listOf("manage_device_admin", "device_admin_settings_title"),
        GuardedPage.Development to listOf("development_settings_title"),
        GuardedPage.Users to listOf("user_settings_title"),
        GuardedPage.UsageAccess to listOf("usage_access", "usage_access_title"),
        GuardedPage.Overlay to listOf("draw_overlay", "overlay_settings", "system_alert_window_settings"),
        // Erase all data and the Reset options page open as SubSettings on Android 9 (Infinix): the class names above
        // never matched, and the owner reached "Reset phone" in Guardian mode (phone test, 2026-12-16). Android 10 and
        // later renamed master_clear to main_clear.
        GuardedPage.Reset to listOf(
            "master_clear_title", "main_clear_title", "master_clear_short_title", "main_clear_short_title",
            "reset_dashboard_title", "reset_app_preferences_title",
        ),
    )

    /** The page a window title names, or null. Compared without case and outer spaces. */
    fun pageOf(title: String?, titles: Map<String, GuardedPage>): GuardedPage? {
        val t = title?.trim()?.lowercase() ?: return null
        if (t.isEmpty()) return null
        return titles[t]
    }

    /**
     * Android's own screens that can switch protection off. Closed in Guardian mode only: there a parent or
     * guardian set the protection up behind a PIN. In Self-lock mode nobody but the person authorised it, so
     * every Android screen stays open to them (Play's Accessibility API policy; see store/OWNER_DECISIONS.md).
     *
     * @param guardian the phone is in Guardian mode.
     * @param allowUsageAccess the guardian just tapped "Allow usage access" on the PIN-protected Protection
     * screen. Without this the guard sent the guardian Home from the very screen Ruwano had opened
     * (user test 2, P2).
     * @param adminActive Ruwano is a device admin now (see [isDeviceAdminAdd]).
     * @param lookupsBypass the last check found the phone's lookups going around the running filter. The Private
     * DNS screen then opens: covering it protects nothing, and it is where the parent sets it back (council
     * review of 0.6.12: Settings told the parent to go there, and the guard covered it).
     */
    fun shouldBlock(
        packageName: String?,
        className: String?,
        guardian: Boolean,
        allowUsageAccess: Boolean = false,
        allowAccessibility: Boolean = false,
        adminActive: Boolean = false,
        /** The guardian just opened "Display over other apps" from the PIN-protected Protection screen. */
        allowOverlay: Boolean = false,
        lookupsBypass: Boolean = false,
        /** The page the window's title names ([pageOf]), for a class that says nothing. */
        titlePage: GuardedPage? = null,
    ): Boolean {
        if (!guardian) return false
        if (packageName == null || className == null) return false
        // Android's "Disconnect / Forget VPN" dialog, reached from the notification shade (user test 2, P10).
        // The consent dialog (ConfirmDialog) is in the same package and stays open: it turns the filter on.
        if (packageName.contains("vpndialogs", ignoreCase = true)) {
            return simpleName(className).contains("ManageDialog", ignoreCase = true)
        }
        // Samsung's One UI keeps the Accessibility screens in their own package; the guard switch is there.
        if (packageName.equals("com.samsung.accessibility", ignoreCase = true)) {
            return className.contains("Accessibility", ignoreCase = true) && !allowAccessibility
        }
        if (!packageName.contains("settings", ignoreCase = true)) return false
        if (usageScreens.any { className.contains(it, ignoreCase = true) }) return !allowUsageAccess
        if (overlayScreens.any { className.contains(it, ignoreCase = true) }) return !allowOverlay
        if (isDeviceAdminAdd(className)) return adminActive
        if (lookupsBypass && className.contains("PrivateDns", ignoreCase = true)) return false
        if (allowAccessibility && className.contains("Accessibility", ignoreCase = true)) return false
        if (guardedScreens.any { className.contains(it, ignoreCase = true) }) return true
        // The class said nothing: the title says which page it is, with the same exceptions as above.
        return when (titlePage) {
            null -> false
            GuardedPage.UsageAccess -> !allowUsageAccess
            GuardedPage.Overlay -> !allowOverlay
            GuardedPage.Accessibility -> !allowAccessibility
            GuardedPage.PrivateDns -> !lookupsBypass
            GuardedPage.Vpn, GuardedPage.DeviceAdmin, GuardedPage.Development, GuardedPage.Users, GuardedPage.Reset -> true
        }
    }

    /**
     * Android's device-admin screen that adds an admin is also the one that turns an active admin off
     * ("Deactivate this device admin app"), reached from the admin list or from App info > Uninstall. It stayed
     * open, so a child could turn the admin off, then clear Ruwano's storage and start setup again in Self-lock
     * (council review of 0.6.11). Ruwano opens it only while it is not an admin, to add itself: so it is closed
     * only while the admin is on, when the screen can only take it away.
     */
    fun isDeviceAdminAdd(className: String?): Boolean = className?.contains("DeviceAdminAdd", ignoreCase = true) == true

    /**
     * The Android screen that picks the home app. The caller blocks it only while Ruwano is the home app,
     * so the screen stays open when it is needed to make Ruwano the home app again (user test 2, P9).
     */
    fun isHomeSettings(packageName: String?, className: String?): Boolean {
        if (packageName == null || className == null) return false
        // From Android 10 the pickers live in the permission controller: its Home picker, the page that sets one
        // default app (Home, the phone app) reached from Default apps, and the dialog an app opens to make itself one.
        // A new phone app passes every screen during a call (council review, 2026-12-09).
        if (packageName.contains("permissioncontroller", ignoreCase = true)) {
            val simple = className.substringAfterLast('.')
            return simple.contains("HomeSettings", ignoreCase = true) || simple.startsWith("DefaultAppActivity") ||
                simple.startsWith("RequestRoleActivity")
        }
        // Not Samsung's Accessibility screens: those are not the home picker, and shouldBlock covers them already.
        if (!packageName.contains("settings", ignoreCase = true)) return false
        return className.contains("HomeSettings", ignoreCase = true)
    }

    /** The home-app picker is an Android Settings screen too: closed in Guardian mode only, like [shouldBlock]. */
    fun shouldBlockHomePicker(
        packageName: String?,
        className: String?,
        guardian: Boolean,
        ruwanoIsHome: Boolean,
    ): Boolean = guardian && ruwanoIsHome && isHomeSettings(packageName, className)

    /**
     * An in-app browser tab (Android Custom Tabs, used by apps to open links inside themselves). Matched by
     * class name like every other screen (D-14): Chrome and its relatives call it CustomTabActivity, Firefox
     * ExternalAppBrowserActivity. A web view drawn inside an app has no screen of its own and is not seen.
     */
    fun isInAppBrowserTab(className: String?): Boolean {
        if (className == null) return false
        val simple = className.substringAfterLast('.')
        return simple.contains("CustomTab", ignoreCase = true) || simple.contains("ExternalAppBrowser", ignoreCase = true)
    }

    /** "Install unknown apps" settings screens (per-app and list), matched by class name like the others. */
    private val unknownSourceScreens = listOf("ExternalSources", "UnknownSources", "InstallUnknownApps")

    /**
     * Finding P3: in Guardian mode only, the child cannot grant "install unknown apps" to an app, and cannot
     * install an APK through the system installer. Play Store installs do not use the installer screens, so
     * an approved Play Store keeps working. Stays on during a removal wait, like the rest of the guard.
     *
     * Every install screen of the system installer is covered, whatever it is called on this Android version
     * (user test 2, P13). Its uninstall screens, and the permission prompts that live in the same package on
     * older Android, are never covered.
     *
     * @param installPass the guardian allowed installing for a few minutes from the Protection screen.
     */
    fun shouldBlockInstall(
        packageName: String?,
        className: String?,
        guardian: Boolean,
        installPass: Boolean = false,
    ): Boolean {
        if (!guardian || installPass) return false
        if (packageName == null || className == null) return false
        // The documented way out (uninstall after the wait) is never covered, whatever the screen is called.
        if (className.contains("uninstall", ignoreCase = true)) return false
        val settings = packageName.contains("settings", ignoreCase = true) &&
            unknownSourceScreens.any { className.contains(it, ignoreCase = true) }
        val installer = packageName.contains("packageinstaller", ignoreCase = true) &&
            !className.contains(".permission.", ignoreCase = true) &&
            // The simple name, so the "packageinstaller" in the Java package name does not count as a match.
            simpleName(className).contains("install", ignoreCase = true)
        return settings || installer
    }

    private fun simpleName(className: String): String = className.substringAfterLast('.')
}

/**
 * Phone, Camera and Settings are ordinary apps for hiding, pausing, limits and the approved list, with two exceptions
 * that keep the person from being locked out of their own phone.
 *
 * A call in progress: its screen belongs to the dialer, and covering it would make an incoming call impossible to answer.
 * Ruwano's own steps: permission screens, the home-app picker and the like are opened by Ruwano itself, and a Settings
 * app that is hidden, paused or used up would otherwise cover the very screen that fixes protection.
 */
object SystemPass {
    /** Packages of Android's Settings app and its permission screens, by name like the rest of the guard. */
    fun isSettingsPackage(pkg: String?): Boolean =
        pkg != null && (pkg.contains("settings", ignoreCase = true) || pkg.contains("permissioncontroller", ignoreCase = true))

    /**
     * Android's "confirm your screen lock" screens (PIN, pattern, password), which apps open to check the person (on
     * Android 9 and 10, Ruwano's own Journal lock). They live in Settings, so bedtime covered them as Settings and the
     * Journal could not be opened (owner's phone test, 2026-12-08). They only check the lock: the Settings pages behind
     * such a check (choosing a new screen lock) are other screens and stay covered. The caller also checks that [pkg] is
     * part of the phone: a downloaded app named "...settings..." with a screen called "ConfirmLock..." is not one.
     */
    fun isLockCheck(pkg: String?, className: String?): Boolean {
        if (!isSettingsPackage(pkg) || className == null) return false
        val simple = className.substringAfterLast('.')
        return simple.startsWith("ConfirmDeviceCredential") || simple.startsWith("ConfirmLock")
    }

    /**
     * @param essential the app is Phone, Camera or Settings ([AppInfo.essential]).
     * @param callActive the phone is ringing or in a call.
     * @param settingsOpened Ruwano opened a screen of Android's settings in the last minutes.
     * @param callApp [pkg] is the phone app or the call screen. A call lets only that through: before, any call (even
     * to voicemail) also opened Settings and Camera that the guardian had left closed.
     */
    fun covers(pkg: String?, essential: Boolean, callActive: Boolean, settingsOpened: Boolean, callApp: Boolean): Boolean =
        essential && ((callActive && callApp) || (settingsOpened && isSettingsPackage(pkg)))

    /** Android screens that are a permission step Ruwano asks for. Not the Settings home page. */
    private val PERMISSION_STEPS = setOf(
        "android.settings.USAGE_ACCESS_SETTINGS",
        "android.settings.action.MANAGE_OVERLAY_PERMISSION",
        "android.settings.ACCESSIBILITY_SETTINGS",
        "android.settings.HOME_SETTINGS",
        "android.settings.MANAGE_DEFAULT_APPS_SETTINGS",
        "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS",
        "android.settings.APP_NOTIFICATION_SETTINGS",
        "android.settings.CHANNEL_NOTIFICATION_SETTINGS",
        "android.settings.VPN_SETTINGS",
        "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS",
        "android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
        "android.app.action.ADD_DEVICE_ADMIN",
    )

    /** An app's own page in Android settings: it has Force stop and Uninstall, so it passes only inside Protection. */
    private const val APP_DETAILS = "android.settings.APPLICATION_DETAILS_SETTINGS"

    /** The Android pages that open right after the PIN: an app's own page, what a daily limit needs, the protection notice. */
    private val OPTION_STEPS = setOf(
        APP_DETAILS,
        "android.settings.USAGE_ACCESS_SETTINGS",
        "android.settings.APP_NOTIFICATION_SETTINGS",
        // Ruwano's own protection notice, from Settings, after the PIN.
        "android.settings.CHANNEL_NOTIFICATION_SETTINGS",
    )

    /** True when an app's options, opened with the PIN, may open [action]; nothing else from there. */
    fun optionStep(action: String?): Boolean = action in OPTION_STEPS

    /**
     * True when an app in front means the person left the step: an ordinary app with an icon, or another home app (not its
     * Recents, on the way back to the step). A helper screen of the phone without an icon is part of the step.
     */
    fun leavesStep(pkg: String, listed: Boolean, essential: Boolean, otherHome: Boolean, recents: Boolean): Boolean =
        !essential && !isSettingsPackage(pkg) && !recents && (listed || otherHome)

    /**
     * True when opening [action] gives the Settings app the short pass of [covers]. Only permission steps do; the
     * Settings home never does (it would open every screen). With [guardian], only while Protection is open with the
     * PIN ([protectionOpen]), so a child cannot open the pass from a page that needs no PIN.
     */
    fun grants(action: String?, guardian: Boolean, protectionOpen: Boolean): Boolean = when (action) {
        null -> false
        APP_DETAILS -> protectionOpen
        in PERMISSION_STEPS -> !guardian || protectionOpen
        else -> false
    }
}
