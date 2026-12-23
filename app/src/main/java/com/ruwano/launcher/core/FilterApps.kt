package com.ruwano.launcher.core

/**
 * The apps the website filter works in ([AppPrefs.filterApps]). Android gives the filter only the lookups of these
 * apps; every other app goes on as if there were no filter. Pure, so it is unit-tested.
 */
object FilterApps {
    /** Google's search app: it opens web results itself, and the filter is what keeps SafeSearch on there. */
    val ALWAYS_SUGGESTED = setOf("com.google.android.googlequicksearchbox", "com.google.android.apps.searchlite")

    /**
     * Every browser is always in it, chosen or not: a browser left out, or a new one, would be the way around the
     * filter. The apps whose in-app browser is closed are in it too: a page drawn inside an app that Ruwano cannot
     * recognize is then at least filtered. Ruwano itself is in it, because the check that lookups reach the filter is
     * a lookup of its own.
     *
     * @param chosen the person's choice, or the suggested apps while nothing was chosen.
     * @param browsers empty on a phone without a browser (the owner's has none): the filter then works in the chosen
     * apps only, and a browser joins when it is installed. Null when Android did not answer.
     * @return null when the browsers are not known: the filter then works in every app, never in fewer than it should.
     */
    fun covered(own: String, browsers: Set<String>?, chosen: Set<String>, linksClosed: Set<String>): Set<String>? =
        browsers?.let { it + chosen + linksClosed + own }

    /**
     * The apps to open the filter with before the list is read anew: those of the last time ([last]) and what the person chose
     * since, so never fewer than were chosen. Null without a last time: the list is then read first.
     */
    fun atStart(last: Set<String>?, own: String, chosen: Set<String>?, linksClosed: Set<String>): Set<String>? =
        last?.takeIf { it.isNotEmpty() }?.let { it + chosen.orEmpty() + linksClosed + own }
}
