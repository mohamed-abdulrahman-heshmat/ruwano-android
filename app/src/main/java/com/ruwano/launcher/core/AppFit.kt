package com.ruwano.launcher.core

/** What Android says about an app, as far as it tells where a part of protection has something to do ([AppFit]). */
data class AppTraits(
    val browser: Boolean = false,
    /** Came with the phone. */
    val system: Boolean = false,
    /**
     * One of the phone's own tools: Settings, Phone, Contacts, Camera, Clock, Calendar or Calculator. Never the gallery, also
     * where one app is both that and the camera.
     */
    val tool: Boolean = false,
    /** Asks for the internet. True when Android did not say: an app is never left out on a guess. */
    val internet: Boolean = true,
    /** Has a screen of its own for web pages ([InAppLinks.isWebScreen]). */
    val webScreen: Boolean = false,
    /** Social life or news: full of links. */
    val social: Boolean = false,
    /** Shows pictures and videos of people: what the screen cover suggests, and the phone's gallery. */
    val people: Boolean = false,
    /** Filtered as long as the person has not chosen. */
    val filteredFirst: Boolean = false,
)

/**
 * Which apps each part of protection is offered for (owner, 2026-12-24: all three pages listed every app on the phone, and
 * the person had to know where a part does anything). An app where it can do nothing is not offered. One where it could,
 * without a sign that it does, stands under "More apps": Android does not tell everything, and an app left out for good
 * would be a hole nobody can close. The approved apps are not here: that choice is about every app. Pure, so it is
 * unit-tested.
 */
object AppFit {
    enum class Fit { Suggested, More, No }

    /** The website filter answers lookups, so an app that never asks for a site has nothing to filter. */
    fun filter(t: AppTraits): Fit = when {
        t.browser -> Fit.Suggested
        onlyTool(t) || !t.internet -> Fit.No
        t.tool -> Fit.More
        t.filteredFirst || opensPages(t) -> Fit.Suggested
        else -> Fit.More
    }

    /**
     * Closing links inside a browser would close the browser. A screen for web pages alone is no reason to suggest an app: in
     * a bank, a shop or a taxi app it is where one pays or signs in, and closing it breaks that.
     */
    fun links(t: AppTraits): Fit = when {
        t.browser || onlyTool(t) || !t.internet -> Fit.No
        t.social && !t.tool -> Fit.Suggested
        else -> Fit.More
    }

    /** Pictures need no internet, so an app without it stays under "More apps". */
    fun cover(t: AppTraits): Fit = when {
        t.browser -> Fit.Suggested
        onlyTool(t) -> Fit.No
        t.people && !t.tool -> Fit.Suggested
        else -> Fit.More
    }

    /**
     * A tool that shows web pages is more than a tool: a maker's phone app with a news feed, a mail app that is the calendar
     * too. It waits under "More apps", or nobody could choose it.
     */
    private fun onlyTool(t: AppTraits) = t.tool && !t.webScreen

    /** The apps that came with the phone have such a screen for their terms and help, which says nothing about their use. */
    private fun opensPages(t: AppTraits) = t.webScreen && !t.system
}
