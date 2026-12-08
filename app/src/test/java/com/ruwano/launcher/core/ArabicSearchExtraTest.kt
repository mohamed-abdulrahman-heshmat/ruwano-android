package com.ruwano.launcher.core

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
}
