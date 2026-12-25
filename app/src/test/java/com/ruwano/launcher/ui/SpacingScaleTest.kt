package com.ruwano.launcher.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every gap and padding comes from the tokens: a number typed in a screen is how the pages drifted apart. */
class SpacingScaleTest {
    private val call = Regex("""\b(padding|spacedBy|PaddingValues|Spacer)\(""")
    private val number = Regex("""(?<![\w.])[1-9][0-9]*(\.[0-9]+)?\.dp\b""")

    /** Material's own date dialog leaves 6dp at one end, and the row of buttons in it makes up for that. */
    private val allowed = setOf("SupportPages.kt: 6.dp")

    @Test fun noScreenTypesItsOwnSpace() {
        val sources = File("src/main/java").walk().filter { it.extension == "kt" && "androidx.compose" in it.readText() }.toList()
        assertTrue("sources not found from ${File(".").absolutePath}", sources.size > 20)
        val typed = sources.flatMap { file ->
            val text = file.readText()
            call.findAll(text).flatMap { m -> number.findAll(arguments(text, m.range.last + 1)).map { "${file.name}: ${it.value}" } }
        }
        assertEquals(emptyList<String>(), typed.filter { it !in allowed })
    }

    private fun arguments(text: String, from: Int): String {
        var depth = 1
        var at = from
        while (depth > 0 && at < text.length) {
            if (text[at] == '(') depth++ else if (text[at] == ')') depth--
            at++
        }
        return text.substring(from, at)
    }
}
