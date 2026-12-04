package com.ruwano.launcher.core

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Bedtime: the night hours the person (or the guardian) chose. While it runs every app is held, Phone, Camera and
 * Settings too (owner, 2026-12-04): Ruwano's Just for today activities are what stays, and the trusted person's Call
 * opens the phone app for that number ([ForegroundPolicy] lets a call through before it looks at bedtime). Unlike a break it
 * comes back every night, and it is part of protection: a change that covers less of the night is a loosening
 * ([FrictionPolicy]), a change that covers more is at once.
 *
 * Times are minutes after local midnight. A plan whose start is after its end runs across midnight (22:00 to 06:00).
 *
 * @property on bedtime comes back every night.
 */
data class Bedtime(val on: Boolean = false, val startMin: Int = DEFAULT_START, val endMin: Int = DEFAULT_END) {
    companion object {
        const val DAY_MIN = 24 * 60
        const val DEFAULT_START = 22 * 60
        const val DEFAULT_END = 6 * 60

        /** The shortest and longest nights a plan may hold. A plan longer than half a day would close the phone by day. */
        const val MIN_LENGTH_MIN = 30
        const val MAX_LENGTH_MIN = 12 * 60
    }
}

object BedtimeRules {
    /** Minutes from start to end, going forward across midnight. */
    fun lengthMin(b: Bedtime): Int = Math.floorMod(b.endMin - b.startMin, Bedtime.DAY_MIN)

    /** Times inside the day, and a night neither shorter than half an hour nor longer than twelve hours. */
    fun valid(b: Bedtime): Boolean =
        b.startMin in 0 until Bedtime.DAY_MIN &&
            b.endMin in 0 until Bedtime.DAY_MIN &&
            lengthMin(b) in Bedtime.MIN_LENGTH_MIN..Bedtime.MAX_LENGTH_MIN

    /** True when minute [minuteOfDay] lies inside the plan's hours (start included, end not), on or off. */
    fun inHours(b: Bedtime, minuteOfDay: Int): Boolean =
        Math.floorMod(minuteOfDay - b.startMin, Bedtime.DAY_MIN) < lengthMin(b)

    fun minuteOfDay(nowMs: Long, zone: ZoneId): Int {
        val t = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalTime()
        return t.hour * 60 + t.minute
    }

    fun active(b: Bedtime, nowMs: Long, zone: ZoneId): Boolean = b.on && valid(b) && inHours(b, minuteOfDay(nowMs, zone))

    /**
     * When the bedtime running at [nowMs] ends; null when none runs. The end is the next local [Bedtime.endMin]
     * after now, read in [zone] (a clock change for summer time moves it with the clock, as an alarm does).
     */
    fun endsAt(b: Bedtime, nowMs: Long, zone: ZoneId): Long? {
        if (!active(b, nowMs, zone)) return null
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val end = LocalTime.of(b.endMin / 60, b.endMin % 60)
        var at = now.toLocalDate().atTime(end).atZone(zone)
        if (!at.isAfter(now)) at = now.toLocalDate().plusDays(1).atTime(end).atZone(zone)
        return at.toInstant().toEpochMilli()
    }

    /**
     * True when [next] holds the phone at least as much as [current]: it is on wherever [current] is, every night.
     * Such a change is a tightening and applies at once; anything else is a loosening.
     */
    fun covers(next: Bedtime, current: Bedtime): Boolean {
        if (!current.on || !valid(current)) return true
        if (!next.on || !valid(next)) return false
        return (0 until Bedtime.DAY_MIN).all { m -> !inHours(current, m) || inHours(next, m) }
    }
}
