package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardianSitesTest {
    private val on = AppPrefs(dnsEnabled = true)

    @Test fun anAppWhoseSiteTheFilterClosesIsSaid() {
        assertTrue(GuardianSites.closedFor("com.pinterest", on))
        assertTrue(GuardianSites.closedFor("com.reddit.frontpage", on))
        assertFalse(GuardianSites.closedFor("com.whatsapp", on))
    }

    @Test fun notWhenTheFilterDoesNotWorkInIt() {
        assertFalse(GuardianSites.closedFor("com.pinterest", AppPrefs(dnsEnabled = false)))
        assertFalse(GuardianSites.closedFor("com.pinterest", on.copy(filterApps = setOf("com.instagram.android"))))
        assertTrue(GuardianSites.closedFor("com.pinterest", on.copy(filterApps = setOf("com.pinterest"))))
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
