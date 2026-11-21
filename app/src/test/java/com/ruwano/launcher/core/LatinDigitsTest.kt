package com.ruwano.launcher.core

import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner's choice after the USB test of 0.6.9 (2026-11-21): Latin digits everywhere, also in Arabic. */
class LatinDigitsTest {
    private val egypt = Locale.forLanguageTag("ar-EG")

    @Test fun numbersInStringsUseLatinDigits() {
        assertEquals("20 من 20", String.format(LatinDigits.of(egypt), "%d من %d", 20, 20))
        assertEquals('0', DecimalFormatSymbols.getInstance(LatinDigits.of(egypt)).zeroDigit)
    }

    @Test fun datesAndTimesUseLatinDigits() {
        val f = SimpleDateFormat("H:mm", LatinDigits.of(egypt)).apply { timeZone = TimeZone.getTimeZone("UTC") }
        assertEquals("8:30", f.format(Date(8L * 3_600_000 + 30 * 60_000)))
    }

    @Test fun languageAndRegionStay() {
        val l = LatinDigits.of(egypt)
        assertEquals("ar", l.language)
        assertEquals("EG", l.country)
        assertEquals("ar-EG-u-nu-latn", l.toLanguageTag())
    }

    @Test fun englishIsUnchangedInUse() {
        assertEquals("1,234", String.format(LatinDigits.of(Locale.US), "%,d", 1234))
        assertEquals("en", LatinDigits.of(Locale.US).language)
    }

    @Test fun anOddLocaleIsKeptAsItIs() {
        // Locale.Builder refuses an ill-formed variant (here 3 letters); such a locale is returned unchanged.
        @Suppress("DEPRECATION")
        val odd = Locale("en", "US", "WIN")
        assertEquals(odd, LatinDigits.of(odd))
    }
}
