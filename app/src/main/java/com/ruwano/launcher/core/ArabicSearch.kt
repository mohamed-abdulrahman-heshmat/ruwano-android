package com.ruwano.launcher.core

/**
 * Search normalisation (round 2 decision on Arabic search). Unifies alef forms, ya and alef maqsura,
 * ta marbuta and ha, strips diacritics and tatweel, lower-cases Latin. Matching is "contains".
 *
 * Invisible format characters are dropped too (direction marks and embeddings, zero-width joiners). Android
 * labels carry them: Google Keep on an Arabic phone is "\u200Fملاحظات Keep", which sorted as a Latin name.
 */
object ArabicSearch {
    fun normalize(s: String): String = buildString {
        for (c in s) {
            val code = c.code
            if (code in 0x064B..0x0652 || code == 0x0670 || code == 0x0640) continue
            if (Character.getType(c) == Character.FORMAT.toInt()) continue
            val unified = when (c) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا' // alef with hamza/madda/wasla -> alef
                'ى', 'ئ' -> 'ي' // alef maqsura, ya with hamza -> ya
                'ة' -> 'ه' // ta marbuta -> ha
                'ؤ' -> 'و' // waw with hamza -> waw
                else -> c
            }
            append(unified.lowercaseChar())
        }
    }

    /** True when the query is blank or any of the labels contains it after normalisation. */
    fun matches(query: String, vararg labels: String): Boolean {
        val q = normalize(query.trim())
        if (q.isEmpty()) return true
        return labels.any { normalize(it).contains(q) }
    }

    fun isArabic(c: Char): Boolean = c in '\u0600'..'\u06FF'
}
