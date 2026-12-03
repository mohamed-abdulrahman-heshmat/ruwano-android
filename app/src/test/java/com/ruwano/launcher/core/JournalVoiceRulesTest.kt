package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JournalVoiceRulesTest {
    @Test fun firstSlowRefusalWithoutRationaleIsNotFinal() {
        // A tap outside the very first dialog.
        assertFalse(JournalVoiceRules.micStoppedAsking(rationaleNow = false, rationaleBefore = false, refusals = 1, answerMs = 3_000))
    }

    @Test fun firstRefusalWithRationaleNowIsNotFinal() {
        assertFalse(JournalVoiceRules.micStoppedAsking(rationaleNow = true, rationaleBefore = false, refusals = 1, answerMs = 3_000))
    }

    @Test fun secondRealRefusalIsFinal() {
        assertTrue(JournalVoiceRules.micStoppedAsking(rationaleNow = false, rationaleBefore = true, refusals = 1, answerMs = 3_000))
        assertTrue(JournalVoiceRules.micStoppedAsking(rationaleNow = false, rationaleBefore = false, refusals = 2, answerMs = 3_000))
    }

    @Test fun instantRefusalMeansNoDialogWasShown() {
        assertTrue(JournalVoiceRules.micStoppedAsking(rationaleNow = false, rationaleBefore = false, refusals = 1, answerMs = 30))
    }

    private val store = setOf("a", "b")
    private fun entry(id: Long, text: String, voice: String?) = JournalEntry(id, id * 1000, null, text, voice, if (voice != null) 5_000 else 0)

    @Test fun storedNotesAreKept() {
        val j = Journal(listOf(entry(1, "", "a"), entry(2, "hi", "b")))
        assertEquals(j, JournalVoiceRules.withoutMissingVoices(j, j) { it in store })
    }

    @Test fun newVoiceOnlyEntryWithMissingNoteIsNotSaved() {
        val before = Journal(listOf(entry(1, "", "a")))
        val next = Journal(listOf(entry(2, "", "x"), entry(1, "", "a")))
        assertEquals(before.entries, JournalVoiceRules.withoutMissingVoices(next, before) { it in store }.entries)
    }

    @Test fun savedEntryKeepsItsStoredNoteWhenTheNewOneIsLost() {
        val before = Journal(listOf(entry(1, "", "a")))
        val next = Journal(listOf(entry(1, "", "x")))
        assertEquals(before.entries, JournalVoiceRules.withoutMissingVoices(next, before) { it in store }.entries)
    }

    @Test fun savedEntryWithNothingLeftStaysAsItWas() {
        val before = Journal(listOf(entry(1, "", "gone")))
        val next = Journal(listOf(entry(1, "", "x")))
        assertEquals(before.entries, JournalVoiceRules.withoutMissingVoices(next, before) { it in store }.entries)
    }

    @Test fun savedEntryWithWordsLosesOnlyTheMissingNote() {
        val before = Journal(listOf(entry(1, "words", "gone")))
        val next = Journal(listOf(entry(1, "more words", "x")))
        val out = JournalVoiceRules.withoutMissingVoices(next, before) { it in store }
        assertEquals(listOf(entry(1, "more words", null)), out.entries)
    }

    @Test fun newEntryWithWordsLosesOnlyTheNote() {
        val next = Journal(listOf(entry(3, "words", "x")))
        assertEquals(listOf(entry(3, "words", null)), JournalVoiceRules.withoutMissingVoices(next, Journal()) { it in store }.entries)
    }
}
