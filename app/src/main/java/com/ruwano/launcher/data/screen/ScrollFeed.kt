package com.ruwano.launcher.data.screen

import com.ruwano.launcher.core.PageFollow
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

    /** When the front app last reported a move without its size ([com.ruwano.launcher.core.LostMove]); 0: never. */
    @Volatile
    var lostNanos = 0L
        private set

    fun lost(atNanos: Long) {
        lostNanos = atNanos
    }

    @Volatile
    private var lastAcrossNanos = 0L

    /** The front app reported a move to the side. */
    fun across(atNanos: Long) {
        lastAcrossNanos = atNanos
    }

    /** Whether a move to the side was reported so lately that the frame of [atNanos] can show it. */
    fun heardAcross(atNanos: Long): Boolean = lastAcrossNanos != 0L && atNanos - lastAcrossNanos < RECENT_NANOS

    /** The copy of the helper that connected last. */
    private var owner: Any? = null

    /** [who], a copy of the helper, is connected. */
    @Synchronized
    fun up(who: Any) {
        owner = who
        isConnected = true
    }

    /**
     * [who] is going away. A late onUnbind or onDestroy of an older copy must not end the connection of a newer one: the covers
     * then measured pixels until the next restart, with the helper on. The Settings guard had this fault on a phone.
     */
    @Synchronized
    fun down(who: Any) {
        if (owner != null && owner !== who) return
        owner = null
        isConnected = false
        timeline.clear()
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

    /** Where the page was at two frames, for [PageFollow], in frame pixels: [scale] of a screen pixel each. */
    fun word(fromNanos: Long, toNanos: Long, scale: Double): PageFollow.Word {
        val ms = toNanos / 1_000_000L
        if (!isConnected) return PageFollow.Word(timeline.line, null, null, false, ms)
        val recent = toNanos - lastHeardNanos < RECENT_NANOS
        return PageFollow.Word(timeline.line, timeline.offsetAt(fromNanos)?.times(scale), timeline.offsetAt(toNanos)?.times(scale), recent, ms)
    }

    /** The line of places that is current, and where the page was at [atNanos] as is known by now, [scale] of a screen pixel each. */
    val line: Int get() = timeline.line

    fun placeAt(atNanos: Long, scale: Double): Double? = if (isConnected) timeline.offsetAt(atNanos)?.times(scale) else null

    fun reset() = timeline.clear()

    /** A report comes at most this late: they wait for the main thread, up to 0.4 s behind the covers' own drawing. */
    private const val RECENT_NANOS = 500_000_000L
}
