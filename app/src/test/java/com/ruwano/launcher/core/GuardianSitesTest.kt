package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianSitesTest {
    @Test fun anAppWhoseSiteTheFilterClosesIsSaid() {
        // null: the filter works in every app.
        assertTrue(GuardianSites.closedFor("com.pinterest", dnsEnabled = true, covered = null))
        assertTrue(GuardianSites.closedFor("com.reddit.frontpage", dnsEnabled = true, covered = null))
        assertFalse(GuardianSites.closedFor("com.whatsapp", dnsEnabled = true, covered = null))
    }

    @Test fun notWhenTheFilterDoesNotWorkInIt() {
        assertFalse(GuardianSites.closedFor("com.pinterest", dnsEnabled = false, covered = null))
        assertFalse(GuardianSites.closedFor("com.pinterest", dnsEnabled = true, covered = setOf("com.instagram.android")))
        assertTrue(GuardianSites.closedFor("com.pinterest", dnsEnabled = true, covered = setOf("com.pinterest")))
    }

    @Test fun itGoesByTheAppsTheFilterReallyWorksIn() {
        // Nothing chosen: only the suggested apps are filtered, not every app.
        val suggested = FilterApps.covered("me", setOf("com.browser"), chosen = setOf("com.pinterest"), linksClosed = emptySet())
        assertFalse(GuardianSites.closedFor("com.imgur.mobile", dnsEnabled = true, covered = suggested))
        // Left out of the choice, but its links are closed: it is filtered all the same.
        val links = FilterApps.covered("me", setOf("com.browser"), chosen = emptySet(), linksClosed = setOf("com.reddit.frontpage"))
        assertTrue(GuardianSites.closedFor("com.reddit.frontpage", dnsEnabled = true, covered = links))
    }

    @Test fun theListAgreesWithWhatTheFilterDoes() {
        listOf("pinterest.com", "imgur.com", "tumblr.com", "x.com", "reddit.com", "discord.com", "snapchat.com").forEach {
            assertEquals(it, DnsDecision.Closed, DnsRules.decide(it, Mode.Guardian))
        }
    }

    @Test fun whileProtectionIsOffTheSharingAppsAreBack() {
        val telegram = AppInfo(label = "Telegram", packageName = "org.telegram.messenger")
        val prefs = AppPrefs()
        assertEquals(Decision.Hidden, AppVisibility.decide(telegram, prefs, Mode.Test, true, 0L))
        assertEquals(Decision.Open, AppVisibility.decide(telegram, prefs.whileOff(), Mode.Test, true, 0L))
        // The choice itself is kept for the day protection is turned on again.
        assertTrue(prefs.clearRestrictions().closeSharing)
    }
}
