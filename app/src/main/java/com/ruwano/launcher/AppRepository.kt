package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel

object AppRepository {
    /** All apps with a launcher icon, ordered by [AppListModel]. Own package excluded. */
    fun loadApps(context: Context): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val all = pm.queryIntentActivities(intent, 0)
            .map { AppInfo(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
            .filter { it.packageName != context.packageName }
            .distinctBy { it.packageName }
        return AppListModel.sorted(all)
    }

    fun launch(context: Context, app: AppInfo) {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
