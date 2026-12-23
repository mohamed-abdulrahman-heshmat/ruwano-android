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

    @Test fun aStartBeginsWithTheLastListAndNeverWithFewerThanWereChosen() {
        val last = setOf("me", CHROME, "com.social")
        assertEquals(last, FilterApps.atStart(last, "me", chosen = null, linksClosed = emptySet()))
        // Chosen while the filter was not running.
        assertEquals(last + "com.new" + EVENTS, FilterApps.atStart(last, "me", chosen = setOf("com.new"), linksClosed = setOf(EVENTS)))
        // The first start ever, or a list that could not be kept: read first.
        assertNull(FilterApps.atStart(null, "me", chosen = setOf("com.new"), linksClosed = emptySet()))
        assertNull(FilterApps.atStart(emptySet(), "me", chosen = null, linksClosed = emptySet()))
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

/** Social sites closed while an app whose links are closed is in front. */
class LinkSitesTest {
    @Test fun closedOnlyWhileAChosenAppIsInFront() {
        assertTrue(LinkSites.closes("www.facebook.com", EVENTS))
        assertTrue(LinkSites.closes("m.facebook.com.", EVENTS))
        assertTrue(LinkSites.closes("LinkedIn.com", EVENTS))
        assertFalse(LinkSites.closes("www.facebook.com", app = null))
    }

    @Test fun otherSitesAndNamesThatOnlyLookAlikeStayOpen() {
        assertFalse(LinkSites.closes("digital-products.online", EVENTS))
        assertFalse(LinkSites.closes("netflix.com", EVENTS))
        assertFalse(LinkSites.closes("notfacebook.com", EVENTS))
        assertFalse(LinkSites.closes("www.youtube.com", EVENTS))
    }

    @Test fun aSocialAppKeepsItsOwnSites() {
        assertFalse(LinkSites.closes("graph.facebook.com", "com.facebook.katana"))
        assertTrue(LinkSites.has("graph.facebook.com."))
        assertFalse(LinkSites.has("notfacebook.com"))
        assertFalse(LinkSites.closes("graph.facebook.com", "com.instagram.android"))
        assertTrue(LinkSites.closes("www.linkedin.com", "com.facebook.katana"))
    }
}

/** Going back from the web screens of an app whose links are closed. */
class LinkClosingTest {
    private val app = EVENTS to "com.example.events.MainActivity"
    private val first = EVENTS to "com.example.events.WebViewActivity"
    private val second = CHROME to TAB
    private val closes = { s: Pair<String, String?> -> s == first || s == second }

    @Test fun aPageThatWentIsClosedAfterOneBack() {
        val closing = LinkClosing(most = 3)
        closing.start(first)
        assertEquals(LinkClosing.Next.Back, closing.next(first, closes))
        assertTrue(closing.on)
        assertEquals(LinkClosing.Next.Closed, closing.next(app, closes))
        assertFalse(closing.on)
    }

    @Test fun aSecondPageThatTheFirstHandsOnToIsClosedToo() {
        val closing = LinkClosing(most = 3)
        closing.start(first)
        assertEquals(LinkClosing.Next.Back, closing.next(first, closes))
        // Not "closed": a web page is still in front.
        assertEquals(LinkClosing.Next.Back, closing.next(second, closes))
        assertEquals(LinkClosing.Next.Closed, closing.next(app, closes))
    }

    @Test fun backIsNeverPressedOnAnotherScreenOrOnNone() {
        val closing = LinkClosing(most = 3)
        closing.start(first)
        assertEquals(LinkClosing.Next.Closed, closing.next(app, closes))
        closing.start(first)
        assertEquals(LinkClosing.Next.Closed, closing.next(null, closes))
        assertFalse(closing.on)
    }

    @Test fun twoPagesThatOpenEachOtherDoNotGoOnForGood() {
        val closing = LinkClosing(most = 3)
        closing.start(first)
        val steps = listOf(first, second, first, second).map { closing.next(it, closes) }
        assertEquals(List(3) { LinkClosing.Next.Back } + LinkClosing.Next.GiveUp, steps)
        assertFalse(closing.on)
        // The next one starts anew.
        closing.start(first)
        assertEquals(LinkClosing.Next.Back, closing.next(first, closes))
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
        for (viewer in listOf("PhotoBrowserActivity", "ImageBrowserActivity", "FileBrowserActivity", "MediaBrowserActivity")) {
            assertFalse(viewer, InAppLinks.isWebScreen("com.example.$viewer"))
        }
        assertFalse(InAppLinks.isWebScreen("com.example.MainActivity"))
        assertFalse(InAppLinks.isWebScreen(null))
    }

    @Test fun aPageDrawnInsideAScreenIsToldByTheWholeKind() {
        assertTrue(InAppLinks.isWebPart("android.webkit.WebView"))
        assertFalse(InAppLinks.isWebPart("android.widget.EditText"))
        assertFalse(InAppLinks.isWebPart("com.example.WebViewHolder"))
        assertFalse(InAppLinks.isWebPart(null))
    }

    @Test fun aDrawnPageThatSlidesAwayIsNotGoneBackFromTwice() {
        val backs = PageBacks(most = 3, settleMs = 600)
        backs.pressed(now = 1_000)
        assertEquals(PageBacks.Next.Wait, backs.seen(now = 1_300))
    }

    @Test fun aDrawnPageThatIsStillThereGetsBackAgainAndThenThePage() {
        val backs = PageBacks(most = 2, settleMs = 600)
        backs.pressed(now = 1_000)
        assertEquals(PageBacks.Next.BackAgain, backs.seen(now = 2_600))
        backs.pressed(now = 2_600)
        assertEquals(PageBacks.Next.Wait, backs.seen(now = 2_900))
        assertEquals(PageBacks.Next.GiveUp, backs.seen(now = 4_200))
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

    @Test fun aTabLeftOpenStillBelongsToItsAppAfterHome() {
        val tabs = LinkTabs()
        tabs.screen(EVENTS, "com.example.events.MainActivity")
        assertEquals(null, tabs.owner)
        tabs.screen(CHROME, TAB)
        assertEquals(EVENTS, tabs.owner)
        tabs.home()
        assertEquals(null, tabs.owner)
        tabs.screen(CHROME, TAB)
        assertEquals(EVENTS, tabs.owner)
        assertTrue(closes(setOf(EVENTS), CHROME, TAB, tabs.owner))
    }

    @Test fun aTabThatWentIsForgotten() {
        val tabs = LinkTabs()
        tabs.screen(EVENTS, "com.example.events.MainActivity")
        tabs.screen(CHROME, TAB)
        tabs.screen(EVENTS, "com.example.events.MainActivity")
        tabs.home()
        tabs.screen(CHROME, TAB)
        assertEquals(null, tabs.owner)
    }

    @Test fun withTabsOpenInTwoAppsTheOneOpenedFromHomeOwnsIt() {
        val tabs = LinkTabs()
        for (app in listOf(EVENTS, "com.other")) {
            tabs.screen(app, "$app.MainActivity")
            tabs.screen(CHROME, TAB)
            assertEquals(app, tabs.owner)
            tabs.home()
        }
        tabs.screen(CHROME, TAB, launched = EVENTS)
        assertEquals(EVENTS, tabs.owner)
        // Recents gives no name: the app that was in front before it, then the last tab seen.
        tabs.screen("com.home", "com.android.quickstep.RecentsActivity")
        tabs.screen(CHROME, TAB)
        assertEquals(EVENTS, tabs.owner)
    }

    @Test fun aNewTabOfAnotherAppIsItsOwn() {
        val tabs = LinkTabs()
        tabs.screen(EVENTS, "com.example.events.MainActivity")
        tabs.screen(CHROME, TAB)
        tabs.home()
        tabs.screen("com.other", "com.other.MainActivity")
        tabs.screen(CHROME, TAB)
        assertEquals("com.other", tabs.owner)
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
