package com.ruwano.launcher.core

import kotlin.math.abs

/** A picture's place on the screen, in pixels. */
data class PlaceRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/**
 * How far a page scrolled, from where the system says its pictures are ([PlaceRect]s read by CoverBoundsService), not
 * from the screen's pixels: with most of the page under covers, too little of it is left to measure by pixels.
 * Pure, so it is unit-tested.
 */
object BoundsScroll {
    /** Two places are the same picture when they have the same width and height, give or take [TOLERANCE] pixels. */
    private const val TOLERANCE = 2
    private const val MIN_VOTES = 2

    /** Moves with at least this share of the best move's votes are counted as likely as it. */
    private const val CLEAR = 0.6f

    /**
     * How far the page moved from [before] to [after] (positive: up, as when scrolling down), 0 when it stayed, null
     * when that cannot be told: too few pictures in both.
     * Every picture of [before] votes for the move that takes it to a picture of [after] in the same column and of the
     * same size; the move most pictures agree on wins. Moves up to [limit] pixels are looked at.
     */
    fun shift(before: List<PlaceRect>, after: List<PlaceRect>, limit: Int): Int? {
        if (before.isEmpty() || after.isEmpty()) return null
        val votes = HashMap<Int, Int>()
        for (p in before) {
            for (c in after) {
                if (abs(p.left - c.left) > TOLERANCE || abs(p.width - c.width) > TOLERANCE || abs(p.height - c.height) > TOLERANCE) continue
                val d = p.top - c.top
                if (abs(d) <= limit) votes.merge(d, 1, Int::plus)
            }
        }
        val still = votes[0] ?: 0
        val moved = votes.filterKeys { it != 0 }.entries.sortedByDescending { it.value }
        val best = moved.firstOrNull()
        // The page stayed: pictures vote for no move, and none for another.
        if (best == null || best.value < MIN_VOTES) return if (still >= MIN_VOTES) 0 else null
        // Bars that stay vote for 0 too; the page is what moves when more pictures agree on a move than on none.
        if (still > best.value) return 0
        // A grid's rows look alike: the move of a row more or less also fits, with a few pictures fewer voting for it.
        // The page does not move a whole row between two readings (they are a tenth of a second apart), so of the
        // moves nearly as well supported as the best, the smallest is the one.
        return moved.filter { it.value >= CLEAR * best.value }.minByOrNull { abs(it.key) }?.key
    }
}

/**
 * The scroll of the page over time: each reading of the pictures' places ([add]) is compared to the one before, and the
 * moves are summed into a position of the page at the time of each reading. The move between any two moments is the
 * difference of the positions there, read in between the readings ([offsetAt]).
 */
class BoundsTimeline(private val limit: Int, private val maxGapNanos: Long = DEFAULT_GAP_NANOS) {
    private class Point(val at: Long, val offset: Int)

    private val points = ArrayDeque<Point>()
    private var last: List<PlaceRect> = emptyList()
    private var lastAt = 0L

    /** A reading at [atNanos] (a clock in nanoseconds): [rects] are the pictures' places then. */
    @Synchronized
    fun add(atNanos: Long, rects: List<PlaceRect>) {
        val before = last
        val gap = atNanos - lastAt
        last = rects
        lastAt = atNanos
        if (points.isEmpty() || gap > maxGapNanos) {
            // The first reading, or too long since the one before to be sure nothing was missed: a new chain.
            points.clear()
            points.addLast(Point(atNanos, 0))
            return
        }
        val d = BoundsScroll.shift(before, rects, limit)
        if (d == null) {
            points.clear()
            points.addLast(Point(atNanos, 0))
            return
        }
        points.addLast(Point(atNanos, points.last().offset + d))
        while (points.size > KEEP) points.removeFirst()
    }

    /** The page's position (pixels, up positive) at [atNanos], between two readings of one chain; null outside. */
    @Synchronized
    fun offsetAt(atNanos: Long): Double? {
        if (points.size < 2) return null
        val first = points.first()
        val end = points.last()
        if (atNanos < first.at) return null
        if (atNanos > end.at) {
            // A frame newer than the last reading: the page goes on at the pace of the last two, for a short while.
            if (atNanos - end.at > EXTRAPOLATE_NANOS) return null
            val before = points[points.size - 2]
            val pace = (end.offset - before.offset).toDouble() / (end.at - before.at)
            return end.offset + pace * (atNanos - end.at)
        }
        var a = first
        for (b in points) {
            if (b.at >= atNanos) {
                if (b.at == a.at) return b.offset.toDouble()
                return a.offset + (b.offset - a.offset) * (atNanos - a.at).toDouble() / (b.at - a.at)
            }
            a = b
        }
        return null
    }

    /** How far the page moved between [fromNanos] and [toNanos] (pixels, up positive); null when not known for both. */
    fun moved(fromNanos: Long, toNanos: Long): Double? {
        val a = offsetAt(fromNanos) ?: return null
        val b = offsetAt(toNanos) ?: return null
        return b - a
    }

    @Synchronized
    fun clear() {
        points.clear()
        last = emptyList()
    }

    private companion object {
        const val KEEP = 64
        const val DEFAULT_GAP_NANOS = 400_000_000L
        const val EXTRAPOLATE_NANOS = 150_000_000L
    }
}
