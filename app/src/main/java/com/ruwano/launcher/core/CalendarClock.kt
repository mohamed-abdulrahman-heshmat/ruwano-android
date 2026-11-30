package com.ruwano.launcher.core

import kotlin.math.abs

/**
 * The phone's date at one moment, with the jumps the person made in Android's settings measured and taken out.
 * [offsetMs] is how far the phone's date was moved: the date now is [wallMs] minus it, so a day set ahead does
 * not start a new day (and a fresh daily limit) for an app.
 *
 * @param untrusted the phone's date went back across a restart, which only a lost clock does (a flat battery):
 * the next jump is the date being set right, so it ends the offset instead of adding to it.
 */
data class CalendarMark(
    val wallMs: Long,
    val elapsedMs: Long,
    val boot: String,
    val offsetMs: Long,
    val untrusted: Boolean = false,
)

/**
 * The calendar day the daily limits count in. Unlike [GuardedClock] it never falls behind real time: a wait may
 * take longer after a restart, but a day that starts hours late would count yesterday's use against today.
 *
 * Within one run of the phone, a change of the date shows as a gap between how far the date moved and how far the
 * running clock moved; that gap is the jump, and it is taken out whatever its size (a size limit would let a bigger
 * jump through). The caller measures at the moment the date changes (Android's time-set broadcast), so a restart
 * right after a change does not hide it. Setting the date right again is a jump back, which takes the offset back.
 *
 * After a restart the running clock restarts too, so nothing new is measured: the offset is kept. Two cases end it,
 * because there the phone's date itself was wrong and the next jump is it being set right:
 * - a calendar date before [UNSET_BEFORE_MS], which no phone running Ruwano can really be at;
 * - a phone date that went back across a restart (the time-set broadcast measures a date moved back by hand
 *   before any restart, so only a lost clock gets here).
 *
 * Pure, so it is unit-tested. The mark is kept by the caller.
 */
object CalendarClock {
    const val TOLERANCE_MS = 20_000L

    /** 2026-01-01 00:00 UTC: earlier than any build of this app, so a calendar before it was never set. */
    const val UNSET_BEFORE_MS = 1_767_225_600_000L

    fun next(previous: CalendarMark?, wallMs: Long, elapsedMs: Long, boot: String): CalendarMark {
        if (previous == null) return CalendarMark(wallMs, elapsedMs, boot, 0L)
        val restarted = boot != previous.boot || elapsedMs < previous.elapsedMs
        if (restarted) {
            val lost = wallMs < previous.wallMs - TOLERANCE_MS
            return CalendarMark(wallMs, elapsedMs, boot, if (lost) 0L else previous.offsetMs, previous.untrusted || lost)
        }
        val drift = jump(previous, wallMs, elapsedMs, boot)
        return when {
            drift == 0L -> previous.copy(wallMs = wallMs, elapsedMs = elapsedMs)
            previous.untrusted || now(previous) < UNSET_BEFORE_MS -> CalendarMark(wallMs, elapsedMs, boot, 0L)
            else -> CalendarMark(wallMs, elapsedMs, boot, previous.offsetMs + drift)
        }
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

    /**
     * The phone-date ranges that hold today's screen events. Android stamps each event with the phone's date at that
     * moment, so after a jump today's events sit in two places: those from before it on the calendar's own date
     * ([calendarMidnightMs] to [calendarNowMs]), those after it on the phone's date, as long ago as the calendar day
     * has run. With no jump both are the same range. Anything between them is another day and is not counted.
     */
    fun todayRanges(calendarNowMs: Long, calendarMidnightMs: Long, wallNowMs: Long): List<LongRange> {
        val calendarDay = calendarMidnightMs..calendarNowMs
        val phoneDay = (wallNowMs - (calendarNowMs - calendarMidnightMs))..wallNowMs
        return if (calendarDay == phoneDay) listOf(calendarDay) else listOf(calendarDay, phoneDay)
    }

    fun encode(m: CalendarMark): String = "${m.wallMs}|${m.elapsedMs}|${m.offsetMs}|${if (m.untrusted) 1 else 0}|${m.boot}"

    fun decode(text: String?): CalendarMark? {
        val p = text?.split('|', limit = 5) ?: return null
        val wall = p.getOrNull(0)?.toLongOrNull() ?: return null
        val elapsed = p.getOrNull(1)?.toLongOrNull() ?: return null
        val offset = p.getOrNull(2)?.toLongOrNull() ?: return null
        // The first form (0.6.13) had no flag: wall|elapsed|offset|boot.
        if (p.size == 4) return CalendarMark(wall, elapsed, p[3], offset)
        val flag = p.getOrNull(3)?.takeIf { it == "0" || it == "1" } ?: return null
        return CalendarMark(wall, elapsed, p.getOrNull(4) ?: return null, offset, flag == "1")
    }
}
