package com.ruwano.launcher.core

/** MD-01: Test mode reminds after 3 and after 7 days. It never ends or switches by itself. */
object TestReminders {
    private const val DAY_MS = 24L * 3600 * 1000
    val DAYS = listOf(3, 7)

    /** The reminder day that is due now, or null. [shown] is the last day already reminded (0 for none). */
    fun due(sinceMs: Long, nowMs: Long, shown: Int): Int? {
        if (nowMs < sinceMs) return null
        val days = (nowMs - sinceMs) / DAY_MS
        return DAYS.lastOrNull { days >= it }?.takeIf { it > shown }
    }
}
