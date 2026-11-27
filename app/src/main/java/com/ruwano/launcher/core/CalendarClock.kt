package com.ruwano.launcher.core

import kotlin.math.abs

/**
 * The phone's date at one moment, with the jumps the person made in Android's settings measured and taken out.
 * [offsetMs] is how far the phone's date was moved: the date now is [wallMs] minus it, so a day set ahead does
 * not start a new day (and a fresh daily limit) for an app.
 */
data class CalendarMark(val wallMs: Long, val elapsedMs: Long, val boot: String, val offsetMs: Long)

/**
 * The calendar day the daily limits count in. Unlike [GuardedClock] it never falls behind real time: a wait may
 * take longer after a restart, but a day that starts hours late would count yesterday's use against today.
 * Within one run of the phone, a change of the date shows as a gap between how far the date moved and how far the
 * running clock moved; that gap is the jump. After a restart the running clock restarts too, so the jump already
 * measured is kept and nothing new is guessed. A jump of more than 30 days is a phone with a wrong date being set
 * right (a flat battery, a new phone) more than a way round a limit, so it is dropped: the calendar then follows the phone's date.
 *
 * Pure, so it is unit-tested. The mark is kept by the caller.
 */
object CalendarClock {
    const val TOLERANCE_MS = 20_000L
    const val MAX_OFFSET_MS = 30L * 24 * 60 * 60 * 1000

    fun next(previous: CalendarMark?, wallMs: Long, elapsedMs: Long, boot: String): CalendarMark {
        if (previous == null) return CalendarMark(wallMs, elapsedMs, boot, 0L)
        var offset = previous.offsetMs
        if (boot == previous.boot && elapsedMs >= previous.elapsedMs) {
            val drift = wallMs - (previous.wallMs + (elapsedMs - previous.elapsedMs))
            if (abs(drift) > TOLERANCE_MS) offset += drift
        }
        if (abs(offset) > MAX_OFFSET_MS) offset = 0L
        return CalendarMark(wallMs, elapsedMs, boot, offset)
    }

    fun now(mark: CalendarMark): Long = mark.wallMs - mark.offsetMs

    fun encode(m: CalendarMark): String = "${m.wallMs}|${m.elapsedMs}|${m.offsetMs}|${m.boot}"

    fun decode(text: String?): CalendarMark? {
        val p = text?.split('|', limit = 4) ?: return null
        val wall = p.getOrNull(0)?.toLongOrNull() ?: return null
        val elapsed = p.getOrNull(1)?.toLongOrNull() ?: return null
        val offset = p.getOrNull(2)?.toLongOrNull() ?: return null
        return CalendarMark(wall, elapsed, p.getOrNull(3) ?: return null, offset)
    }
}
