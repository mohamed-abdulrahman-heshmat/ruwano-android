package com.ruwano.launcher.data

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log

/**
 * Opens Android settings screens without ever crashing the launcher (finding P1).
 *
 * Many special-access screens are optional: Android documents that "a matching Activity may not exist", and
 * OEM or Go-edition phones often leave them out or accept only the form without a `package:` URI. Each
 * screen is tried in order; the first one that opens wins. When none opens, the caller shows a message.
 */
object SystemScreens {
    private fun pkg(c: Context): Uri = Uri.fromParts("package", c.packageName, null)

    fun usageAccess(c: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkg(c)),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c)),
    )

    fun overlay(c: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg(c)),
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c)),
    )

    fun accessibility(): List<Intent> = listOf(
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )

    /** Android's list of the apps that may see notifications. */
    fun notificationAccess(): List<Intent> = listOf(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

    /** Android's page for Ruwano itself. */
    fun ownAppInfo(c: Context): List<Intent> = listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(c)))

    /**
     * From Android 13, Notification access is greyed out for an app that no store installed, until "Allow restricted settings" is
     * chosen on its App info page. Android does not tell the app whether that was done.
     */
    fun mayBeRestricted(c: Context): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33) return false
        val source = runCatching { c.packageManager.getInstallSourceInfo(c.packageName).packageSource }.getOrNull()
        return source != android.content.pm.PackageInstaller.PACKAGE_SOURCE_STORE
    }

    /** Returns true when one of [intents] opened; false when the phone offers none of them. */
    fun open(c: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                // From an Activity, start in its task: Android's "add device admin" screen refuses to
                // run as a new task. Only a non-Activity context needs the flag.
                val start = Intent(intent)
                if (activityOf(c) == null) start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                c.startActivity(start)
                noteOpened()
                return true
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No screen for ${intent.action}", e)
            } catch (e: SecurityException) {
                Log.w(TAG, "Screen refused for ${intent.action}", e)
            }
        }
        return false
    }

    /** When an Android screen last opened (elapsed realtime); 0 before any. */
    @Volatile var lastOpenedAt = 0L
        private set

    /** An Android screen was started (by [open], or by a caller that starts it itself). */
    fun noteOpened() {
        lastOpenedAt = android.os.SystemClock.elapsedRealtime()
    }

    private tailrec fun activityOf(c: Context?): android.app.Activity? = when (c) {
        is android.app.Activity -> c
        is android.content.ContextWrapper -> activityOf(c.baseContext)
        else -> null
    }

    /**
     * Android 10+ Go-edition (low-RAM) phones cannot grant display-over-other-apps at all, so the app watcher
     * can never run there. The Settings guard still works and covers the same apps.
     */
    fun watcherSupported(c: Context): Boolean {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return true
        return !(android.os.Build.VERSION.SDK_INT >= 29 && am.isLowRamDevice)
    }
}
