package com.ruwano.launcher.core

import java.text.Collator
import java.text.CollationKey
import java.text.Normalizer
import java.util.Locale

/** Order, search and scroller letters for the app list. No Android types, so it is unit-testable. */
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

    /** Letters that actually occur, in list order. Latin upper-cased with accents folded; Arabic as the unified letter. */
    fun scrollerLetters(apps: List<AppInfo>, locale: Locale = Locale.getDefault()): List<Char> =
        sorted(apps, locale).mapNotNull { initialOf(it.label) }.distinct()

    internal fun initialOf(label: String): Char? {
        val first = ArabicSearch.normalize(label).firstOrNull() ?: return null
        if (ArabicSearch.isArabic(first)) return first
        val folded = Normalizer.normalize(first.toString(), Normalizer.Form.NFD).first()
        return folded.uppercaseChar()
    }

    private fun isArabicLabel(label: String): Boolean =
        ArabicSearch.normalize(label).firstOrNull()?.let(ArabicSearch::isArabic) ?: false
}
