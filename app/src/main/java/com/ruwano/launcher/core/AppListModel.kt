package com.ruwano.launcher.core

/** Order, search and scroller letters for the app list. No Android types, so it is unit-testable. */
object AppListModel {
    /** Alphabetical per script: Latin first, then Arabic, each by normalised label. */
    fun sorted(apps: List<AppInfo>): List<AppInfo> =
        apps.sortedWith(compareBy<AppInfo>({ isArabicLabel(it.label) }, { ArabicSearch.normalize(it.label) }))

    fun search(apps: List<AppInfo>, query: String): List<AppInfo> =
        apps.filter { ArabicSearch.matches(query, it.label) }

    /** Letters that actually occur, in list order; Latin upper-cased, Arabic as the unified letter. */
    fun scrollerLetters(apps: List<AppInfo>): List<Char> =
        sorted(apps)
            .mapNotNull { ArabicSearch.normalize(it.label).firstOrNull() }
            .map { if (ArabicSearch.isArabic(it)) it else it.uppercaseChar() }
            .distinct()

    private fun isArabicLabel(label: String): Boolean =
        ArabicSearch.normalize(label).firstOrNull()?.let(ArabicSearch::isArabic) ?: false
}
