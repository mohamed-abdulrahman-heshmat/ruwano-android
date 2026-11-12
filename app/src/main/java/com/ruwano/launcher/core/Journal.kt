package com.ruwano.launcher.core

/** Optional mood words for a journal entry (text only, no faces: DESIGN.md and no shame mechanics). */
enum class Mood { Calm, Okay, Low, Stressed, Strong }

data class JournalEntry(val id: Long, val atMs: Long, val mood: Mood?, val text: String)

/** The journal: newest first. Pure, so it is unit-tested; [JournalCodec] gives the text that is encrypted. */
data class Journal(val entries: List<JournalEntry> = emptyList()) {
    companion object {
        const val MAX_TEXT = 4000
    }

    /** Adds a new entry, or replaces the one with the same id. Blank text is not saved. */
    fun save(e: JournalEntry): Journal {
        val text = e.text.trim().take(MAX_TEXT)
        if (text.isEmpty()) return this
        val clean = e.copy(text = text)
        val rest = entries.filter { it.id != e.id }
        return copy(entries = (rest + clean).sortedByDescending { it.atMs })
    }

    fun delete(id: Long) = copy(entries = entries.filter { it.id != id })

    fun nextId(): Long = (entries.maxOfOrNull { it.id } ?: 0) + 1
}

/** One line per entry: id, time, mood, text, separated by tabs; tabs, new lines and backslashes are escaped. */
object JournalCodec {
    fun encode(j: Journal): String = j.entries.joinToString("\n") {
        listOf(it.id.toString(), it.atMs.toString(), it.mood?.name.orEmpty(), escape(it.text)).joinToString("\t")
    }

    fun decode(text: String?): Journal {
        if (text.isNullOrEmpty()) return Journal()
        val list = text.split('\n').mapNotNull { line ->
            val p = line.split('\t')
            if (p.size != 4) return@mapNotNull null
            val id = p[0].toLongOrNull() ?: return@mapNotNull null
            val at = p[1].toLongOrNull() ?: return@mapNotNull null
            val mood = Mood.entries.firstOrNull { it.name == p[2] }
            JournalEntry(id, at, mood, unescape(p[3]))
        }
        return Journal(list.sortedByDescending { it.atMs })
    }

    fun escape(s: String) = buildString {
        for (c in s) when (c) {
            '\\' -> append("\\\\")
            '\t' -> append("\\t")
            '\n' -> append("\\n")
            '\r' -> Unit
            else -> append(c)
        }
    }

    fun unescape(s: String) = buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> append('\t')
                    'n' -> append('\n')
                    else -> append(s[i + 1])
                }
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }
}
