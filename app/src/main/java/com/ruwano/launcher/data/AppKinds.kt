package com.ruwano.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppTraits
import com.ruwano.launcher.core.FilterApps
import com.ruwano.launcher.core.InAppLinks
import com.ruwano.launcher.data.screen.CoverSuggestions

/** Reads [AppTraits] from Android: what an app declares, never what it shows. Not on the main thread: it asks about each app. */
object AppKinds {
    fun read(context: Context, apps: List<AppInfo>): Map<String, AppTraits> {
        val pm = context.packageManager
        val browsers = runCatching { CoverSuggestions.browsers(context) }.getOrDefault(emptySet())
        val tools = tools(context)
        // Its web pages are its terms and help.
        val settings = answering(pm, Intent(Settings.ACTION_SETTINGS))
        val galleries = galleries(pm)
        val people = CoverSuggestions.of(context, apps)
        val filtered = FilterScope.suggested(context, apps)
        return apps.associate { app ->
            val pkg = app.packageName
            val info = info(pm, pkg, PackageManager.GET_ACTIVITIES or PackageManager.GET_PERMISSIONS)
            val system = isSystem(info?.applicationInfo)
            pkg to AppTraits(
                browser = pkg in browsers,
                system = system,
                tool = pkg in tools,
                internet = usesInternet(info),
                webScreen = pkg !in settings && info?.activities.orEmpty().any { InAppLinks.isWebScreen(it.name) },
                social = CoverSuggestions.isSocial(pkg, info?.applicationInfo?.category),
                people = pkg in people || system && pkg in galleries,
                filteredFirst = pkg in filtered,
            )
        }
    }

    /**
     * The phone's own tools. Only those that came with it: an app from the store that calls itself a calculator may be a
     * place to hide pictures or a browser, so it stays on offer. Nor the gallery where it is the camera too: it shows pictures.
     */
    fun tools(context: Context): Set<String> {
        val pm = context.packageManager
        val asked = listOf(
            Intent(Settings.ACTION_SETTINGS),
            Intent(Intent.ACTION_DIAL),
            Intent(AlarmClock.ACTION_SHOW_ALARMS),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            main(Intent.CATEGORY_APP_CALCULATOR),
            main(Intent.CATEGORY_APP_CALENDAR),
            main(Intent.CATEGORY_APP_CONTACTS),
        )
        val galleries = galleries(pm)
        return asked.flatMapTo(HashSet()) { answering(pm, it) }
            // Google's search and the known apps may answer one of these too: that never takes them out of the filter.
            .filterTo(HashSet()) { it !in FilterApps.ALWAYS_SUGGESTED && !CoverSuggestions.isKnown(it) && it !in galleries && isSystem(app(pm, it)) }
    }

    /** Whether [pkg] asks for the internet. True when Android did not answer. */
    fun usesInternet(context: Context, pkg: String): Boolean =
        usesInternet(info(context.packageManager, pkg, PackageManager.GET_PERMISSIONS))

    private fun usesInternet(info: PackageInfo?): Boolean =
        info == null || info.requestedPermissions.orEmpty().contains(android.Manifest.permission.INTERNET)

    private fun galleries(pm: PackageManager): Set<String> =
        answering(pm, main(Intent.CATEGORY_APP_GALLERY)) +
            answering(pm, Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://media/external/images/media/1"), "image/jpeg"))

    private fun main(category: String) = Intent(Intent.ACTION_MAIN).addCategory(category)

    private fun answering(pm: PackageManager, intent: Intent): Set<String> =
        runCatching { pm.queryIntentActivities(intent, 0).mapTo(HashSet()) { it.activityInfo.packageName } }.getOrDefault(HashSet())

    private fun info(pm: PackageManager, pkg: String, flags: Int): PackageInfo? = runCatching { pm.getPackageInfo(pkg, flags) }.getOrNull()

    private fun app(pm: PackageManager, pkg: String): ApplicationInfo? = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()

    private fun isSystem(info: ApplicationInfo?) = info != null && info.flags and ApplicationInfo.FLAG_SYSTEM != 0
}
