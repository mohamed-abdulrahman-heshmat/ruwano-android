package com.ruwano.launcher.core

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Arabic copy rules: one register (plain standard Arabic), the agreed button words, and a Latin name that never wraps alone. */
class ArabicCopyTest {
    private fun ar(): String {
        val relative = "src/main/res/values-ar/strings.xml"
        return listOf(File(relative), File("app/$relative")).first { it.exists() }.readText()
    }

    @Test fun tryItFirstCardIsStandardArabic() {
        val text = ar()
        assertTrue(text.contains("name=\"setup_test_desc\">الحماية تعمل، ويمكنك إيقافها فورًا. يمكنك التحوّل إلى وضع حقيقي في أي وقت.<"))
        for (spoken in listOf("تشتغل", "تقدر", "توقفها فورًا. تحوّل")) assertFalse(spoken, text.contains(spoken))
    }

    @Test fun forgotPinKeepButtonUsesTheAgreedWords() {
        assertTrue(ar().contains("name=\"keep_protection\">إبقاء الحماية تعمل<"))
    }

    @Test fun cloudflareNameIsGluedToTheWordBeforeIt() {
        val lines = ar().lines().filter { it.contains("Cloudflare") && !it.contains("vpn_disclosure_body") }
        assertTrue(lines.isNotEmpty())
        for (line in lines) {
            assertFalse(line, line.contains("Cloudflare for Families"))
            assertFalse(line, Regex("[^\s] Cloudflare").containsMatchIn(line))
            assertTrue(line, line.contains("Cloudflare\u00A0for\u00A0Families"))
        }
    }

    @Test fun theVpnDisclosureIsUntouched() {
        val line = ar().lines().first { it.contains("name=\"vpn_disclosure_body\"") }
        assertTrue(line.contains("إلى Cloudflare for Families لتفحصها بدل مزوّد الإنترنت"))
    }
}
