package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicSearchExtraTest {
    @Test fun persianLettersAndArabicDigitsFindTheApp() {
        assertTrue(ArabicSearch.matches("کتاب", "كتاب"))
        assertTrue(ArabicSearch.matches("یوتیوب", "يوتيوب"))
        assertTrue(ArabicSearch.matches("٢٠٤٨", "2048"))
        assertTrue(ArabicSearch.matches("۲۰۴۸", "2048"))
        // A hamza typed as a mark of its own over alef finds the app spelled with the one letter.
        assertTrue(ArabicSearch.matches("أحمد", "أحمد"))
    }

    @Test fun alefMaqsuraAndYaMatchBothWays() {
        assertTrue(ArabicSearch.matches("مستشفي", "مستشفى"))
        assertTrue(ArabicSearch.matches("مستشفى", "مستشفي"))
    }

    @Test fun lettersCarryingHamzaOrMaddaMatchTheirPlainLetter() {
        assertEquals("شاطي", ArabicSearch.normalize("شاطئ"))
        assertEquals("مومن", ArabicSearch.normalize("مؤمن"))
        assertEquals("اسلام", ArabicSearch.normalize("إسلام"))
        assertEquals("القران", ArabicSearch.normalize("ٱلقرآن"))
    }

    @Test fun theSuperscriptAlefIsDropped() {
        // The word with U+0670 over the meem finds the word without it.
        assertEquals("\u0631\u062D\u0645\u0646", ArabicSearch.normalize("\u0631\u062D\u0645\u0670\u0646"))
    }

    @Test fun anyOfSeveralLabelsCanMatchAndTheQueryIsTrimmed() {
        assertTrue(ArabicSearch.matches("Keep", "ملاحظات", "Google Keep"))
        assertFalse(ArabicSearch.matches("zzz", "ملاحظات", "Google Keep"))
        assertTrue(ArabicSearch.matches("  cam  ", "Camera"))
    }

    @Test fun theListSearchKeepsOnlyMatchingApps() {
        val apps = listOf(AppInfo("الساعة", "a"), AppInfo("Camera", "c"), AppInfo("ساعه رقميه", "d"))
        assertEquals(listOf("a", "d"), AppListModel.search(apps, "ساعة").map { it.packageName })
        assertEquals(listOf("a", "c", "d"), AppListModel.search(apps, " ").map { it.packageName })
    }
}
