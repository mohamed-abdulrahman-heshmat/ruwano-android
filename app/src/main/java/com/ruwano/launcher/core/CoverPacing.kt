package com.ruwano.launcher.core

/** What the cover loop does on one tick: look for people, go on with what was found, or do nothing. */
enum class CoverPass { Detect, Reuse, Rest }

/**
 * Keeps the cover loop from doing the same work twice. Looking for people is the costly part (the screen is
 * looked at in pieces, see [CoverTiles]), so a screen that did not change is looked at only until every piece
 * had its turn. After that the loop only goes on while an answer is still owed (CLIP or the explicit-picture
 * check is working), and rests until the screen changes.
 */
class CoverPacing {
    private var looks = 0

    /**
     * @param changed the screen differs from the last one (outside the covers Ruwano drew)
     * @param waiting an answer is owed that a later tick must apply
     * @param turns how many looks it takes for every piece of the screen to be seen
     */
    fun next(changed: Boolean, waiting: Boolean, turns: Int): CoverPass {
        if (changed) looks = 0
        return when {
            looks < turns -> {
                looks++
                CoverPass.Detect
            }
            waiting -> CoverPass.Reuse
            else -> CoverPass.Rest
        }
    }

    fun reset() {
        looks = 0
    }

    companion object {
        /** The values of PowerManager.THERMAL_STATUS_SEVERE and THERMAL_STATUS_CRITICAL. */
        const val THERMAL_SEVERE = 3
        const val THERMAL_CRITICAL = 4

        /** Time between two ticks. A hot phone is looked at less often; what is found stays the same. */
        fun intervalMs(thermal: Int): Long {
            val base = 1000L / CoverRules.FPS
            return when {
                thermal >= THERMAL_CRITICAL -> base * 4
                thermal >= THERMAL_SEVERE -> base * 2
                else -> base
            }
        }
    }
}

/**
 * Tells whether two frames show the same screen. Each frame is cut into [GRID] x [GRID] cells and every pixel
 * of a cell goes into the number of that cell, so any change shows. Cells under the covers Ruwano drew are
 * left out: the capture sees the covers too, and redrawing one must not count as the screen changing.
 */
object FrameCells {
    const val GRID = 24

    /** One number per cell for a [w] x [h] picture given as ARGB pixels, row by row. */
    fun of(px: IntArray, w: Int, h: Int, grid: Int = GRID): IntArray {
        val cells = IntArray(grid * grid)
        if (w <= 0 || h <= 0) return cells
        val column = IntArray(w) { x -> x * grid / w }
        for (y in 0 until h) {
            val row = (y * grid / h) * grid
            val start = y * w
            for (x in 0 until w) {
                val i = row + column[x]
                cells[i] = cells[i] * 31 + px[start + x]
            }
        }
        return cells
    }

    /** True when every cell that no cover touches is the same in [a] and [b]. */
    fun same(a: IntArray, b: IntArray, covers: List<CoverArea>, grid: Int = GRID): Boolean {
        if (a.size != b.size || a.size != grid * grid) return false
        for (i in a.indices) if (a[i] != b[i] && !covered(i, covers, grid)) return false
        return true
    }

    /**
     * True when [a] and [b] are two different screens: at least [NEW_SCREEN] of the cells that no cover
     * touches changed. Another app coming to the front, a new page and a fast scroll are; a blinking cursor,
     * a clock or a small video in a page are not.
     */
    fun newScreen(a: IntArray, b: IntArray, covers: List<CoverArea>, grid: Int = GRID): Boolean {
        if (a.size != b.size || a.size != grid * grid) return true
        var open = 0
        var changed = 0
        for (i in a.indices) {
            if (covered(i, covers, grid)) continue
            open++
            if (a[i] != b[i]) changed++
        }
        return open >= MIN_OPEN_CELLS && changed >= open * NEW_SCREEN
    }

    private const val NEW_SCREEN = 0.5f
    private const val MIN_OPEN_CELLS = 8

    private fun covered(i: Int, covers: List<CoverArea>, grid: Int): Boolean {
        val edge = 0.5f / grid
        val left = (i % grid).toFloat() / grid
        val top = (i / grid).toFloat() / grid
        val right = (i % grid + 1f) / grid
        val bottom = (i / grid + 1f) / grid
        return covers.any { left < it.right + edge && right > it.left - edge && top < it.bottom + edge && bottom > it.top - edge }
    }
}

/**
 * Covers that came down but can still be in a captured frame. Taking a cover down is asked on one thread and
 * done on another, and the capture runs on its own clock: for a moment the newest frame still shows the cover.
 * A pixelated cover looks enough like a face to be found as one, and a cover put up for that finding would
 * sit over nothing and keep itself alive. So what is found under a cover that just came down is not believed
 * until a frame arrives that was drawn after the cover was gone.
 *
 * [changing], [settled] and [hides] belong to the capture thread; [applied] is called by the thread that owns
 * the cover windows.
 */
class CoverGhosts(private val maxWaitNs: Long = MAX_WAIT_NS) {
    private var areas: List<CoverArea> = emptyList()
    private var asked = 0

    @Volatile private var doneNs = 0L

    @Volatile private var done = 0

    val pending: Boolean get() = areas.isNotEmpty()

