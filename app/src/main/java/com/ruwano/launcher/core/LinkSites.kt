package com.ruwano.launcher.core

/**
 * Social sites the website filter closes while an app whose links are closed ([AppPrefs.linksClosedIn]) is in front.
 *
 * Some apps draw a web page inside their own screen and tell Android nothing about it: no screen name, and no kind of
 * part until the page is touched (DPC, phone test of 2026-12-22). The page still has to look its site up, and these apps
 * are always in the filter, so there it can be closed. The filter cannot know a link from the app's own site; these are
 * sites that are almost never the app's own. YouTube is left out: apps show their own videos with it, and the filter
 * keeps its strict mode on.
 */
object LinkSites {
    /** [sites] of one company, and how the package names of its own apps start: those need their sites to work. */
    private class Group(val sites: List<String>, val ownApps: List<String>) {
        fun has(host: String) = sites.any { host == it || host.endsWith(".$it") }
    }

    private val groups = listOf(
        Group(
            listOf(
                "facebook.com", "fb.com", "fb.me", "fb.watch", "facebook.net", "messenger.com", "m.me",
                "instagram.com", "instagr.am", "threads.net", "threads.com",
            ),
            listOf("com.facebook.", "com.instagram.", "com.whatsapp"),
        ),
        Group(listOf("linkedin.com", "lnkd.in"), listOf("com.linkedin.")),
        Group(listOf("x.com", "twitter.com", "t.co"), listOf("com.twitter.")),
        Group(listOf("tiktok.com"), listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.")),
        Group(listOf("snapchat.com"), listOf("com.snapchat.")),
        Group(listOf("reddit.com", "redd.it"), listOf("com.reddit.")),
        Group(listOf("pinterest.com", "pin.it"), listOf("com.pinterest")),
        Group(listOf("tumblr.com"), listOf("com.tumblr")),
        Group(listOf("discord.com", "discord.gg"), listOf("com.discord")),
        Group(listOf("telegram.org", "telegram.me", "t.me"), listOf("org.telegram.")),
        Group(listOf("vk.com"), listOf("com.vkontakte.")),
    )

    /**
     * Whether [name] is one of these sites, whoever asks. Android keeps an answer and gives it to the next app without
     * asking the filter, so these answers must be short-lived while any app has its links closed.
     */
    fun has(name: String): Boolean {
        val host = name.trim('.').lowercase()
        return groups.any { it.has(host) }
    }

    /** Whether [name] is closed while [app], an app whose links are closed, is in front; null: no such app is. */
    fun closes(name: String, app: String?): Boolean {
        app ?: return false
        val host = name.trim('.').lowercase()
        return groups.any { g -> g.ownApps.none { app.startsWith(it) } && g.has(host) }
    }
}
