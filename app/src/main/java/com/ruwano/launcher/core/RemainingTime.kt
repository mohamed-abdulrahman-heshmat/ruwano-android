package com.ruwano.launcher.core

data class Remaining(val hours: Long, val minutes: Long)

/** Splits a wait in milliseconds into whole hours and minutes, rounding up so a running wait never reads 0. */
object RemainingTime {
    fun of(ms: Long): Remaining {
        val totalMinutes = roundUpToMinute(ms) / 60_000
        return Remaining(totalMinutes / 60, totalMinutes % 60)
    }

    /** [ms] rounded up to a whole minute, never negative. A running wait never reads as zero. */
    fun roundUpToMinute(ms: Long): Long = (ms.coerceAtLeast(0) + 59_999) / 60_000 * 60_000
}
