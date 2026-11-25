package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomBlocksTest {
    private val day = CustomBlocks.REMOVE_DELAY_MS

    @Test fun nonLatinLettersAreNamed() {
        assertTrue(CustomBlocks.hasNonLatinLetters("جنس"))
        assertTrue(CustomBlocks.hasNonLatinLetters("موقع.مصر"))
        assertFalse(CustomBlocks.hasNonLatinLetters("Example-1.com"))
        assertFalse(CustomBlocks.hasNonLatinLetters("not a site"))
    }

    @Test fun cleanSiteAndWord() {
        assertEquals("example.com", CustomBlocks.cleanSite("https://www.Example.com/page?x=1"))
        assertEquals("a.b.co", CustomBlocks.cleanSite(" a.b.co. "))
        assertNull(CustomBlocks.cleanSite("not a site"))
        assertNull(CustomBlocks.cleanSite("localhost"))
        assertEquals("porn", CustomBlocks.cleanWord(" PORN "))
        assertNull(CustomBlocks.cleanWord("ab"))
        assertNull(CustomBlocks.cleanWord("كلمة"))
    }

    @Test fun closesSitesWordsAndPacks() {
        val b = CustomBlocks()
            .add(CustomBlocks.siteKey("bad.com"))
            .add(CustomBlocks.wordKey("casino"))
            .add(CustomBlocks.packKey(SitePack.Ai))
        assertTrue(b.closes("cdn.bad.com", 0))
        assertFalse(b.closes("notbad.com", 0))
        assertTrue(b.closes("www.bestcasino.net", 0))
        assertTrue(b.closes("www.janitorai.com", 0))
        // General assistants are not in the AI pack (owner decision, 0.6.6).
        assertFalse(b.closes("chatgpt.com", 0))
        assertFalse(b.closes("www.google.com", 0))
    }

    @Test fun selfLockRemovalWaitsAndCanBeCancelled() {
        val key = CustomBlocks.siteKey("bad.com")
        val b = CustomBlocks().add(key).remove(key, immediate = false, nowMs = 1000)
        assertTrue(b.closes("bad.com", 1000 + day - 1))
        assertFalse(b.closes("bad.com", 1000 + day))
        // A second tap does not restart the wait.
        assertEquals(b, b.remove(key, immediate = false, nowMs = 5000))
        // Adding again cancels the removal.
        assertNull(b.add(key).removingAt(key))
        assertTrue(b.prune(1000 + day).entries.isEmpty())
    }

    @Test fun guardianRemovalIsImmediate() {
        val key = CustomBlocks.ONLINE_CHECK
        val b = CustomBlocks().add(key)
        assertTrue(b.onlineCheck(0))
        assertFalse(b.remove(key, immediate = true, nowMs = 0).onlineCheck(0))
    }

    @Test fun codecRoundTripAndIgnoresJunk() {
        val b = CustomBlocks().add(CustomBlocks.siteKey("x.com")).add(CustomBlocks.ONLINE_CHECK)
            .remove(CustomBlocks.ONLINE_CHECK, immediate = false, nowMs = 7)
        assertEquals(b, CustomBlocksCodec.decode(CustomBlocksCodec.encode(b)))
        assertEquals(CustomBlocks(), CustomBlocksCodec.decode("evil\t1\n\n"))
    }

    @Test fun onlineCheckIsOffUntilSwitchedOn() {
        assertFalse(CustomBlocks().onlineCheck(0))
        val on = CustomBlocks().add(CustomBlocks.ONLINE_CHECK)
        assertTrue(on.onlineCheck(0))
        assertEquals(on, CustomBlocksCodec.decode(CustomBlocksCodec.encode(on)))
    }

    @Test fun entryCap() {
        var b = CustomBlocks()
        repeat(CustomBlocks.MAX_ENTRIES + 5) { b = b.add(CustomBlocks.siteKey("s$it.com")) }
        assertEquals(CustomBlocks.MAX_ENTRIES, b.entries.size)
    }
}

class InAppBrowserTabTest {
    @Test fun matchesCustomTabsOnly() {
        assertTrue(SettingsGuard.isInAppBrowserTab("org.chromium.chrome.browser.customtabs.CustomTabActivity"))
        assertTrue(SettingsGuard.isInAppBrowserTab("org.mozilla.fenix.customtabs.ExternalAppBrowserActivity"))
        assertFalse(SettingsGuard.isInAppBrowserTab("org.chromium.chrome.browser.ChromeTabbedActivity"))
        assertFalse(SettingsGuard.isInAppBrowserTab(null))
    }
}

class RecoveryTest {
    private val d = 86_400_000L

    @Test fun restartKeepsBest() {
        val p = AppPrefs().startCounter(0).restartCounter(5 * d)
        assertEquals(0L, p.counterDays(5 * d))
        assertEquals(5L, p.bestDays(5 * d))
        // A longer new run becomes the best.
        assertEquals(7L, p.bestDays(12 * d))
        // A shorter run does not lower it.
        assertEquals(5L, p.restartCounter(7 * d).bestDays(7 * d))
    }

