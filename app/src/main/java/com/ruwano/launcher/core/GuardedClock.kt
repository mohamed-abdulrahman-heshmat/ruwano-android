package com.ruwano.launcher.core

import kotlin.math.min

/** The guarded time at one moment: [guardedMs] was the guarded time when the phone's running clock showed [elapsedMs]. */
data class ClockMark(val guardedMs: Long, val elapsedMs: Long, val boot: String)

/**
 * The time the 24-hour waits are measured against. The phone's date can be changed in Android's settings, and
 * a wait that trusted it would end the moment the date is set a day ahead. Guarded time moves only as fast as
 * the phone really ran: from the last [ClockMark] it advances with the running clock, and it is never ahead
 * of the phone's date. After a restart nothing is added for the time the phone was off (there is no way to
 * measure it that the person cannot change), so a wait can take longer than 24 hours, never less.
 *
 * Pure, so it is unit-tested. The mark is kept by the caller.
 */
object GuardedClock {
    fun now(mark: ClockMark?, wallMs: Long, elapsedMs: Long, boot: String): Long = when {
        mark == null -> wallMs
        boot == mark.boot && elapsedMs >= mark.elapsedMs -> min(wallMs, mark.guardedMs + (elapsedMs - mark.elapsedMs))
        else -> min(wallMs, mark.guardedMs)
    }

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
        ClockMark(now(previous, wallMs, elapsedMs, boot), elapsedMs, boot)

    fun encode(m: ClockMark): String = "${m.guardedMs}|${m.elapsedMs}|${m.boot}"

    fun decode(text: String?): ClockMark? {
        val p = text?.split('|', limit = 3) ?: return null
        val guarded = p.getOrNull(0)?.toLongOrNull() ?: return null
        val elapsed = p.getOrNull(1)?.toLongOrNull() ?: return null
        return ClockMark(guarded, elapsed, p.getOrNull(2) ?: return null)
    }
}
