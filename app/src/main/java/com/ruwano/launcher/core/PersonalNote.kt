package com.ruwano.launcher.core

/**
 * A note written by the person or the guardian, shown on every "Not available" page (owner's decision, 2026-12-04,
 * from the Windows version). It is edited on Protection, which in Guardian mode needs the PIN. [byGuardian] says who
 * wrote it, so the page says "A note for you" or "You wrote" and keeps saying it after a change of mode.
 */
data class PersonalNote(val text: String, val byGuardian: Boolean) {
    companion object {
        /** As on Windows: a few sentences, never a letter that pushes the page's way back off the screen. */
        const val MAX_CHARS = 280

        /** What the field keeps while typing: at most [MAX_CHARS], with no more than two line breaks in a row. */
        fun limit(text: String): String {
            val kept = text.replace(Regex("\n{3,}"), "\n\n").take(MAX_CHARS)
            // Never half of an emoji: a pair cut at the limit left a broken mark at the end of the note.
            return if (kept.isNotEmpty() && kept.last().isHighSurrogate()) kept.dropLast(1) else kept
        }

        /** What is saved: [limit], without blank lines around it. Blank means no note. */
        fun clean(text: String): String = limit(text).trim()

        /** Saved as the author's mark, a line break, then the text. */
        fun encode(note: PersonalNote?): String? {
            val text = note?.text?.let(::clean)
            if (text.isNullOrEmpty()) return null
            return (if (note.byGuardian) "g" else "s") + "\n" + text
        }

        fun decode(saved: String?): PersonalNote? {
            if (saved.isNullOrEmpty()) return null
            val mark = saved.substringBefore('\n', "")
            if (mark != "g" && mark != "s") return null
            val text = clean(saved.substringAfter('\n'))
            return if (text.isEmpty()) null else PersonalNote(text, byGuardian = mark == "g")
        }
    }
}
