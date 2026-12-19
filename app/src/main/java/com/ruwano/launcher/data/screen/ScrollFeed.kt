package com.ruwano.launcher.data.screen

import com.ruwano.launcher.core.ScrollTimeline

/**
 * How far the page of the front app scrolled, as [CoverScrollService] hears it from Android, kept over time
 * ([ScrollTimeline]). The capture loop asks how far the page moved between two of its frames.
 */
object ScrollFeed {
    private val timeline = ScrollTimeline()

    @Volatile
    private var pkg = ""

    @Volatile
    var isConnected = false
        private set

    /**
     * When the front app last reported any scroll, up, down or sideways ([android.os.SystemClock.elapsedRealtimeNanos];
     * 0 before the first). The cover asks it when its covers hide the whole page and so cannot see the page move.
     */
    @Volatile
    var lastHeardNanos = 0L
        private set

    fun heard(atNanos: Long) {
        lastHeardNanos = atNanos
    }

    fun connected(on: Boolean) {
        isConnected = on
        if (!on) timeline.clear()
    }

    /** [pkg]'s list scrolled by [dy] screen pixels (up positive) at [atNanos] ([android.os.SystemClock.elapsedRealtimeNanos]). */
    fun report(atNanos: Long, pkg: String, dy: Int) {
        // Another app's list: not the page before.
        if (pkg != this.pkg) timeline.clear()
        this.pkg = pkg
        timeline.add(atNanos, dy)
    }

    /** How far the page moved between two moments, in screen pixels (up positive); null when it is not known. */
    fun moved(fromNanos: Long, toNanos: Long): Double? = if (isConnected) timeline.moved(fromNanos, toNanos) else null

    fun reset() = timeline.clear()
}
