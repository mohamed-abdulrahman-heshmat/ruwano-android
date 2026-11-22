package com.ruwano.launcher.core

/**
 * The units a length of time is written with, largest first. Each part is written with its own plural, so Arabic
 * gets "3 ساعات و5 دقائق", not "3 ساعة و5 دقيقة". A part that is zero is left out: "2 h", not "2 h 0 min".
 */
object DurationParts {
    enum class Kind { Days, Hours, Minutes }

    data class Part(val kind: Kind, val count: Int)

    /** A wait, in hours and minutes: "47 h 59 min", "2 h", "5 min". Nothing left reads "0 min". */
    fun hoursMinutes(t: Remaining): List<Part> = withoutZero(Part(Kind.Hours, t.hours.toInt()), Part(Kind.Minutes, t.minutes.toInt()))

    /** A pause or a step-away: days and hours from one day on, hours and minutes from one hour, else at least 1 min. */
    fun timeLeft(ms: Long): List<Part> {
        val t = RemainingTime.of(ms)
        return when {
            t.hours >= HOURS_PER_DAY -> withoutZero(
                Part(Kind.Days, (t.hours / HOURS_PER_DAY).toInt()),
                Part(Kind.Hours, (t.hours % HOURS_PER_DAY).toInt()),
            )
            t.hours > 0 -> hoursMinutes(t)
            else -> listOf(Part(Kind.Minutes, t.minutes.coerceAtLeast(1).toInt()))
        }
    }

    /** A daily limit: whole hours as hours ("2 h"), anything else in minutes ("90 min"). */
    fun limit(minutes: Int): List<Part> =
        if (minutes >= MINUTES_PER_HOUR && minutes % MINUTES_PER_HOUR == 0) {
            listOf(Part(Kind.Hours, minutes / MINUTES_PER_HOUR))
        } else {
            listOf(Part(Kind.Minutes, minutes))
        }

    private fun withoutZero(large: Part, small: Part): List<Part> = when {
        large.count == 0 -> listOf(small)
        small.count == 0 -> listOf(large)
        else -> listOf(large, small)
    }

    private const val HOURS_PER_DAY = 24
    private const val MINUTES_PER_HOUR = 60
}
