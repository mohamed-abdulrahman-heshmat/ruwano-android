package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Covering in chosen apps only: the choice, which app counts as in front, and the reminder. */
class CoverPlacesTest {
    @Test fun removedChosenAppsAreDroppedAndWithNoneLeftEveryAppIsCovered() {
        val s = CoverSettings(apps = setOf("a.chat", "b.video"))
        val one = CoverPlaces.installedOnly(s) { it == "a.chat" }
        assertEquals(setOf("a.chat"), one.apps)
        assertFalse(CoverPlaces.covers(one, "b.video"))
        val none = CoverPlaces.installedOnly(s) { false }
        assertTrue(CoverPlaces.covers(none, "c.other"))
        // Nothing removed: the same settings, so nothing is written.
        assertSame(s, CoverPlaces.installedOnly(s) { true })
    }

    private val social = "com.example.social"
    private val browser = "com.example.browser"
    private val chosen = CoverSettings(apps = setOf(social, browser))

    @Test
    fun theChoiceIsKeptWithTheOtherSettings() {
        assertEquals(chosen, CoverSettings.decode(chosen.encode()))
        val off = chosen.copy(remind = false)
        assertEquals(off, CoverSettings.decode(off.encode()))
        assertEquals(CoverSettings(), CoverSettings.decode(CoverSettings().encode()))
    }

    @Test
    fun settingsSavedBeforeTheChoiceHaveNoAppsYet() {
        // What 0.6.7 and earlier saved: seven parts.
        val old = CoverSettings.decode("Blur,7,High,Faces,false,Women,true")
        assertEquals(CoverStyle.Blur, old.style)
        assertEquals(CoverGender.Women, old.gender)
        assertTrue(old.apps.isEmpty())
        assertTrue(old.remind)
        // A 0.6.8 test build with "All apps" picked: its app list was not in use, so it is not taken.
        assertTrue(CoverSettings.decode("Blur,7,High,Faces,false,Women,true,Everywhere,com.a.b,true").apps.isEmpty())
        assertEquals(setOf("com.a.b"), CoverSettings.decode("Blur,7,High,Faces,false,Women,true,ChosenApps,com.a.b,true").apps)
    }

    @Test
    fun aDamagedAppListKeepsOnlyRealPackageNames() {
        val s = CoverSettings.decode("Pixelate,5,High,Both,false,All,true,ChosenApps,com.a.b|nope||x.y z|org.c_d.e,maybe")
        assertEquals(setOf("com.a.b", "org.c_d.e"), s.apps)
        assertTrue(s.remind)
    }

    @Test
    fun withNoAppChosenEveryAppIsCovered() {
        // Before the first choice, or when every chosen app was removed: every app, as the page says.
        assertTrue(CoverPlaces.covers(CoverSettings(), "com.other"))
        assertFalse(CoverPlaces.limited(CoverSettings()))
        assertTrue(CoverPlaces.limited(chosen))
    }

    @Test
    fun onlyTheChosenAppsAreCovered() {
        assertTrue(CoverPlaces.covers(chosen, social))
        assertTrue(CoverPlaces.covers(chosen, browser))
        assertFalse(CoverPlaces.covers(chosen, "com.other"))
    }

    @Test
    fun anUnknownAppInFrontIsCovered() {
        assertTrue(CoverPlaces.covers(chosen, null))
    }

    @Test
    fun anAppThatComesToTheFrontReplacesTheOneBefore() {
        assertEquals("com.other", next(social, "com.other"))
        assertEquals(social, next("com.other", social))
        assertEquals(social, next(null, social))
    }

    @Test
    fun theKeyboardAndSystemSurfacesKeepTheAppUnderThem() {
        assertEquals(social, next(social, "com.example.keyboard", keyboard = true))
        // A chosen browser that also registers a keyboard is still seen in front, so it is covered.
        assertEquals(browser, next("com.other", browser, keyboard = true))
        // The notification shade, a permission dialog, the share sheet: not apps one can open.
        assertEquals(social, next(social, "com.android.systemui", app = false))
        assertEquals(social, next(social, "android", className = "com.android.internal.app.ChooserActivity", app = false))
        assertNull(next(null, "com.android.systemui", app = false))
    }

