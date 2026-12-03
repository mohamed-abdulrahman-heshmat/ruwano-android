package com.ruwano.launcher.core

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** How the journal says when an entry was written and how long a voice note is. Pure, so it is unit-tested. */
object JournalTime {
    /**
     * Calendar days between [atMs] and [nowMs] in [zone], counted up to 2: 0 is today, 1 is yesterday, 2 is earlier.
     * Counted by calendar day, not by 24 hours, so a clock change (DST) never moves an entry to the wrong day. An entry
     * that looks newer than now (the clock was set back) reads as today.
     */
    fun daysAgo(atMs: Long, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): Int {
        fun dayStart(ms: Long) = Calendar.getInstance(zone).apply {
            timeInMillis = ms
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val at = dayStart(atMs)
        val now = dayStart(nowMs)
        var days = 0
        while (at.before(now) && days < 2) {
            at.add(Calendar.DAY_OF_YEAR, 1)
            days++
        }
        return days
    }

    /** A note's length as minutes and seconds, "1:05", always in Latin digits. A negative length reads as "0:00". */
    fun voiceLength(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60)
    }
}
