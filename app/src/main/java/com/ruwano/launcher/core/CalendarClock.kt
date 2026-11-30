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
 *
 * Within one run of the phone, a change of the date shows as a gap between how far the date moved and how far the
 * running clock moved; that gap is the jump, and it is taken out whatever its size. After a restart the running
 * clock restarts too, so the jump already measured is kept and nothing new is guessed. The caller measures at the
 * moment the date changes (Android's time-set broadcast), so a restart right after a change does not hide it.
 *
 * Two jumps are the date being set right, not a way round a limit, and end every earlier offset:
 * - one made while Android sets the time from the network (the person cannot set the date then);
 * - one away from a calendar date before [UNSET_BEFORE_MS], which no phone running Ruwano can really be at (a flat
 *   battery, a new phone). The calendar date is checked, not the phone's: a date the person set back to an old year
 *   was measured, so the calendar is still today and the next jump is taken out as usual.
 *
 * Pure, so it is unit-tested. The mark is kept by the caller.
 */
object CalendarClock {
    const val TOLERANCE_MS = 20_000L

    /** 2026-01-01 00:00 UTC: earlier than any build of this app, so a calendar before it was never set. */
    const val UNSET_BEFORE_MS = 1_767_225_600_000L

    /**
     * @param networkTime whether Android sets the time from the network now. Read only when a jump is measured.
     */
    fun next(
        previous: CalendarMark?,
        wallMs: Long,
        elapsedMs: Long,
        boot: String,
        networkTime: () -> Boolean = { false },
    ): CalendarMark {
        if (previous == null) return CalendarMark(wallMs, elapsedMs, boot, 0L)
        val drift = jump(previous, wallMs, elapsedMs, boot)
        val offset = when {
            drift == 0L -> previous.offsetMs
            now(previous) < UNSET_BEFORE_MS || networkTime() -> 0L
            else -> previous.offsetMs + drift
        }
        return CalendarMark(wallMs, elapsedMs, boot, offset)
    }

    /**
     * How far the phone's date was moved since [previous], or 0 when it was not (or it cannot be told: no mark, a
     * restart). The caller saves a mark after every jump, so the same jump is never measured twice.
     */
    fun jump(previous: CalendarMark?, wallMs: Long, elapsedMs: Long, boot: String): Long {
        if (previous == null || boot != previous.boot || elapsedMs < previous.elapsedMs) return 0L
        val drift = wallMs - (previous.wallMs + (elapsedMs - previous.elapsedMs))
        return if (abs(drift) > TOLERANCE_MS) drift else 0L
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
