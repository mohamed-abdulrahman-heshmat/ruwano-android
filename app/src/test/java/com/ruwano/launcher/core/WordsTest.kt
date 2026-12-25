package com.ruwano.launcher.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** One set of words in the phone app, Ruwano for Windows and the browser extension (DESIGN.md, "Words"). */
class WordsTest {
    private val tag = Regex("<(?:string|item)\\b[^>]*>(.*?)</(?:string|item)>", RegexOption.DOT_MATCHES_ALL)

    private fun texts(dir: String): List<String> {
        val relative = "src/main/res/$dir/strings.xml"
        val file = listOf(File(relative), File("app/$relative")).first { it.exists() }
        return tag.findAll(file.readText()).map { it.groupValues[1].replace("\\'", "'") }.toList()
    }

    private fun with(texts: List<String>, pattern: String) = texts.filter { Regex(pattern).containsMatchIn(it) }

    @Test fun namesStayInLatinLettersInArabic() {
        val names = "روانو|واتساب|أندرويد|يوتيوب|تيليجرام|ريديت|ديسكورد|سناب ?شات"
        assertEquals(emptyList<String>(), with(texts("values-ar"), names))
    }

    @Test fun theFilterHasOneNameAndOneVerbInArabic() {
        assertEquals(emptyList<String>(), with(texts("values-ar"), "رشّح|ترشيح|مُرشَّح|تُفلتَر|مُفلتَر"))
    }

    @Test fun protectionIsLoweredNeverLoosened() {
        assertEquals(emptyList<String>(), with(texts("values"), "(?i)\\bloosen"))
    }

    @Test fun englishHasNoContractionsOfItsOwn() {
        // “Don't show again” is Android's own label, quoted.
        val found = with(texts("values"), "\\w'(t|re|ll|ve)\\b").filterNot { it.contains("“Don't show again”") }
        assertEquals(emptyList<String>(), found)
    }

    @Test fun noLongDashAndNoExclamationMark() {
        assertEquals(emptyList<String>(), with(texts("values") + texts("values-ar"), "[—!]"))
    }

    @Test fun arabicThatStartsWithANameStillReadsFromTheRight() {
        // Without the mark, a notification that starts with "Ruwano" is laid out from the left.
        assertEquals(emptyList<String>(), with(texts("values-ar"), "^[A-Za-z][^\\u0600-\\u06FF]*[\\u0600-\\u06FF]"))
    }
}
