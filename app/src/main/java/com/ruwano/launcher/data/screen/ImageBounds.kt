package com.ruwano.launcher.data.screen

import android.graphics.Rect

/**
 * Where the pictures of the front app were on the screen at the last few moments, as [CoverBoundsService] read them.
 * Read by the capture loop. Each [Snapshot] has the time it was read (the clock of [android.os.SystemClock.elapsedRealtimeNanos]).
 */
object ImageBounds {
    class Snapshot(val atNanos: Long, val pkg: String, val rects: List<Rect>)

    private val history = ArrayDeque<Snapshot>()

    @Volatile
    var isConnected = false
        private set

    fun connected(on: Boolean) {
        isConnected = on
        if (!on) synchronized(history) { history.clear() }
    }

    fun publish(s: Snapshot) = synchronized(history) {
        history.addLast(s)
        while (history.size > KEEP) history.removeFirst()
    }

    /** The snapshots from the last [KEEP], oldest first. */
    fun recent(): List<Snapshot> = synchronized(history) { history.toList() }

    private const val KEEP = 24
}
