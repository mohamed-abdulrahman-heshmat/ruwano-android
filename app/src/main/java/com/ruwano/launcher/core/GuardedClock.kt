package com.ruwano.launcher.core

import kotlin.math.min

/**
 * The guarded time at one moment: [guardedMs] was the guarded time when the phone's running clock showed [elapsedMs].
 *
 * @param behindMs how far the phone's date was behind the guarded time when the phone started: its clock was lost (a flat
 * battery), so that date is no limit for the guarded time until it is right again. 0 almost always.
 */
data class ClockMark(val guardedMs: Long, val elapsedMs: Long, val boot: String, val behindMs: Long = 0L)

/**
 * The time the 24-hour waits are measured against. The phone's date can be changed in Android's settings, and
 * a wait that trusted it would end the moment the date is set a day ahead. Guarded time moves only as fast as
 * the phone really ran: from the last [ClockMark] it advances with the running clock, and it is never ahead
 * of the phone's date. After a restart nothing is added for the time the phone was off (there is no way to
 * measure it that the person cannot change), so a wait can take longer than 24 hours, never less.
 *
 * A date that went back while the phone was off is not the person's doing (a date moved back by hand is kept before any
 * restart, see [lowered]): the phone's clock was lost. Guarded time then goes on from where it was. Taken down to that date,
 * a break of 30 minutes, with every app closed, would have run for years.
 *
 * Pure, so it is unit-tested. The mark is kept by the caller.
 */
object GuardedClock {
    fun now(mark: ClockMark?, wallMs: Long, elapsedMs: Long, boot: String): Long = when {
        mark == null -> wallMs
        sameRun(mark, elapsedMs, boot) -> min(wallMs + mark.behindMs, mark.guardedMs + (elapsedMs - mark.elapsedMs))
        else -> mark.guardedMs
    }

    private fun sameRun(mark: ClockMark, elapsedMs: Long, boot: String) = boot == mark.boot && elapsedMs >= mark.elapsedMs

    /**
     * [now] is below what [mark] runs to: the date was set back. The caller keeps this lower time at once, so a wait set
     * from it does not end the moment the date is set right again.
     */
    fun lowered(mark: ClockMark?, nowMs: Long, elapsedMs: Long, boot: String): Boolean =
        mark != null && mark.boot == boot && elapsedMs >= mark.elapsedMs &&
            nowMs < mark.guardedMs + (elapsedMs - mark.elapsedMs) - LOWERED_SLACK_MS

    private const val LOWERED_SLACK_MS = 1_000L

    /** The mark to keep for this moment. */
    fun mark(previous: ClockMark?, wallMs: Long, elapsedMs: Long, boot: String): ClockMark =
        now(previous, wallMs, elapsedMs, boot).let { ClockMark(it, elapsedMs, boot, behind(previous, it, wallMs, elapsedMs, boot)) }

    /** See [ClockMark.behindMs]: measured at the start of a run, and over once the phone's date is no longer behind [nowMs]. */
    private fun behind(previous: ClockMark?, nowMs: Long, wallMs: Long, elapsedMs: Long, boot: String): Long = when {
        previous == null || wallMs >= nowMs -> 0L
        sameRun(previous, elapsedMs, boot) -> previous.behindMs
        else -> nowMs - wallMs
    }

    fun encode(m: ClockMark): String =
        (if (m.behindMs > 0L) "${m.guardedMs}$BEHIND${m.behindMs}" else "${m.guardedMs}") + "|${m.elapsedMs}|${m.boot}"

    fun decode(text: String?): ClockMark? {
        val p = text?.split('|', limit = 3) ?: return null
        val time = p[0].split(BEHIND, limit = 2)
        val guarded = time[0].toLongOrNull() ?: return null
        val behind = if (time.size > 1) time[1].toLongOrNull() ?: return null else 0L
        val elapsed = p.getOrNull(1)?.toLongOrNull() ?: return null
        return ClockMark(guarded, elapsed, p.getOrNull(2) ?: return null, behind)
    }

    /** Between the two times of a saved mark whose date is behind. */
    private const val BEHIND = "~"
}
