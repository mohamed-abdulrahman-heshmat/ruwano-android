package com.ruwano.launcher.core

/** The next number of days the day counter heads for, so a long count has something near in front of it. Pure, unit-tested. */
object CounterStops {
    private val stops = listOf(3L, 7L, 14L, 30L, 60L, 90L, 180L, 365L)
    private const val YEAR = 365L

    /** The first stop after [days]; past the first year, every full year. */
    fun next(days: Long): Long = stops.firstOrNull { it > days } ?: ((days / YEAR + 1) * YEAR)
}
