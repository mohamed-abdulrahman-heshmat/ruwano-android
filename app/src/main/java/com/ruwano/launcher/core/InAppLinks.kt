package com.ruwano.launcher.core

/**
 * Closing the browser inside chosen apps ([AppPrefs.linksClosedIn]). Matched by screen class name only, like the rest
 * of the settings guard (D-14), and by the kind of the part in use for a page drawn inside a screen with an ordinary
 * name ([isWebPart]). Pure, so it is unit-tested.
 */
object InAppLinks {
    /** Parts of the names apps and their libraries give the screen that shows a web page. */
    private val webScreens = listOf(
        "WebView", "InAppBrowser", "InAppWeb", "WebBrowser", "WebActivity", "WebPage", "BrowserActivity",
        // Facebook, Messenger and Instagram: com.facebook.browser.lite.BrowserLiteActivity.
        "BrowserLite",
    )

    /** Screens that show files or pictures and are named like a browser (com.example.PhotoBrowserActivity). */
    private val viewer = Regex("(file|folder|media|photo|image|picture|gallery|album|video)s?Browser", RegexOption.IGNORE_CASE)

    private val handOver = listOf("IntentDispatcher", "ChromeLauncher", "IntentReceiver")

    /** An app's own screen for web pages. The simple name only: a Java package named "webview" is not a match. */
    fun isWebScreen(className: String?): Boolean {
        val simple = className?.substringAfterLast('.') ?: return false
        return webScreens.any { simple.contains(it, ignoreCase = true) } && !viewer.containsMatchIn(simple)
    }

    /**
     * A web page drawn inside an app's own screen: Android names the kind of the part that takes the focus. The whole
     * name, because every web view gives this one, also one an app has made its own version of.
     */
    fun isWebPart(className: String?): Boolean = className == "android.webkit.WebView"

    /**
     * The app a browser tab would belong to, after the screen [className] of [pkg] came to the front. A browser tab
     * is drawn by the browser, so Android names the browser and not the app that opened it: the app is the one in
     * front before. The tab itself and Recents do not replace it.
     */
    fun opener(current: String?, pkg: String, className: String?): String? = when {
        SettingsGuard.isInAppBrowserTab(className) -> current
        passesBy(className) -> current
        else -> pkg
    }

    fun isRecents(className: String?): Boolean =
        className != null && className.substringAfterLast('.').contains("Recents", ignoreCase = true)

    /** Recents, or the browser's own screen that hands a link on to its tab: neither is an app being used. */
    fun passesBy(className: String?): Boolean =
        isRecents(className) || className != null && handOver.any { className.substringAfterLast('.').contains(it, ignoreCase = true) }

    /**
     * Whether the screen that came to the front is the in-app browser of a chosen app.
     * @param opener the app in front before it ([opener]).
     * @param isStartScreen the screen [pkg] starts with: an app that is a web page as a whole is not closed by this.
     */
    fun closes(chosen: Set<String>, pkg: String, className: String?, opener: String?, isStartScreen: Boolean): Boolean = when {
        chosen.isEmpty() || isStartScreen -> false
        SettingsGuard.isInAppBrowserTab(className) -> opener != null && opener in chosen
        else -> pkg in chosen && isWebScreen(className)
    }
}

/**
 * The app the browser tab in front belongs to. Going to Home leaves a tab open in its app: opening the app again brings
 * the tab back, with Ruwano in front before it and not the app. So an app whose tab was not seen to go is remembered,
 * until one of its own screens comes to the front. Pure, so it is unit-tested. One thread only.
 */
class LinkTabs {
    /** The app in front before ([InAppLinks.opener]). */
    private var opener: String? = null

    /** Apps with a tab that may still be open, the last one seen at the end. */
    private val left = LinkedHashSet<String>()

    /** Home or Recents was in front since: what comes now may be an app where the person left it. */
    private var away = false

    /** Whose tab is in front; null when none is, or nobody can tell. */
    var owner: String? = null
        private set

    /** One of Ruwano's own screens came to the front. */
    fun home() {
        opener = null
        owner = null
        away = true
    }

    /** The screen [className] of [pkg] came to the front. [launched]: the app last opened from Ruwano's Home. */
    fun screen(pkg: String, className: String?, launched: String? = null) {
        val before = opener
        val next = InAppLinks.opener(before, pkg, className)
        if (SettingsGuard.isInAppBrowserTab(className)) {
            val app = if (away) listOf(launched, before).firstOrNull { it in left } ?: left.lastOrNull() ?: before else before
            opener = app
            owner = app
            away = false
            if (app != null) {
                left.remove(app)
                left.add(app)
            }
            return
        }
        owner = null
        opener = next
        when {
            // Recents, or the browser's own screen that hands a link on.
            InAppLinks.passesBy(className) -> if (InAppLinks.isRecents(className)) away = true
            else -> {
                away = false
                left.remove(pkg)
            }
        }
    }
}

/**
 * Going back from a web page an app draws inside its own screen. The screen's name stays the same when the page is gone,
 * so the page's own signs of life tell it: one that still shows itself [settleMs] after Back is still there. A page can
 * hold on to Back (LinkedIn's loads itself again each time, phone test of 2026-12-22), so Back is pressed at most [most]
 * times. Times are in milliseconds since any fixed start.
 */
class PageBacks(private val most: Int, private val settleMs: Long) {
    enum class Next { Wait, BackAgain, GiveUp }

    private var backs = 0
    private var pressedAt = 0L

    fun pressed(now: Long) {
        backs++
        pressedAt = now
    }

    /** The page took the focus or changed. While it slides away it still does, so the first moments do not count. */
    fun seen(now: Long): Next = when {
        now - pressedAt < settleMs -> Next.Wait
        backs >= most -> Next.GiveUp
        else -> Next.BackAgain
    }
}