    /** The covers on screen go from [before] to [after]. Returns the number to hand to [applied]. */
    fun changing(before: List<CoverArea>, after: List<CoverArea>): Int {
        if (CoverRules.uncovers(before, after)) areas = (areas + before).takeLast(CoverRules.MAX_AREAS * 2)
        return ++asked
    }

    /** The cover windows now show what change number [change] asked for. */
    fun applied(change: Int, nowNs: Long) {
        doneNs = nowNs
        done = change
    }

    /**
     * True once the frames show the screen without the covers that came down: the newest frame ([frameNs],
     * null when there is no new one) was drawn after the last change was applied, or the wait is over.
     */
    fun settled(frameNs: Long?, nowNs: Long): Boolean {
        if (areas.isEmpty()) return true
        if (done != asked) return false
        val at = doneNs
        // A frame time that is not on this clock (zero, in the future, long ago) says nothing: the time the
        // frame was taken is used instead.
        val drawn = frameNs?.let { if (it in (nowNs - TRUSTED_NS)..nowNs) it else nowNs }
        if ((drawn != null && drawn >= at) || nowNs - at > maxWaitNs) {
            areas = emptyList()
            return true
        }
        return false
    }

    /** True when [area] lies under a cover that may still be in the frame. */
    fun hides(area: CoverArea): Boolean = areas.isNotEmpty() && CoverRules.hidden(area, areas)

    fun reset() {
        areas = emptyList()
    }

    private companion object {
        const val MAX_WAIT_NS = 1_500_000_000L
        const val TRUSTED_NS = 10_000_000_000L
    }
}

/**
 * The part of the screen that no cover hides, compared pixel by pixel between two frames.
 *
 * [FrameCells] works on large cells, and a cell that any cover touches does not count. When covers fill most
 * of the screen (a feed of full-width photos of people), the only open parts are thin gaps between covers,
 * narrower than a cell, so a scroll was never seen: the covers stayed over the old content and the new one
 * moved in under them (owner's phone, 2026-11-16). This looks at the real pixels of those gaps.
 *
 * The status bar and the navigation bar are left out: they never show the page, and the clock changes.
 */
object OpenView {
    data class Change(val open: Int, val changed: Int)

    /** Every [STEP]-th pixel in both directions is compared. */
    const val STEP = 2

    /** Pixels kept away from a cover's edge: its rounded corners and smoothing must not count as the page. */
    const val MARGIN = 2

    /** A pixel changed when one of its colors moved by more than this (out of 255). */
    const val PIXEL_DIFF = 24
    const val TOP_BAR = 0.04f
    const val BOTTOM_BAR = 0.06f

    /** Below this share of open pixels the screen is "mostly covered": the cells cannot follow it. */
    const val MOSTLY_COVERED = 0.25f

    /** Below this share nothing of the page is open at all. */
    const val BLIND = 0.005f
    private const val MIN_CHANGED = 30

    fun compare(a: IntArray, b: IntArray, w: Int, h: Int, covers: List<CoverArea>): Change {
        if (w <= 0 || h <= 0 || a.size != w * h || b.size != w * h) return Change(0, 0)
        val rects = covers.map {
            intArrayOf(
                (it.left * w).toInt() - MARGIN,
                (it.top * h).toInt() - MARGIN,
                kotlin.math.ceil(it.right * w).toInt() + MARGIN,
                kotlin.math.ceil(it.bottom * h).toInt() + MARGIN,
            )
        }
        val y0 = (h * TOP_BAR).toInt()
        val y1 = (h * (1 - BOTTOM_BAR)).toInt()
        var open = 0
        var changed = 0
        var y = y0
        while (y < y1) {
            var x = 0
            while (x < w) {
                if (rects.none { x >= it[0] && x < it[2] && y >= it[1] && y < it[3] }) {
                    open++
                    if (differs(a[y * w + x], b[y * w + x])) changed++
                }
                x += STEP
            }
            y += STEP
        }
        return Change(open, changed)
    }

    /** How many pixels [compare] looks at on a [w] x [h] frame with nothing covered. */
    fun samples(w: Int, h: Int): Int {
        val rows = ((h * (1 - BOTTOM_BAR)).toInt() - (h * TOP_BAR).toInt() + STEP - 1) / STEP
        return ((w + STEP - 1) / STEP) * rows.coerceAtLeast(0)
    }

    /** The open part changed enough to be the page moving, not a blinking cursor. */
    fun moved(c: Change): Boolean = c.changed >= maxOf(MIN_CHANGED, c.open / 20)

    fun mostlyCovered(c: Change, w: Int, h: Int): Boolean = c.open < samples(w, h) * MOSTLY_COVERED

    fun blind(c: Change, w: Int, h: Int): Boolean = c.open < samples(w, h) * BLIND

    private fun differs(p: Int, q: Int): Boolean =
        kotlin.math.abs(((p shr 16) and 0xFF) - ((q shr 16) and 0xFF)) > PIXEL_DIFF ||
            kotlin.math.abs(((p shr 8) and 0xFF) - ((q shr 8) and 0xFF)) > PIXEL_DIFF ||
            kotlin.math.abs((p and 0xFF) - (q and 0xFF)) > PIXEL_DIFF
}
