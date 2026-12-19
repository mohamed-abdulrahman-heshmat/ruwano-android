package com.ruwano.launcher.core

/** Optional mood words for a journal entry (text only, no faces: DESIGN.md and no shame mechanics). */
enum class Mood { Calm, Okay, Low, Stressed, Strong }

/**
 * One entry. [voice] names its voice note, an encrypted file on the phone (JournalVoice), and [voiceMs] is how long
 * it is; null and 0 when the entry has none.
 */
data class JournalEntry(
    val id: Long,
    val atMs: Long,
    val mood: Mood?,
    val text: String,
    val voice: String? = null,
    val voiceMs: Long = 0,
)

/** The journal: newest first. Pure, so it is unit-tested; [JournalCodec] gives the text that is encrypted. */
data class Journal(val entries: List<JournalEntry> = emptyList()) {
    companion object {
        const val MAX_TEXT = 4000
    }

    /** Adds a new entry, or replaces the one with the same id. An entry with neither words nor a voice note is not saved. */
    fun save(e: JournalEntry): Journal {
        val text = e.text.trim().take(MAX_TEXT)
        if (text.isEmpty() && e.voice == null) return this
        val clean = e.copy(text = text)
        val rest = entries.filter { it.id != e.id }
        return copy(entries = (rest + clean).sortedByDescending { it.atMs })
    }

    fun delete(id: Long) = copy(entries = entries.filter { it.id != id })

    fun nextId(): Long = (entries.maxOfOrNull { it.id } ?: 0) + 1

    /** The voice notes the journal still points to: any other voice file on the phone is left over and removed. */
    fun voices(): Set<String> = entries.mapNotNull { it.voice }.toSet()
}

/**
 * One line per entry: id, time, mood, text, separated by tabs; tabs, new lines and backslashes are escaped. An entry
 * with a voice note adds two fields, its file name and length; lines without them (every journal before voice notes)
 * still read.
 */
object JournalCodec {
    fun encode(j: Journal): String = j.entries.joinToString("\n") { e ->
        val fields = listOf(e.id.toString(), e.atMs.toString(), e.mood?.name.orEmpty(), escape(e.text))
        val voice = e.voice?.let { listOf(it, e.voiceMs.toString()) }.orEmpty()
        (fields + voice).joinToString("\t")
    }

    fun decode(text: String?): Journal {
        if (text.isNullOrEmpty()) return Journal()
        val list = text.split('\n').mapNotNull { line ->
            val p = line.split('\t')
            if (p.size != 4 && p.size != 6) return@mapNotNull null
            val id = p[0].toLongOrNull() ?: return@mapNotNull null
            val at = p[1].toLongOrNull() ?: return@mapNotNull null
            val mood = Mood.entries.firstOrNull { it.name == p[2] }
            val voice = p.getOrNull(4)?.takeIf { JournalVoiceName.valid(it) }
            JournalEntry(id, at, mood, unescape(p[3]), voice, if (voice != null) p[5].toLongOrNull() ?: 0 else 0)
        }
        // One entry per id: the journal's list is keyed by id, and two lines with one id (a damaged or half-merged file)
        // crashed the journal page each time it opened. The first line wins, as delete and save treat an id as one entry.
        return Journal(list.distinctBy { it.id }.sortedByDescending { it.atMs })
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

/** Names of voice-note files: random, letters, digits and dashes only, so a name can never point outside the folder. */
object JournalVoiceName {
    fun new(): String = java.util.UUID.randomUUID().toString()

    fun valid(name: String): Boolean = name.length in 1..64 && name.all { (it.isLetterOrDigit() && it.code < 128) || it == '-' }
}
