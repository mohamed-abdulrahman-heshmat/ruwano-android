package com.ruwano.launcher.core

import java.util.Locale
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

    // Phone test of 0.6.9 (Android 9, Arabic): Google Keep is named "\u200Fملاحظات Keep". The invisible
    // right-to-left mark in front made it a Latin name, so it sat after WhatsApp, above ALEXBANK.
    @Test fun invisibleDirectionMarksDoNotMoveAnArabicName() {
        val apps = listOf(
            AppInfo("ALEXBANK", "a"), AppInfo("\u200Fملاحظات Keep", "k"), AppInfo("واتساب", "w"), AppInfo("مسجل الصوت", "m"),
        )
        assertEquals(
            listOf("m", "k", "w", "a"),
            AppListModel.sorted(apps, Locale.forLanguageTag("ar-EG")).map { it.packageName },
        )
    }

    @Test fun invisibleDirectionMarksDoNotBreakSearch() {
        assertTrue(ArabicSearch.matches("WhatsApp", "\u202AWhats\u200EApp\u202C"))
        assertEquals("ملاحظات keep", ArabicSearch.normalize("\u200Fملاحظات Keep"))
    }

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
}
