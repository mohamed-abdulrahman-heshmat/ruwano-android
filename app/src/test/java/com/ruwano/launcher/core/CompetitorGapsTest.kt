package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
        assertEquals(1, Breathing.at(11)?.round)
        assertEquals(2, Breathing.at(12)?.round)
        assertEquals(Breathing.ROUNDS, Breathing.at(59)?.round)
        assertEquals(60, Breathing.TOTAL_SECONDS)
        assertNull(Breathing.at(60))
        assertNull(Breathing.at(-1))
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

    @Test fun aVoiceNoteAloneIsAnEntryAndSurvivesTheCodec() {
        val name = JournalVoiceName.new()
        val j = Journal().save(JournalEntry(1, 5, null, "  ", name, 42_000)).save(JournalEntry(2, 6, Mood.Calm, "words"))
        assertEquals(2, j.entries.size)
        assertEquals(setOf(name), j.voices())
        assertEquals(j, JournalCodec.decode(JournalCodec.encode(j)))
        // A journal written before voice notes (four fields a line) still reads.
        assertEquals(listOf("old"), JournalCodec.decode("7	9		old").entries.map { it.text })
    }

    @Test fun aVoiceNameCannotLeaveItsFolder() {
        assertTrue(JournalVoiceName.valid(JournalVoiceName.new()))
        assertFalse(JournalVoiceName.valid("../journal.bin"))
        assertFalse(JournalVoiceName.valid(""))
        assertNull(JournalCodec.decode("1	5		text	../x	10").entries.single().voice)
    }

    @Test fun onlyAdultRelatedSitesAreClosedByTheFilterRules() {
        // Owner decisions, 0.6.6: dating stays closed, gambling does not, Yahoo Mail opens, Yahoo search does not.
        assertEquals(DnsDecision.Closed, DnsRules.decide("www.tinder.com", Mode.SelfLock))
        assertEquals(DnsDecision.Allow, DnsRules.decide("www.bet365.com", Mode.SelfLock))
        assertEquals(DnsDecision.Allow, DnsRules.decide("www.bet365.com", Mode.Guardian))
        assertEquals(DnsDecision.Allow, DnsRules.decide("mail.yahoo.com", Mode.Guardian))
        assertEquals(DnsDecision.Closed, DnsRules.decide("search.yahoo.com", Mode.SelfLock))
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
