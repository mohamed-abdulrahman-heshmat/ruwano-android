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
                val pkg = it.activityInfo.packageName
                AppInfo(it.loadLabel(pm).toString(), pkg, essential = pkg in essentials)
            }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
        return AppListModel.sorted(all)
    }

    /**
     * Every app that answers the dial, still-camera or Settings intents. An essential app with no launcher
     * entry is not listed (it could not be started from here); check this on the test devices.
     *
     * Each intent is queried on its own: an OEM quirk or a `SecurityException` on any one of these three
     * (seen in the wild on heavily customised dialers/camera apps) must only cost that one essential mark,
     * never blank the entire app list — before this, one bad query here threw out of [loadApps], which
     * [com.ruwano.launcher.data.AppCatalog] caught by silently keeping whatever list it had (empty, on a
     * cold start), with no retry.
     */
    private fun essentialPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "", null)),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Settings.ACTION_SETTINGS),
        )
        return intents
            .flatMap {
                try {
                    pm.queryIntentActivities(it, PackageManager.MATCH_DEFAULT_ONLY)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Essential-app query failed for ${it.action}", e)
                    emptyList()
                }
            }
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .toSet()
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

    /** True when Ruwano is the app the system opens for web links. */
    fun isDefaultBrowser(context: Context): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            resolved?.activityInfo?.packageName == context.packageName
        } catch (e: Exception) {
            Log.w(TAG, "isDefaultBrowser check failed", e)
            false
        }
    }

    fun launch(context: Context, app: AppInfo) {
        try {
            val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Could not launch ${app.packageName}", e)
        }
    }
}
