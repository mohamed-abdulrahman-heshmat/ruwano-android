package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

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
        assertEquals(listOf("Camera", "Maps", "أخبار", "الساعة"), AppListModel.sorted(apps, Locale.ROOT).map { it.label })
    }

    /** P8: on an Arabic phone, Arabic names are not pushed to the end of the list. */
    @Test fun arabicSortsFirstOnArabicPhone() {
        val apps = listOf(AppInfo("الساعة", "a"), AppInfo("Maps", "b"), AppInfo("Camera", "c"), AppInfo("أخبار", "d"))
        assertEquals(listOf("أخبار", "الساعة", "Camera", "Maps"), AppListModel.sorted(apps, Locale.forLanguageTag("ar")).map { it.label })
    }

    @Test fun accentedNamesSortWithTheirBaseLetter() {
        val apps = listOf(AppInfo("Zebra", "a"), AppInfo("Écran", "b"), AppInfo("Apple", "c"))
        assertEquals(listOf("Apple", "Écran", "Zebra"), AppListModel.sorted(apps, Locale.ROOT).map { it.label })
    }

    @Test fun scrollerFoldsAccents() {
        val apps = listOf(AppInfo("Écran", "a"), AppInfo("Email", "b"))
        assertEquals(listOf('E'), AppListModel.scrollerLetters(apps, Locale.ROOT))
    }

    @Test fun scrollerShowsOnlyPresentLettersIncludingArabic() {
        val apps = listOf(AppInfo("Camera", "a"), AppInfo("Clock", "b"), AppInfo("الساعة", "c"))
        assertEquals(listOf('C', 'ا'), AppListModel.scrollerLetters(apps, Locale.ROOT))
    }
}
