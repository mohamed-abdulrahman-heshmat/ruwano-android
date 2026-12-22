package com.ruwano.launcher.core

/**
 * The scroll of the page over time, from the system's own reports of how far a list moved. A list reports its scroll
 * to Android's accessibility channel at most every tenth of a second, as the sum of the moves since its last report
 * ([add]). The moves are summed into a position of the page at the time of each report, and the move between any two
 * moments is the difference of the positions there ([moved]). Pure, so it is unit-tested.
 */
class ScrollTimeline(private val windowNanos: Long = WINDOW_NANOS) {
    private class Point(val at: Long, val offset: Int)

    private val points = ArrayDeque<Point>()

    /** A report at [atNanos] (a clock in nanoseconds): the page moved [dy] pixels (up positive) since the one before. */
    @Synchronized
    fun add(atNanos: Long, dy: Int) {
        if (dy == 0) return
        val last = points.lastOrNull()
        // Two reports at almost the same moment (two lists of one app), or one older than the last: summed into the
        // last point. Kept apart, the pace between them divided by nearly no time, and the page ran off to infinity.
        if (last != null && atNanos <= last.at + MERGE_NANOS) {
            points.removeLast()
            points.addLast(Point(last.at, last.offset + dy))
            return
        }
        val base = last?.offset ?: 0
        // The move of a report happened in the stretch before it: where the one before it is further back than that, the
        // page stood still until then, so the move is not spread over the pause.
        if (last == null || atNanos - last.at > windowNanos) {
            val from = atNanos - windowNanos
            if (last == null || from > last.at) points.addLast(Point(from, base))
        }
        points.addLast(Point(atNanos, base + dy))
        while (points.size > KEEP) points.removeFirst()
    }

    /** The page's position (pixels, up positive) at [atNanos]; null when no report covers that moment. */
    @Synchronized
    fun offsetAt(atNanos: Long): Double? {
        if (points.size < 2) return null
        val end = points.last()
        if (atNanos < points.first().at) return null
        if (atNanos > end.at) {
            // A moment newer than the last report: the page goes on at the pace of the last stretch, for a short while,
            // and stays where it is after that (the list stopped).
            val gap = atNanos - end.at
            if (gap > AHEAD_NANOS) return end.offset.toDouble()
            val before = points[points.size - 2]
            val pace = (end.offset - before.offset).toDouble() / (end.at - before.at)
            return end.offset + pace * gap
        }
        var a = points.first()
        for (b in points) {
            if (b.at >= atNanos) {
                if (b.at == a.at) return b.offset.toDouble()
                return a.offset + (b.offset - a.offset) * (atNanos - a.at).toDouble() / (b.at - a.at)
            }
            a = b
        }
        return null
    }

    /**
     * How far the page moved between [fromNanos] and [toNanos] (pixels, up positive); null when not known for both.
     * Both moments are read under one lock, so a report or a clear in between cannot mix two timelines.
     */
    @Synchronized
    fun moved(fromNanos: Long, toNanos: Long): Double? {
        val a = offsetAt(fromNanos) ?: return null
        val b = offsetAt(toNanos) ?: return null
        return b - a
    }

    /** Changes whenever the positions start anew ([clear]): one from before says nothing about one from after. */
    @Volatile
    var line = 0
        private set

    @Synchronized
    fun clear() {
        points.clear()
        line++
    }

    private companion object {
        const val KEEP = 96

        /** Android sends a list's scroll report at most this often (View.SEND_RECURRENT_SCROLL_EVENT_TIMEOUT). */
        const val WINDOW_NANOS = 100_000_000L
        const val AHEAD_NANOS = 120_000_000L

        /** Reports closer than this to the last one are one report. */
        const val MERGE_NANOS = 2_000_000L
    }
}
