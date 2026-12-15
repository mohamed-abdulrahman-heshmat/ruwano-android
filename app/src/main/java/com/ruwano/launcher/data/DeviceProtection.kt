package com.ruwano.launcher.data

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.UserManager
import android.util.Log
import com.ruwano.launcher.R

/** How well Android itself protects the app from being removed. */
enum class UninstallGuard {
    /** Nothing: the app can be uninstalled or its data cleared from Android settings. */
    Off,

    /** Active device admin: Uninstall is disabled until the admin is turned off in Android settings. */
    Admin,

    /** Device owner (set once with adb): uninstall, Clear Data, Force stop and safe mode are blocked. */
    Owner,
}

object DeviceProtection {
    private fun admin(context: Context) = ComponentName(context, RuwanoAdminReceiver::class.java)

    private fun dpm(context: Context): DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun status(context: Context): UninstallGuard = try {
        val d = dpm(context)
        when {
            d.isDeviceOwnerApp(context.packageName) -> UninstallGuard.Owner
            d.isAdminActive(admin(context)) -> UninstallGuard.Admin
            else -> UninstallGuard.Off
        }
    } catch (e: SecurityException) {
        Log.w(TAG, "Could not read device-admin state", e)
        UninstallGuard.Off
    }

    /** True when Android itself refuses installs from outside the app store for this user. */
    fun blocksUnknownSources(context: Context): Boolean = try {
        (context.getSystemService(Context.USER_SERVICE) as UserManager)
            .userRestrictions.getBoolean(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES, false)
    } catch (e: RuntimeException) {
        Log.w(TAG, "Could not read user restrictions", e)
        false
    }

    /**
     * Guardian mode with a device owner: what Android itself refuses on this phone. Other users, a guest, a work
     * profile or a private space would each start with none of Ruwano's limits (audit G4); the date and time and
     * the private DNS setting would undo daily limits and the website filter. A phone that protects its own adult
     * user keeps all of these.
     */
    private fun guardianRestrictions(): List<String> = buildList {
        add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        add(UserManager.DISALLOW_ADD_USER)
        add(UserManager.DISALLOW_ADD_MANAGED_PROFILE)
        // Erasing the phone takes every protection with it (owner, 2026-12-16). A guardian who wants to erase it first
        // turns protection off with the PIN, which clears this.
        add(UserManager.DISALLOW_FACTORY_RESET)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            add(UserManager.DISALLOW_USER_SWITCH)
            add(UserManager.DISALLOW_CONFIG_DATE_TIME)
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) add(UserManager.DISALLOW_CONFIG_PRIVATE_DNS)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            add(UserManager.DISALLOW_ADD_PRIVATE_PROFILE)
        }
    }

    /** The system screen that asks the person to make Ruwano a device admin. */
    fun addAdminIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin(context))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.guard_explanation))

    /**
     * Device owner only: block uninstall, Clear Data, Force stop and safe mode. With [guardian], Android
     * itself also refuses installs from outside the app store (finding P3), new users, a guest, profiles, and
     * date, time and private DNS changes; a phone that protects its own adult user keeps that freedom. Safe to
     * call repeatedly.
     */
    fun harden(context: Context, guardian: Boolean) {
        // Each step is tried on its own: a restriction this phone does not know, or a refusal right now, leaves the
        // others in place. Called after every save of the lock state, off the main thread, where an error would end
        // the app.
        val d = dpm(context)
        if (step("check device owner") { d.isDeviceOwnerApp(context.packageName) } != true) return
        val a = admin(context)
        step("block uninstall") { d.setUninstallBlocked(a, context.packageName, true) }
        step("block app control") { d.addUserRestriction(a, UserManager.DISALLOW_APPS_CONTROL) }
        step("block safe boot") { d.addUserRestriction(a, UserManager.DISALLOW_SAFE_BOOT) }
        // Android keeps Ruwano as the home app; choosing another launcher in settings has no effect
        // (user test 2, P9). Only a device owner can do this.
        val home = android.content.IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        step("keep the home app") {
            d.clearPackagePersistentPreferredActivities(a, context.packageName) // harden() runs often: no duplicates
            d.addPersistentPreferredActivity(a, home, ComponentName(context, com.ruwano.launcher.MainActivity::class.java))
        }
        for (r in guardianRestrictions()) {
            step("set $r") { if (guardian) d.addUserRestriction(a, r) else d.clearUserRestriction(a, r) }
        }
        if (AppPrefsStore.prefs.value.dnsEnabled) lockVpn(context, on = true)
    }

    /**
     * Device owner only: Android keeps the website filter connected and closes its own VPN settings, so the
     * filter cannot be disconnected or forgotten there (user test 3, item 2). Without a device owner Android
     * gives no app this power; the Settings guard covers those screens instead.
     *
     * Not "block connections without VPN": the filter carries name lookups only, and that option would cut
     * every other connection.
     */
    fun lockVpn(context: Context, on: Boolean) {
        try {
            val d = dpm(context)
            if (!d.isDeviceOwnerApp(context.packageName)) return
            val a = admin(context)
            if (on) {
                d.setAlwaysOnVpnPackage(a, context.packageName, false)
                d.addUserRestriction(a, UserManager.DISALLOW_CONFIG_VPN)
            } else {
                d.clearUserRestriction(a, UserManager.DISALLOW_CONFIG_VPN)
                d.setAlwaysOnVpnPackage(a, null, false)
            }
        } catch (e: Exception) {
            // Refused or unsupported on this phone: the filter still works, only without this lock.
            Log.w(TAG, "Could not change the always-on filter setting", e)
        }
    }

    /**
     * Protection was turned off for good: give Android back its normal control over the app. Each step is tried on its
     * own, so one that a phone refuses does not leave the rest (above all stepping down as device owner) undone.
     */
    fun release(context: Context) {
        val d = dpm(context)
        val a = admin(context)
        val owner = step("check device owner") { d.isDeviceOwnerApp(context.packageName) } == true
        if (owner) {
            step("unlock the filter") { lockVpn(context, on = false) }
            step("allow app control") { d.clearUserRestriction(a, UserManager.DISALLOW_APPS_CONTROL) }
            step("allow safe boot") { d.clearUserRestriction(a, UserManager.DISALLOW_SAFE_BOOT) }
            guardianRestrictions().forEach { r -> step("clear $r") { d.clearUserRestriction(a, r) } }
            step("clear the home choice") { d.clearPackagePersistentPreferredActivities(a, context.packageName) }
            step("allow uninstall") { d.setUninstallBlocked(a, context.packageName, false) }
            // Deprecated, but still the only way for a device owner to step down without a factory reset,
            // which is what the documented removal path needs.
            @Suppress("DEPRECATION")
            step("step down as device owner") { d.clearDeviceOwnerApp(context.packageName) }
        } else if (step("check admin") { d.isAdminActive(a) } == true) {
            step("remove admin") { d.removeActiveAdmin(a) }
        }
    }

    /** Runs one device-owner step. A refusal is logged and the next step still runs. */
    private inline fun <T> step(what: String, block: () -> T): T? = try {
        block()
    } catch (e: RuntimeException) {
        Log.w(TAG, "Device protection step failed: $what", e)
        null
    }
}
