package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicSearchAndListTest {
    @Test fun alefVariantsMatch() {
        assertTrue(ArabicSearch.matches("احمد", "أحمد"))
        assertTrue(ArabicSearch.matches("أحمد", "احمد"))
    }

    @Test fun taMarbutaMatchesHa() {
        assertTrue(ArabicSearch.matches("مدرسه", "مدرسة"))
    }

    @Test fun diacriticsAndTatweelIgnored() {
        assertTrue(ArabicSearch.matches("كتاب", "كِتَابٌ"))
        assertTrue(ArabicSearch.matches("كتاب", "كتـــاب"))
    }

    @Test fun containsNotPrefix() {
        assertTrue(ArabicSearch.matches("era", "Camera"))
        assertFalse(ArabicSearch.matches("xyz", "Camera"))
    }

    @Test fun latinCaseInsensitive() = assertTrue(ArabicSearch.matches("CAM", "camera"))

    @Test fun blankQueryMatchesAll() = assertTrue(ArabicSearch.matches("   ", "anything"))

    @Test fun latinSortsBeforeArabic() {
        val apps = listOf(AppInfo("الساعة", "a"), AppInfo("Maps", "b"), AppInfo("Camera", "c"), AppInfo("أخبار", "d"))
        assertEquals(listOf("Camera", "Maps", "أخبار", "الساعة"), AppListModel.sorted(apps).map { it.label })
    }

    @Test fun scrollerShowsOnlyPresentLettersIncludingArabic() {
        val apps = listOf(AppInfo("Camera", "a"), AppInfo("Clock", "b"), AppInfo("الساعة", "c"))
        assertEquals(listOf('C', 'ا'), AppListModel.scrollerLetters(apps))
    }
}
