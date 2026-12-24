package com.ruwano.launcher.core

import com.ruwano.launcher.core.AppFit.Fit
import org.junit.Assert.assertEquals
import org.junit.Test

/** Where each part of protection is offered. */
class AppFitTest {
    private fun check(t: AppTraits, filter: Fit, links: Fit, cover: Fit) =
        assertEquals(listOf(filter, links, cover), listOf(AppFit.filter(t), AppFit.links(t), AppFit.cover(t)))

    @Test fun aBrowserIsFilteredAndCoveredAndItsLinksAreNotClosed() {
        check(AppTraits(browser = true, webScreen = true), Fit.Suggested, Fit.No, Fit.Suggested)
        // Also the one that came with the phone.
        check(AppTraits(browser = true, system = true), Fit.Suggested, Fit.No, Fit.Suggested)
    }

    @Test fun thePhonesOwnToolsAreNotOffered() {
        check(AppTraits(system = true, tool = true), Fit.No, Fit.No, Fit.No)
        // A camera calls itself a picture app, and the phone app a social one: still tools.
        check(AppTraits(system = true, tool = true, people = true, social = true, filteredFirst = true), Fit.No, Fit.No, Fit.No)
    }

    @Test fun aToolThatOpensPagesInsideItselfCanStillBeChosen() {
        // A maker's phone app with a news feed, or a mail app that is the calendar too: never suggested, never out of reach.
        check(AppTraits(system = true, tool = true, webScreen = true), Fit.More, Fit.More, Fit.More)
        check(
            AppTraits(system = true, tool = true, webScreen = true, people = true, social = true, filteredFirst = true),
            Fit.More, Fit.More, Fit.More,
        )
    }

    @Test fun anAppWithoutInternetHasNothingToFilterButCanShowPictures() {
        check(AppTraits(internet = false), Fit.No, Fit.No, Fit.More)
        // The phone's gallery.
        check(AppTraits(internet = false, system = true, people = true), Fit.No, Fit.No, Fit.Suggested)
    }

    @Test fun aSocialAppFitsEverywhere() {
        check(AppTraits(social = true, people = true, filteredFirst = true), Fit.Suggested, Fit.Suggested, Fit.Suggested)
        // Came with the phone, as on many of them.
        check(AppTraits(system = true, social = true, people = true, filteredFirst = true), Fit.Suggested, Fit.Suggested, Fit.Suggested)
    }

    @Test fun anAppThatOpensPagesInsideItselfIsSuggestedForTheFilterOnly() {
        // A bank or a shop: closing the page closes its payment.
        check(AppTraits(webScreen = true), Fit.Suggested, Fit.More, Fit.More)
        // The phone's own apps have such a screen for terms and help.
        check(AppTraits(webScreen = true, system = true), Fit.More, Fit.More, Fit.More)
    }

    @Test fun anAppAndroidSaysNothingAboutStaysOnOffer() = check(AppTraits(), Fit.More, Fit.More, Fit.More)
}
