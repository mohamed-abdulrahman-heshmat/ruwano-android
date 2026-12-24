package com.ruwano.launcher.data

import android.content.Context
import android.util.Log
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.FilterApps
import com.ruwano.launcher.data.screen.CoverSuggestions

/** Reads which apps the website filter works in (see [FilterApps]). Not on the main thread: it asks about each app. */
object FilterScope {
    /**
     * The apps the filter works in while the person has not chosen: the ones the screen cover suggests, and Google's search.
     * Without those that never look a site up and the phone's own tools: counted as filtered, they said more than is true.
     */
    fun suggested(context: Context, apps: List<AppInfo>): Set<String> {
        return ofItsKind(context, apps).filterTo(LinkedHashSet()) { AppKinds.usesInternet(context, it) }
    }

    private fun ofItsKind(context: Context, apps: List<AppInfo>): Set<String> {
        val all = CoverSuggestions.of(context, apps) + apps.map { it.packageName }.filter { it in FilterApps.ALWAYS_SUGGESTED }
        return if (all.isEmpty()) all else all - AppKinds.tools(context)
    }

    /** The browsers on the phone, none on a phone without one; null when Android did not answer. */
    fun browsers(context: Context): Set<String>? =
        runCatching { CoverSuggestions.browsers(context) }
            .onFailure { Log.w(TAG, "Could not read the browsers: " + it.javaClass.simpleName) }
            .getOrNull()

    /** The apps the filter works in now; null means every app (Android did not answer). */
    fun now(context: Context): Set<String>? {
        AppPrefsStore.init(context)
        val prefs = AppPrefsStore.prefs.value
        val chosen = prefs.filterApps ?: run {
            // Asked anew: the list kept in memory is read again only after this look, and an app installed a moment ago was
            // left out of the filter until the next change. An empty list is an answer that did not come, not a phone with
            // no apps.
            val apps = runCatching { AppRepository.loadApps(context) }.getOrDefault(emptyList()).ifEmpty { AppCatalog.apps.value }
            if (apps.isEmpty()) return null
            suggested(context, apps)
        }
        return FilterApps.covered(context.packageName, browsers(context), chosen, prefs.linksClosedIn)
    }

    /** The apps to open the filter with before [now] is known ([FilterApps.atStart]); null: it has to be read first. */
    fun atStart(context: Context): Set<String>? {
        val prefs = AppPrefsStore.prefs.value
        return FilterApps.atStart(store(context).getStringSet(LAST, null), context.packageName, prefs.filterApps, prefs.linksClosedIn)
    }

    /** The filter works in [apps] now (null: every app). Kept on the phone for the next start. */
    fun remember(context: Context, apps: Set<String>?) = store(context).edit().putStringSet(LAST, apps).apply()

    /** The running filter has an app to work in besides Ruwano. True when it works in every app or its list is not known. */
    fun hasApps(context: Context): Boolean =
        store(context).getStringSet(LAST, null)?.any { it != context.packageName } ?: true

    /** The filter was turned off: its list is not kept. */
    fun forget(context: Context) = store(context).edit().clear().apply()

    private fun store(context: Context) = context.applicationContext.getSharedPreferences("ruwano_filter_scope", Context.MODE_PRIVATE)

    private const val LAST = "last"

    /**
     * A newly installed app of the suggested kinds joins a list the person chose, as it does for the screen cover:
     * otherwise a new app of the same kind was a way around it. Also one that does not use the internet yet: an update can add
     * that, and nothing asks about an app again when it is updated.
     */
    fun joinIfSuggested(context: Context, pkg: String, label: String) {
        if (AppPrefsStore.prefs.value.filterApps == null) return
        if (pkg !in ofItsKind(context, listOf(AppInfo(packageName = pkg, label = label)))) return
        AppPrefsStore.update { p -> p.filterApps?.let { p.copy(filterApps = it + pkg) } ?: p }
    }
}