    @Test
    fun recentsKeepsTheAppBeforeIt() {
        assertEquals(social, next(social, "com.android.launcher3", className = "com.android.quickstep.RecentsActivity"))
        assertEquals(social, next(social, "com.android.systemui", className = "com.android.systemui.recents.RecentsActivity"))
    }

    @Test
    fun aLinkAChosenAppOpensInsideItselfStaysCovered() {
        val tab = "org.chromium.chrome.browser.customtabs.CustomTabActivity"
        assertEquals(social, next(social, "com.android.chrome", className = tab))
        // Opened from an app that is not chosen, the same tab is the browser's own.
        assertEquals("com.android.chrome", next("com.other", "com.android.chrome", className = tab))
        // The browser's own screen after the tab is the browser.
        assertEquals("com.android.chrome", next(social, "com.android.chrome", className = "com.google.android.apps.chrome.Main"))
    }

    @Test
    fun aReminderIsForChosenAppsOnlyAndCanBeSwitchedOff() {
        assertTrue(CoverPlaces.remindFor(chosen, social))
        assertFalse(CoverPlaces.remindFor(chosen, "com.other"))
        assertFalse(CoverPlaces.remindFor(chosen, null))
        assertFalse(CoverPlaces.remindFor(chosen.copy(remind = false), social))
        assertFalse(CoverPlaces.remindFor(CoverSettings(), social))
    }

    @Test
    fun anEmptiedListIsNotAFreshSetup() {
        val emptied = chosen.copy(apps = emptySet())
        // Chosen {social, browser}, the list emptied, then only a calculator chosen: that covers less, so it waits.
        assertTrue(CoverPlaces.weighedAgainst(emptied, chosen.apps).loosenedBy(emptied.copy(apps = setOf("calc"))))
        // Choosing them all again, or more, covers no less.
        assertFalse(CoverPlaces.weighedAgainst(emptied, chosen.apps).loosenedBy(emptied.copy(apps = chosen.apps + "calc")))
        // A real first choice (no earlier list) is setup, as before.
        assertFalse(CoverPlaces.weighedAgainst(emptied, emptySet()).loosenedBy(emptied.copy(apps = setOf("calc"))))
        // A list that is not empty is weighed as it is.
        assertSame(chosen, CoverPlaces.weighedAgainst(chosen, setOf("old")))
    }

    @Test
    fun theCoverButtonShowsOverAChosenAppAndGoesWhenAnotherAppComesUp() {
        assertEquals(true, CoverPlaces.bubbleFor(chosen, social, isApp = true))
        // Another app or a home app: the button goes, and the notice that named the chosen app with it.
        assertEquals(false, CoverPlaces.bubbleFor(chosen, "com.other", isApp = true))
        // The keyboard, the shade or a system dialog over the chosen app: left as it is.
        assertNull(CoverPlaces.bubbleFor(chosen, "com.android.systemui", isApp = false))
        // Reminders switched off: no button either.
        assertEquals(false, CoverPlaces.bubbleFor(chosen.copy(remind = false), social, isApp = true))
    }

    @Test
    fun aReminderComesAtMostOnceInAQuarterHourPerApp() {
        val t = 1_000_000L
        assertTrue(CoverPlaces.remindDue(null, t))
        assertFalse(CoverPlaces.remindDue(t, t + 60_000))
        assertTrue(CoverPlaces.remindDue(t, t + CoverPlaces.REMIND_GAP_MS))
        // A clock that went back (the phone restarted) does not hold reminders back.
        assertTrue(CoverPlaces.remindDue(t, t - 1))
    }

    private fun next(current: String?, pkg: String, className: String? = null, app: Boolean = true, keyboard: Boolean = false) =
        CoverPlaces.next(current, pkg, className, isApp = app, isKeyboard = keyboard, chosen = chosen.apps)
}
