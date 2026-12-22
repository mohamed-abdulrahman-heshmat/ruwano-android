package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHROME = "com.android.chrome"
private const val EVENTS = "com.example.events"
private const val TAB = "org.chromium.chrome.browser.customtabs.CustomTabActivity"

/** Which apps the website filter works in. */
class FilterAppsTest {
    @Test fun browsersClosedLinksAndRuwanoAreAlwaysIn() {
        val all = FilterApps.covered("me", setOf(CHROME), chosen = setOf("com.social"), linksClosed = setOf(EVENTS))
        assertEquals(setOf("me", CHROME, "com.social", EVENTS), all)
        // Every chosen app taken out: the browsers stay.
        assertEquals(setOf("me", CHROME), FilterApps.covered("me", setOf(CHROME), emptySet(), emptySet()))
    }

    @Test fun noAnswerAboutBrowsersMeansEveryApp() {
        assertNull(FilterApps.covered("me", null, setOf("com.social"), emptySet()))
    }

    @Test fun aPhoneWithoutABrowserFiltersTheChosenAppsOnly() {
        assertEquals(setOf("me", "com.social"), FilterApps.covered("me", emptySet(), setOf("com.social"), emptySet()))
        assertEquals(setOf("me"), FilterApps.covered("me", emptySet(), emptySet(), emptySet()))
    }

    @Test fun theFirstChangeStartsFromTheSuggestedApps() {
        val suggested = setOf("a", "b")
        assertEquals(setOf("b"), AppPrefs().setFilterApp("a", on = false, suggested = suggested).filterApps)
        assertEquals(setOf("a", "b", "c"), AppPrefs().setFilterApp("c", on = true, suggested = suggested).filterApps)
        // Chosen once: the suggestions no longer count.
        assertEquals(setOf("x", "c"), AppPrefs(filterApps = setOf("x")).setFilterApp("c", on = true, suggested = suggested).filterApps)
    }

    @Test fun notChosenAndAllTakenOutAreSavedApart() {
        fun saved(p: AppPrefs) = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertNull(saved(AppPrefs()).filterApps)
        assertEquals(emptySet<String>(), saved(AppPrefs(filterApps = emptySet())).filterApps)
        val p = AppPrefs(filterApps = setOf("a", "b"), linksClosedIn = setOf(EVENTS))
        assertEquals(p, saved(p))
        // A save from before this choice existed.
        assertNull(AppPrefsCodec.decode("dns=true").filterApps)
    }

    @Test fun removingAnAppKeepsItsChoiceAndEndingProtectionClearsThem() {
        val p = AppPrefs(filterApps = setOf("a"), linksClosedIn = setOf("a"))
        val pruned = p.prune(installed = emptySet(), nowMs = 0)
        assertEquals(setOf("a"), pruned.filterApps)
        assertEquals(setOf("a"), pruned.linksClosedIn)
        assertNull(p.clearRestrictions().filterApps)
        assertTrue(p.clearRestrictions().linksClosedIn.isEmpty())
    }
}

/** Closing the browser inside chosen apps. */
class InAppLinksTest {
    private fun closes(chosen: Set<String>, pkg: String, cls: String?, opener: String? = null, start: Boolean = false) =
        InAppLinks.closes(chosen, pkg, cls, opener, start)

    @Test fun webScreensAreToldByTheirOwnNameOnly() {
        assertTrue(InAppLinks.isWebScreen("com.example.ui.WebViewActivity"))
        assertTrue(InAppLinks.isWebScreen("com.facebook.browser.lite.BrowserLiteActivity"))
        assertTrue(InAppLinks.isWebScreen("com.pichillilorenzo.flutter_inappwebview.InAppBrowserActivity"))
        assertFalse(InAppLinks.isWebScreen("com.example.webview.MainActivity"))
        assertFalse(InAppLinks.isWebScreen("com.example.MainActivity"))
        assertFalse(InAppLinks.isWebScreen(null))
    }

    @Test fun aBrowserTabBelongsToTheAppBeforeIt() {
        var opener: String? = null
        opener = InAppLinks.opener(opener, EVENTS, "com.example.events.MainActivity")
        opener = InAppLinks.opener(opener, CHROME, TAB)
        assertEquals(EVENTS, opener)
        assertTrue(closes(setOf(EVENTS), CHROME, TAB, opener))
        assertFalse(closes(setOf("com.other"), CHROME, TAB, opener))
        // Chrome handing the link to its tab, and Recents, are not another app.
        assertEquals(EVENTS, InAppLinks.opener(EVENTS, CHROME, "com.google.android.apps.chrome.IntentDispatcher"))
        assertEquals(EVENTS, InAppLinks.opener(EVENTS, "com.home", "com.android.quickstep.RecentsActivity"))
        // The browser itself opened: its pages are not an in-app browser of the app before.
        assertEquals(CHROME, InAppLinks.opener(EVENTS, CHROME, "org.chromium.chrome.browser.ChromeTabbedActivity"))
    }

    @Test fun onlyChosenAppsAndNeverTheirStartScreen() {
        val web = "com.example.events.WebViewActivity"
        assertTrue(closes(setOf(EVENTS), EVENTS, web))
        assertFalse(closes(emptySet(), EVENTS, web))
        assertFalse(closes(setOf("com.other"), EVENTS, web))
        assertFalse(closes(setOf(EVENTS), EVENTS, web, start = true))
        assertFalse(closes(setOf(EVENTS), EVENTS, "com.example.events.MainActivity"))
        assertFalse(closes(setOf(EVENTS), CHROME, TAB, opener = null))
    }
}
