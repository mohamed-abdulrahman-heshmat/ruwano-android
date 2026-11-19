package com.ruwano.launcher.core

import java.text.Collator
import java.text.CollationKey
import java.util.Locale

/** Order and search for the app list. No Android types, so it is unit-testable. */
object AppListModel {
    private class Keyed(val app: AppInfo, val arabic: Boolean, val key: CollationKey)

    /**
     * Alphabetical per script, the locale's own script first (Arabic on an Arabic phone, otherwise Latin), each by locale collation of the normalised label
     * (so accented names sort with their base letter). Sort keys are computed once per app.
     */
    fun sorted(apps: List<AppInfo>, locale: Locale = Locale.getDefault()): List<AppInfo> {
        val collator = Collator.getInstance(locale)
        val arabicFirst = locale.language == "ar"
        return apps
            .map { Keyed(it, isArabicLabel(it.label), collator.getCollationKey(ArabicSearch.normalize(it.label))) }
            // The phone's own script first: Arabic names lead on an Arabic phone, Latin names elsewhere (P8).
            .sortedWith(compareBy<Keyed>({ it.arabic != arabicFirst }, { it.key }))
            .map { it.app }
    }

    fun search(apps: List<AppInfo>, query: String): List<AppInfo> =
        apps.filter { ArabicSearch.matches(query, it.label) }

    private fun isArabicLabel(label: String): Boolean =
        ArabicSearch.normalize(label).firstOrNull()?.let(ArabicSearch::isArabic) ?: false
}
