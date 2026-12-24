package com.ruwano.launcher.data.screen

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import com.ruwano.launcher.core.AppInfo

/**
 * The apps suggested first when the person chooses where the screen cover works: browsers, the apps that tell
 * Android they are about social life, video, photos or news, and a few well-known apps full of pictures of
 * people that do not say so. Read from the phone only; a suggestion is never chosen for the person.
 */
object CoverSuggestions {
    /** Not on the main thread: it asks Android about each app. */
    fun of(context: Context, apps: List<AppInfo>): Set<String> {
        val pm = context.packageManager
        val browsers = runCatching { browsers(context) }.getOrDefault(emptySet())
        return apps.mapNotNullTo(LinkedHashSet()) { app ->
            val p = app.packageName
            val category = runCatching { pm.getApplicationInfo(p, 0).category }.getOrDefault(ApplicationInfo.CATEGORY_UNDEFINED)
            p.takeIf { it in browsers || it in KNOWN || category in PICTURE_CATEGORIES }
        }
    }

    /** The apps that open any web page. */
    fun browsers(context: Context): Set<String> =
        context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(ANY_PAGE)).addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.MATCH_ALL)
            .mapTo(HashSet()) { it.activityInfo.packageName }

    /**
     * A-01: a newly installed app of the suggested kinds joins the cover by itself, once the person uses the cover
     * (has chosen at least one app). Otherwise a new browser was a way around it. Not on the main thread.
     */
    fun addIfSuggested(context: Context, pkg: String, label: String): Boolean {
        val store = CoverSettingsStore
        val now = store.loaded(context).value
        if (now.apps.isEmpty() || pkg in now.apps) return false
        val app = AppInfo(packageName = pkg, label = label)
        if (pkg !in of(context, listOf(app))) return false
        // Through request, not update: a looser choice that waits is a copy of the choices, and it replaced them when
        // its wait ended, which took this app off again. Adding an app is stricter, so it still applies at once.
        store.request(context) { it.copy(apps = it.apps + pkg) }
        return true
    }

    /** Any web page: apps that open every link are browsers; an app that opens only its own site is not. */
    private const val ANY_PAGE = "https://example.com/"

    private val PICTURE_CATEGORIES = setOf(
        ApplicationInfo.CATEGORY_SOCIAL,
        ApplicationInfo.CATEGORY_VIDEO,
        ApplicationInfo.CATEGORY_IMAGE,
        ApplicationInfo.CATEGORY_NEWS,
    )

    /** Whether [pkg] is about social life or news, by what it tells Android ([category]) or because it is known. */
    fun isSocial(pkg: String, category: Int?): Boolean =
        category == ApplicationInfo.CATEGORY_SOCIAL || category == ApplicationInfo.CATEGORY_NEWS || pkg in KNOWN && pkg !in KNOWN_NOT_SOCIAL

    fun isKnown(pkg: String): Boolean = pkg in KNOWN

    private val KNOWN_NOT_SOCIAL = setOf("com.google.android.apps.photos", "com.android.vending")

    private val KNOWN = setOf(
        "com.instagram.android", "com.instagram.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
        "com.facebook.katana", "com.facebook.lite", "com.google.android.youtube", "com.snapchat.android",
        "com.twitter.android", "com.reddit.frontpage", "com.pinterest", "com.tumblr", "org.telegram.messenger",
        "com.whatsapp", "com.google.android.apps.photos", "video.like", "com.kwai.video", "sg.bigo.live",
        // UX plan A-02 (package names to confirm on test phones).
        "com.android.vending", "org.telegram.messenger.web", "org.thunderdog.challegram", "com.discord",
        "com.instagram.barcelona",
        // Large around the world, and many of them do not tell Android what they are (owner, 2026-12-24: the app is for
        // people everywhere, not for one phone). Social and messages:
        "com.facebook.orca", "com.whatsapp.w4b", "com.linkedin.android", "com.vkontakte.android", "ru.ok.android",
        "com.tencent.mm", "com.sina.weibo", "jp.naver.line.android", "com.kakao.talk", "com.viber.voip",
        "com.imo.android.imoim", "com.zing.zalo", "org.thoughtcrime.securesms", "in.mohalla.sharechat", "com.bereal.ft",
        "xyz.blueskyweb.app", "com.quora.android", "com.ninegag.android.app",
        // Meeting people:
        "com.tinder", "com.bumble.app", "com.badoo.mobile",
        // Video:
        "in.mohalla.video", "com.netflix.mediaclient", "tv.twitch.android.app", "com.dailymotion.dailymotion", "net.mbc.shahid",
    )
}
