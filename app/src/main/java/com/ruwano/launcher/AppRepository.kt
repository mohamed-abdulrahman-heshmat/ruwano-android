package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.data.TAG

object AppRepository {
    /** An app's name as last read, with the file it was read from (an update installs a new one). */
    private class Label(val source: String?, val text: String)

    private val labels = java.util.concurrent.ConcurrentHashMap<String, Label>()

    /**
     * Reading an app's name loads that app's resources, the slow part of [loadApps]; the list is loaded again
     * after every install, update or removal of any app. Names are kept, and read again only for the app that
     * changed ([forgetLabels]) or for all of them when the phone's language changes.
     */
    fun forgetLabels(pkg: String?) {
        if (pkg == null) labels.clear() else labels.keys.removeIf { it.startsWith("$pkg/") }
    }

    /**
     * All apps with a launcher icon, ordered by [AppListModel]. Own package excluded.
     * Apps that handle the dialer, camera or Settings intents are marked essential (brief D-19).
     */
    fun loadApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val essentials = essentialPackages(context)
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val all = pm.queryIntentActivities(intent, 0)
            .map {
                val activity = it.activityInfo
                val pkg = activity.packageName
                val key = pkg + "/" + activity.name
                val source = activity.applicationInfo?.sourceDir
                val label = labels[key]?.takeIf { l -> l.source == source }?.text
                    ?: it.loadLabel(pm).toString().also { text -> labels[key] = Label(source, text) }
                AppInfo(label, pkg, essential = pkg in essentials)
            }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
        return AppListModel.sorted(all)
    }

    /**
     * The phone's own apps that answer the dial, still-camera or Settings intents, plus the app the person chose
     * as the default for each. Any app can declare those intents, so a downloaded app that does (a camera app, a
     * dialer, or anything else) is not essential just for that: it would skip the approved list, pauses, hiding
     * and the gate.
     */
    fun essentialPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "", null)),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Settings.ACTION_SETTINGS),
        )
        val systemFlags = android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        return intents
            .flatMap { intent ->
                try {
                    val system = pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                        .filter { (it.activityInfo.applicationInfo.flags and systemFlags) != 0 }
                        .map { it.activityInfo.packageName }
                    // The chosen default; "android" is the chooser shown when there is none.
                    val chosen = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                    // Under a guardian a downloaded app made default (the child taps "Always") never counts: it
                    // would skip the approved list. Elsewhere the person's own choice of dialer or camera counts.
                    val guardian = com.ruwano.launcher.data.LockEngineProvider.get(context).mode == com.ruwano.launcher.core.Mode.Guardian
                    system + listOfNotNull(chosen?.takeIf { it != "android" && (!guardian || it in system) })
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Essential-app query failed for ${intent.action}", e)
                    emptyList()
                }
            }
            .filter { it != context.packageName }
            .toSet()
    }

    /**
     * Other apps that can be the home screen. Essentials are left out: Android's Settings app registers a
     * fallback home screen of its own, and it must never be treated as a launcher.
     */
    fun otherHomePackages(context: Context): Set<String> = try {
        val essentials = essentialPackages(context)
        context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName && it !in essentials && !it.contains("settings", ignoreCase = true) }
            .toSet()
    } catch (e: RuntimeException) {
        Log.w(TAG, "Home-app query failed", e)
        emptySet()
    }

    /** True when Ruwano is the app the system opens for the Home button. */
    fun isDefaultHome(context: Context): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName == context.packageName
        } catch (e: Exception) {
            Log.w(TAG, "isDefaultHome check failed", e)
            false
        }
    }

    fun launch(context: Context, app: AppInfo) {
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            com.ruwano.launcher.data.GuardState.launched = app.packageName
            context.startActivity(intent)
        } catch (e: Exception) {
            // Not the error itself: its message names the app.
            Log.w(TAG, "Could not launch an app: ${e.javaClass.simpleName}")
        }
    }
}
