package com.ruwano.launcher.core

import kotlin.math.abs

/** A stretch of calendar time ([fromMs] to [toMs]) during which the phone's date was [offsetMs] away from it. */
data class CalendarSegment(val fromMs: Long, val toMs: Long, val offsetMs: Long)

/**
 * The phone's date at one moment, with the jumps the person made in Android's settings measured and taken out.
 * [offsetMs] is how far the phone's date was moved: the date now is [wallMs] minus it, so a day set ahead does
 * not start a new day (and a fresh daily limit) for an app.
 *
 * @param untrusted the phone's date went back across a restart, which only a lost clock does (a flat battery):
 * the next jump is the date being set right, so it ends the offset instead of adding to it.
 * @param sinceMs the calendar time [offsetMs] began (the last jump); 0 when there was none.
 * @param earlier the stretches before that, of the last two days, so today's screen events are found whatever date
 * they carry ([CalendarClock.todayRanges]).
 */
data class CalendarMark(
    val wallMs: Long,
    val elapsedMs: Long,
    val boot: String,
    val offsetMs: Long,
    val untrusted: Boolean = false,
    val sinceMs: Long = 0L,
    val earlier: List<CalendarSegment> = emptyList(),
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

    /** Stretches kept: two days of them, at most this many (each jump makes one). */
    private const val KEEP_MS = 2L * 24 * 60 * 60 * 1000
    private const val KEEP_SEGMENTS = 8

    fun next(previous: CalendarMark?, wallMs: Long, elapsedMs: Long, boot: String): CalendarMark {
        if (previous == null) return CalendarMark(wallMs, elapsedMs, boot, 0L)
        val restarted = boot != previous.boot || elapsedMs < previous.elapsedMs
        if (restarted) {
            val lost = wallMs < previous.wallMs - TOLERANCE_MS
            if (lost) return CalendarMark(wallMs, elapsedMs, boot, 0L, untrusted = true)
            return previous.copy(wallMs = wallMs, elapsedMs = elapsedMs, boot = boot)
        }
        val drift = jump(previous, wallMs, elapsedMs, boot)
        if (drift == 0L) return previous.copy(wallMs = wallMs, elapsedMs = elapsedMs)
        val setRight = previous.untrusted || now(previous) < UNSET_BEFORE_MS
        val offset = if (setRight) 0L else previous.offsetMs + drift
        val at = wallMs - offset
        if (setRight) return CalendarMark(wallMs, elapsedMs, boot, 0L, sinceMs = at)
        val ended = CalendarSegment(previous.sinceMs, at, previous.offsetMs)
        val kept = (previous.earlier + ended).filter { it.toMs > at - KEEP_MS }.takeLast(KEEP_SEGMENTS)
        return CalendarMark(wallMs, elapsedMs, boot, offset, sinceMs = at, earlier = kept)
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
     * moment, so each stretch of today with its own offset sits in its own range: its calendar times moved by its
     * offset. With no jump that is midnight to now. Anything outside them is another day and is not counted.
     */
    fun todayRanges(mark: CalendarMark, calendarMidnightMs: Long): List<LongRange> {
        val calendarNow = now(mark)
        val stretches = mark.earlier + CalendarSegment(mark.sinceMs, calendarNow, mark.offsetMs)
        return stretches.mapNotNull { s ->
            val from = maxOf(calendarMidnightMs, s.fromMs)
            val to = minOf(calendarNow, s.toMs)
            if (from > to) null else (from + s.offsetMs)..(to + s.offsetMs)
        }
    }

    fun encode(m: CalendarMark): String {
        val earlier = m.earlier.joinToString(";") { "${it.fromMs}:${it.toMs}:${it.offsetMs}" }
        return "${m.wallMs}|${m.elapsedMs}|${m.offsetMs}|${if (m.untrusted) 1 else 0}|${m.sinceMs}|$earlier|${m.boot}"
    }

    fun decode(text: String?): CalendarMark? {
        val p = text?.split('|', limit = 7) ?: return null
        val wall = p.getOrNull(0)?.toLongOrNull() ?: return null
        val elapsed = p.getOrNull(1)?.toLongOrNull() ?: return null
        val offset = p.getOrNull(2)?.toLongOrNull() ?: return null
        // The first form (0.6.13): wall|elapsed|offset|boot. Its offset is older than today, so it holds all of today.
        if (p.size == 4) return CalendarMark(wall, elapsed, p[3], offset)
        if (p.size != 7) return null
        val flag = p[3].takeIf { it == "0" || it == "1" } ?: return null
        val since = p[4].toLongOrNull() ?: return null
        val earlier = if (p[5].isEmpty()) {
            emptyList()
        } else {
            p[5].split(';').map { s ->
                val f = s.split(':')
                val from = f.getOrNull(0)?.toLongOrNull() ?: return null
                val to = f.getOrNull(1)?.toLongOrNull() ?: return null
                CalendarSegment(from, to, f.getOrNull(2)?.toLongOrNull() ?: return null)
            }
        }
        return CalendarMark(wall, elapsed, p[6], offset, flag == "1", since, earlier)
    }
}
