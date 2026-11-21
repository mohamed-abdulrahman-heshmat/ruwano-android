package com.ruwano.launcher.core

import java.util.Locale

/**
 * Ruwano writes digits as 0-9 in every language (owner's choice after the USB test of 0.6.9, 2026-11-21). Arabic
 * on most phones formats numbers as ٠-٩, so the same screen mixed both: "48 ساعة" from the text itself next to
 * "٢٠ من ٢٠" from a formatted count, and Latin clock digits beside an Arabic-Indic PIN pad.
 *
 * The locale keeps its language and region, so texts, plurals and right-to-left layout do not change; only the
 * numbering system is set (the Unicode "nu-latn" keyword). Android code applies it to the configuration that
 * formats strings (see `LatinDigitsContext`); anything that formats numbers with its own locale must use [of].
 */
object LatinDigits {
    fun of(locale: Locale): Locale =
        runCatching { Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build() }
            .getOrDefault(locale)
}
