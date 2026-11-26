package com.ruwano.launcher.data.screen

import com.ruwano.launcher.core.BoundsTimeline
import com.ruwano.launcher.core.PlaceRect

/**
 * Where the pictures of the front app are on the screen, as [CoverBoundsService] reads them, kept as the page's scroll
 * over time ([BoundsTimeline]). The capture loop asks how far the page moved between two of its frames.
 */
object ImageBounds {
    /** The page moves less than this many screen pixels between two readings (a row of pictures is about 240). */
    private const val LIMIT = 330

    private val timeline = BoundsTimeline(LIMIT)

    @Volatile
    private var pkg = ""

    @Volatile
    var isConnected = false
        private set

    fun connected(on: Boolean) {
        isConnected = on
        if (!on) timeline.clear()
    }

    /** A reading of [pkg]'s pictures at [atNanos] ([android.os.SystemClock.elapsedRealtimeNanos]). */
    fun publish(atNanos: Long, pkg: String, rects: List<PlaceRect>) {
        // Another app in front: its page is not the page before.
        if (pkg != this.pkg) timeline.clear()
        this.pkg = pkg
        timeline.add(atNanos, rects)
    }

    /** How far the page moved between two moments, in screen pixels (up positive); null when it is not known. */
    fun moved(fromNanos: Long, toNanos: Long): Double? = if (isConnected) timeline.moved(fromNanos, toNanos) else null

    fun reset() = timeline.clear()
}
