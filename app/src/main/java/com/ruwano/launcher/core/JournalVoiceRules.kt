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
     * The journal about to be saved, with every voice note that is not stored ([isStored] false) taken off its entry,
     * so an entry never points to a sound that is not there. A new entry (not in [before]) that was only that note is
     * not saved at all, as an empty entry never is; an entry saved before keeps its words, mood and date.
     */
    fun withoutMissingVoices(next: Journal, before: Journal, isStored: (String) -> Boolean): Journal {
        fun ok(e: JournalEntry) = e.voice == null || isStored(e.voice)
        if (next.entries.all(::ok)) return next
        val known = before.entries.mapTo(HashSet()) { it.id }
        return next.copy(
            entries = next.entries.mapNotNull { e ->
                when {
                    ok(e) -> e
                    e.text.isBlank() && e.id !in known -> null
                    else -> e.copy(voice = null, voiceMs = 0)
                }
            },
        )
    }
}
