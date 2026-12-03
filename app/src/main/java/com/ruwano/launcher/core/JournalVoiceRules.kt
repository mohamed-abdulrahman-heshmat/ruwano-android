package com.ruwano.launcher.core

/** Rules for journal voice notes that do not need Android. Pure, so they are unit-tested. */
object JournalVoiceRules {
    /** A refusal faster than this came without a dialog: no one reads and answers one so quickly. */
    const val NO_DIALOG_MS = 400L

    /** A recording shorter than this that Android could not finish is a stray tap, not a lost note worth a message. */
    const val STRAY_TAP_MS = 1_000L

    /**
     * Whether Android has stopped asking for the microphone, so only App info can turn it on. Asked after a refusal:
     * [rationaleNow] and [rationaleBefore] are what shouldShowRequestPermissionRationale said after and before the
     * ask, [refusals] counts the refusals on this page including this one, [answerMs] is how fast the answer came.
     * A dialog closed by a tap outside also reports no rationale, so one slow refusal alone is not enough.
     */
    fun micStoppedAsking(rationaleNow: Boolean, rationaleBefore: Boolean, refusals: Int, answerMs: Long): Boolean =
        !rationaleNow && (rationaleBefore || refusals >= 2 || answerMs < NO_DIALOG_MS)

    /**
     * The journal as read from the phone, with every note that is gone taken off its entry, and an entry that was
     * only that note removed: a crash or a failed write never leaves a row that offers a sound it cannot play.
     */
    fun withoutGoneVoices(j: Journal, isStored: (String) -> Boolean): Journal {
        if (j.entries.all { it.voice == null || isStored(it.voice) }) return j
        return j.copy(
            entries = j.entries.mapNotNull { e ->
                when {
                    e.voice == null || isStored(e.voice) -> e
                    e.text.isNotBlank() -> e.copy(voice = null, voiceMs = 0)
                    else -> null
                }
            },
        )
    }

    /**
     * Whether a note found missing in the editor is news to the person: one recorded in this edit, or one whose
     * storing failed ([lost]). The note the entry had when it was opened ([openedWith]) and that is gone from the
     * phone is only taken off quietly.
     */
    fun missingIsNews(note: String, openedWith: String?, lost: Set<String>): Boolean = note in lost || note != openedWith

    /**
     * The journal about to be saved, with every voice note that is not stored ([isStored] false) taken off its entry,
     * so an entry never points to a sound that is not there. An entry left with neither words nor a note is not saved,
     * as Journal.save never saves an empty one: a new entry is not added, and a saved one stays as it was (itself
     * cleaned of a missing note, and gone when nothing is left of it). A note is recorded only when the entry has none,
     * so a lost note never stands for one the person meant to keep. Only entries this save changed are looked at: an
     * entry the person did not touch is never altered or removed by someone else's save.
     */
    fun withoutMissingVoices(next: Journal, before: Journal, isStored: (String) -> Boolean): Journal {
        fun ok(e: JournalEntry) = e.voice == null || isStored(e.voice)
        if (next.entries.all(::ok)) return next
        val old = before.entries.associateBy { it.id }
        return next.copy(
            entries = next.entries.mapNotNull { e ->
                when {
                    ok(e) || old[e.id] == e -> e
                    e.text.isNotBlank() -> e.copy(voice = null, voiceMs = 0)
                    else -> old[e.id]?.let { prev ->
                        when {
                            ok(prev) -> prev
                            prev.text.isNotBlank() -> prev.copy(voice = null, voiceMs = 0)
                            else -> null
                        }
                    }
                }
            },
        )
    }
}
