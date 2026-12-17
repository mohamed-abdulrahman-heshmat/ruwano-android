package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Apps where adult content is shared stay closed in every mode, until the person turns the switch off. */
class SharingAppsTest {
    @Test fun theSixServicesAreClosedByPackage() {
        listOf("org.telegram.messenger", "com.discord", "com.reddit.frontpage", "com.twitter.android", "com.tumblr", "com.snapchat.android")
            .forEach { assertTrue(it, it in SharingApps.packages) }
        assertFalse("com.whatsapp" in SharingApps.packages)
    }

    @Test fun theirSitesAndPictureServersAreClosedWithSubdomains() {
        listOf(
            "web.telegram.org", "t.me", "cdn4.cdn-telegram.org", "cdn.discordapp.com", "i.redd.it",
            "pbs.twimg.com", "x.com", "64.media.tumblr.com", "app.snapchat.com",
        )
            .forEach { assertTrue(it, SharingApps.closes(it)) }
        assertFalse(SharingApps.closes("example.com"))
        assertFalse(SharingApps.closes("notreddit.com"))
        assertFalse(SharingApps.closes("fakex.com"))
    }

    @Test fun theSwitchIsOnByDefaultAndSurvivesSaving() {
        assertTrue(AppPrefs().closeSharing)
        assertTrue(AppPrefsCodec.decode("fav=\n").closeSharing)
        val off = AppPrefs().setCloseSharing(false)
        assertFalse(AppPrefsCodec.decode(AppPrefsCodec.encode(off)).closeSharing)
        assertTrue(AppPrefsCodec.decode(AppPrefsCodec.encode(AppPrefs())).closeSharing)
    }

    @Test fun sexualAiSitesAreOptInAndSurviveSaving() {
        assertFalse(AppPrefs().closeAi)
        assertTrue(AiSites.closes("www.character.ai"))
        assertTrue(AiSites.closes("cdn.civitai.com"))
        assertFalse(AiSites.closes("chatgpt.com"))
        assertFalse(AiSites.closes("notcharacter.ai"))
        assertTrue(AppPrefsCodec.decode(AppPrefsCodec.encode(AppPrefs().setCloseAi(true))).closeAi)
        // A value saved before the switch moved here: it keeps what the custom list had.
        assertTrue(AppPrefsCodec.decode("fav=\n", legacyAiOn = true).closeAi)
        assertFalse(AppPrefsCodec.decode("fav=\n").closeAi)
        assertFalse(AppPrefsCodec.decode("ai=false\n", legacyAiOn = true).closeAi)
    }

    @Test fun oldRecordsAreAskedForOnlyWhenTheSaveLacksTheirKey() {
        val saved = AppPrefsCodec.encode(AppPrefs())
        assertFalse(AppPrefsCodec.takesLegacy(saved, "ai"))
        assertFalse(AppPrefsCodec.takesLegacy(saved, "dns"))
        assertTrue(AppPrefsCodec.takesLegacy("fav=\n", "ai"))
        assertTrue(AppPrefsCodec.takesLegacy("fav=\n", "dns"))
        // Exactly when decode uses the legacy answer: an unreadable value too, and never with nothing saved.
        assertTrue(AppPrefsCodec.takesLegacy("ai=maybe\n", "ai"))
        assertFalse(AppPrefsCodec.takesLegacy(null, "ai"))
        assertFalse(AppPrefsCodec.takesLegacy(" ", "dns"))
        listOf("fav=\n", "ai=maybe\n", "ai=false\n", "dns=true\n", saved).forEach { text ->
            listOf("ai", "dns").forEach { key ->
                val on = AppPrefsCodec.decode(text, legacyDnsOn = true, legacyAiOn = true)
                val off = AppPrefsCodec.decode(text, legacyDnsOn = false, legacyAiOn = false)
                val differs = if (key == "ai") on.closeAi != off.closeAi else on.dnsEnabled != off.dnsEnabled
                assertTrue("$key in $text", differs == AppPrefsCodec.takesLegacy(text, key))
            }
        }
    }
}
