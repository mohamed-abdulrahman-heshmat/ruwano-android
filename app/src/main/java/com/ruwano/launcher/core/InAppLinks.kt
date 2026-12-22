package com.ruwano.launcher.core

/**
 * Closing the browser inside chosen apps ([AppPrefs.linksClosedIn]). Matched by screen class name only, like the rest
 * of the settings guard (D-14): a page drawn inside a screen with an ordinary name is not seen. Pure, so it is
 * unit-tested.
 */
object InAppLinks {
    /** Parts of the names apps and their libraries give the screen that shows a web page. */
    private val webScreens = listOf(
        "WebView", "InAppBrowser", "InAppWeb", "WebBrowser", "WebActivity", "WebPage", "BrowserActivity",
        // Facebook, Messenger and Instagram: com.facebook.browser.lite.BrowserLiteActivity.
        "BrowserLite",
    )

    private val handOver = listOf("IntentDispatcher", "ChromeLauncher", "IntentReceiver")

    /** An app's own screen for web pages. The simple name only: a Java package named "webview" is not a match. */
    fun isWebScreen(className: String?): Boolean {
        val simple = className?.substringAfterLast('.') ?: return false
        return webScreens.any { simple.contains(it, ignoreCase = true) }
    }

    /**
     * The app a browser tab would belong to, after the screen [className] of [pkg] came to the front. A browser tab
     * is drawn by the browser, so Android names the browser and not the app that opened it: the app is the one in
     * front before. The tab itself and Recents do not replace it.
     */
    fun opener(current: String?, pkg: String, className: String?): String? = when {
        SettingsGuard.isInAppBrowserTab(className) -> current
        className != null && className.substringAfterLast('.').contains("Recents", ignoreCase = true) -> current
        // The browser's own screen that hands a link on to its tab.
        className != null && handOver.any { className.substringAfterLast('.').contains(it, ignoreCase = true) } -> current
        else -> pkg
    }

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
