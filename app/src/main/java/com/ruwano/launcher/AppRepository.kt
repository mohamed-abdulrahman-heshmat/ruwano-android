package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel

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
     */
    private fun essentialPackages(context: Context): Set<String> {
        val pm = context.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", "", null)),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            Intent(Settings.ACTION_SETTINGS),
        )
        return intents
            .flatMap { pm.queryIntentActivities(it, PackageManager.MATCH_DEFAULT_ONLY) }
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .toSet()
    }

    /** True when Ruwano is the app the system opens for the Home button. */
    fun isDefaultHome(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /** True when Ruwano is the app the system opens for web links. */
    fun isDefaultBrowser(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val resolved = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun launch(context: Context, app: AppInfo) {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
