package com.ruwano.launcher.core

/**
 * A scroll report that says where a list is and not how far it went tells nothing when it is the first one
 * ([ScrollPlaces.lost]): the first after the cover went on, or the first of another list. The page went as far as that
 * report without the covers, and every report after it is exact, so the covers stayed about 120 pixels beside their faces
 * for good (owner's phone, 2026-12-22). This tells whether the covers missed that move, or the pixels had measured it.
 *
 * Pure, so it is unit-tested. One thread only.
 */
class LostMove {
    /** The page between two frames: whether it [moved], and whether the pixels said how far ([measured]). */
    private class Pair(val from: Long, val to: Long, val moved: Boolean, val measured: Boolean)

    private val pairs = ArrayDeque<Pair>()
    private var done = 0L

    fun saw(from: Long, to: Long, moved: Boolean, measured: Boolean) {
        pairs.addLast(Pair(from, to, moved, measured))
        while (pairs.size > KEEP) pairs.removeFirst()
    }

    /**
     * True once for a report of [lostAt] whose move the covers did not make. A report can come after the frame that shows
     * its move, and the screen shows the move up to [BEHIND] after the report: the pixels must have measured every pair until
     * then that moved. (The first one alone measured 9 pixels of 62 on the owner's phone.)
     */
    fun missed(lostAt: Long): Boolean {
        if (lostAt == 0L || lostAt == done) return false
        val newest = pairs.lastOrNull() ?: return false
        val first = pairs.firstOrNull { it.to >= lostAt && it.moved && it.from <= lostAt + LATE }
        if (first == null) {
            if (newest.to > lostAt + LATE) done = lostAt
            return false
        }
        val missed = pairs.any { it.to >= first.to && it.from <= lostAt + BEHIND && it.moved && !it.measured }
        if (missed || newest.to > lostAt + BEHIND) done = lostAt
        return missed
    }

    private companion object {
        const val KEEP = 12

        /** The screen shows a move at most this long after its report, in nanoseconds. */
        const val LATE = 400_000_000L

        /** And the whole of it this long after. */
        const val BEHIND = 150_000_000L
    }
}