    @Test fun codecKeepsBestAndReminder() {
        val p = AppPrefs(bestDays = 9, dailyReminder = true)
        val back = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertEquals(9L, back.bestDays)
        assertTrue(back.dailyReminder)
        assertEquals(0L, AppPrefsCodec.decode("best=-3").bestDays)
    }

    @Test fun breathingPattern() {
        assertEquals(Breathing.Step(Breathing.Phase.In, 4), Breathing.at(0))
        assertEquals(Breathing.Step(Breathing.Phase.Hold, 2), Breathing.at(4))
        assertEquals(Breathing.Step(Breathing.Phase.Out, 1), Breathing.at(11))
        assertEquals(Breathing.Phase.In, Breathing.at(12)?.phase)
        assertEquals(60, Breathing.TOTAL_SECONDS)
        assertNull(Breathing.at(60))
        assertNull(Breathing.at(-1))
    }

    @Test fun calmLineIndexIsInRange() {
        listOf(-5L, 0L, 5L, 20_000L).forEach { assertTrue(CalmLines.forDay(it) in 0 until CalmLines.COUNT) }
    }
}

class JournalTest {
    @Test fun saveEditDelete() {
        var j = Journal()
        j = j.save(JournalEntry(j.nextId(), 100, Mood.Calm, "  first  "))
        j = j.save(JournalEntry(j.nextId(), 200, null, "second"))
        assertEquals(listOf("second", "first"), j.entries.map { it.text })
        j = j.save(JournalEntry(1, 100, Mood.Low, "edited"))
        assertEquals("edited", j.entries.last().text)
        assertEquals(2, j.entries.size)
        assertEquals(j, j.save(JournalEntry(3, 300, null, "   ")))
        assertEquals(listOf(2L), j.delete(1).entries.map { it.id })
    }

    @Test fun codecSurvivesTabsNewLinesAndBackslashes() {
        val text = "line one\nline\ttwo \\ end \\n literal"
        val j = Journal().save(JournalEntry(1, 5, Mood.Strong, text)).save(JournalEntry(2, 6, null, "عربي"))
        assertEquals(j, JournalCodec.decode(JournalCodec.encode(j)))
        assertEquals(Journal(), JournalCodec.decode("broken line"))
    }

    @Test fun onlyAdultRelatedSitesAreClosedByTheFilterRules() {
        // Owner decisions, 0.6.6: dating stays closed, gambling does not, Yahoo Mail opens, Yahoo search does not.
        assertEquals(DnsDecision.Closed, DnsRules.decide("www.tinder.com", Mode.SelfLock))
        assertEquals(DnsDecision.Allow, DnsRules.decide("www.bet365.com", Mode.SelfLock))
        assertEquals(DnsDecision.Allow, DnsRules.decide("www.bet365.com", Mode.Guardian))
        assertEquals(DnsDecision.Allow, DnsRules.decide("mail.yahoo.com", Mode.Guardian))
        assertEquals(DnsDecision.Closed, DnsRules.decide("search.yahoo.com", Mode.SelfLock))
    }

    @Test fun thereIsNoShoppingPack() {
        assertEquals(listOf("ai"), SitePack.entries.map { it.key })
        assertNull(SitePack.of("shopping"))
        assertFalse(CustomBlocks().add("pack:shopping").closes("www.amazon.com", 0))
    }
}

class ShowIconsTest {
    @Test fun offByDefaultAndForOldSaves() {
        assertFalse(AppPrefs().showIcons)
        // A value saved before the setting existed has no `icons` line: still off.
        assertFalse(AppPrefsCodec.decode("fav=a.b\nremind=true").showIcons)
    }

    @Test fun codecKeepsTheChoice() {
        val on = AppPrefs().setShowIcons(true)
        assertTrue(AppPrefsCodec.decode(AppPrefsCodec.encode(on)).showIcons)
        assertFalse(AppPrefsCodec.decode(AppPrefsCodec.encode(on.setShowIcons(false))).showIcons)
    }
}

class CustomBlocksKeysTest {
    @Test fun listKeysIncludeWaitingRemovalsAndShowTheEntry() {
        val b = CustomBlocks()
            .add(CustomBlocks.siteKey("b.com"))
            .add(CustomBlocks.siteKey("a.com"))
            .add(CustomBlocks.wordKey("bet"))
            .add(CustomBlocks.packKey(SitePack.Ai))
            .remove(CustomBlocks.siteKey("b.com"), immediate = false, nowMs = 0)
        assertEquals(listOf("site:a.com", "site:b.com"), b.siteKeys())
        assertEquals(listOf("word:bet"), b.wordKeys())
        assertEquals("a.com", CustomBlocks.entryOf(b.siteKeys().first()))
    }
}
