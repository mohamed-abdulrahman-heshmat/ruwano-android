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

    /**
     * One number per cell for a [w] x [h] picture given as ARGB pixels, row by row. The first [skipTop] rows
     * are left out: Android's status bar, whose clock and network speed change on their own every second or
     * two on some phones and made every still page count as changed.
     */
    fun of(px: IntArray, w: Int, h: Int, grid: Int = GRID, skipTop: Int = 0): IntArray {
        val cells = IntArray(grid * grid)
        if (w <= 0 || h <= 0) return cells
        val column = IntArray(w) { x -> x * grid / w }
        for (y in skipTop.coerceIn(0, h) until h) {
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
 * Each cover that came down waits on its own, at most [maxWaitNs] after it was gone. Before, they all waited
 * until the last change of the covers had been drawn; while the covers kept changing (a page whose status bar
 * shows the network speed changes every second or two), that never happened, the list grew until it took in
 * the whole screen, nothing found was believed, and women whose covers came down were not covered again for
 * 20 seconds and more (owner's phone, 2026-11-16).
 *
 * [changing], [settled] and [hides] belong to the capture thread; [applied] is called by the thread that owns
 * the cover windows.
 */
class CoverGhosts(private val maxWaitNs: Long = MAX_WAIT_NS) {
    /** A cover that came down with change number [change]; [goneNs] is when the windows were seen to show that. */
    private class Ghost(val area: CoverArea, val change: Int, var goneNs: Long = 0L)

    private var ghosts: List<Ghost> = emptyList()

    /** Covers that came down but may still be in the frame. */
    val areas: List<CoverArea> get() = ghosts.map { it.area }
    private var asked = 0

    @Volatile private var doneNs = 0L

    @Volatile private var done = 0

    val pending: Boolean get() = ghosts.isNotEmpty()

    /** The covers on screen go from [before] to [after]. Returns the number to hand to [applied]. */
    fun changing(before: List<CoverArea>, after: List<CoverArea>): Int {
        val change = ++asked
        if (CoverRules.uncovers(before, after)) ghosts = (ghosts + before.map { Ghost(it, change) }).takeLast(CoverRules.MAX_AREAS * 2)
        return change
    }

    /** The cover windows now show what change number [change] asked for. */
    fun applied(change: Int, nowNs: Long) {
        doneNs = nowNs
        done = change
    }

    /**
     * Lets go of each cover that came down once the frames show the screen without it: the newest frame
     * ([frameNs], null when there is no new one) was drawn after that cover was gone, or its wait is over.
     * True when none is left.
     */
    fun settled(frameNs: Long?, nowNs: Long): Boolean {
        if (ghosts.isEmpty()) return true
        // done is read before doneNs: doneNs is then the time of that change or of a later one, never earlier.
        val applied = done
        val at = doneNs
        // A frame time that is not on this clock (zero, in the future, long ago) says nothing: the time the
        // frame was taken is used instead.
        val drawn = frameNs?.let { if (it in (nowNs - TRUSTED_NS)..nowNs) it else nowNs }
        ghosts = ghosts.filterNot { g ->
            if (g.change > applied) return@filterNot false
            if (g.goneNs == 0L) g.goneNs = at
            (drawn != null && drawn >= g.goneNs) || nowNs - g.goneNs > maxWaitNs
        }
        return ghosts.isEmpty()
    }

    /** True when [area] lies under a cover that may still be in the frame. */
    fun hides(area: CoverArea): Boolean = ghosts.isNotEmpty() && CoverRules.hidden(area, areas)

    fun reset() {
        ghosts = emptyList()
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

/**
 * How far the page scrolled up or down between two frames, when that can be told for sure.
 *
 * CLIP's answers (woman or man) are kept by place on the screen. After a scroll every face is somewhere else,
 * so the answers were lost and every face waited for CLIP again, covered meanwhile; on a slow phone that took
 * seconds after each scroll (owner's phone, 2026-11-16). With the shift known, the answers move with the page.
 *
 * Each sampled row becomes [BLOCKS] brightness numbers; parts under Ruwano's covers are left out. Only rows
 * with detail are compared (an edge of a picture, a line of text): blank rows fit every shift. A shift scores
 * the share of those blocks that match the other frame; bars that do not scroll (a title bar) and covers only
 * lower the score of the right shift a little, where an average error was spoilt by them. The best shift is
 * used only when it matches most blocks, clearly more than no shift, and no other shift comes close.
 */
object ScrollShift {
    const val BLOCKS = 8

    /** Diagnostics only: why the last [estimate] gave no shift, with its scores. */
    @Volatile var lastWhy: String = ""
        private set

    /** Rows are taken every [ROW_STEP] pixels. */
    const val ROW_STEP = 2
    private const val MIN_BLOCKS = 120
    private const val MIN_OPEN = 0.5f

    /** Two blocks match when their brightness differs by at most this (out of 255). */
    private const val MATCH = 8f

    /** A row has detail when it differs from the next sampled row by this much over its blocks. */
    private const val DETAIL = 40f

    /** The best shift must match at least this share of blocks... */
    private const val MIN_SCORE = 0.5f

    /** ...this much more than no shift (bars that do not scroll, like a title bar, fit no shift too)... */
    private const val MIN_GAIN = 0.12f

    /** ...and every other shift (not next to it) must score this much less. */
    private const val MARGIN = 0.1f

    /** Shifts this close to the best (in sampled rows) are the same answer, not a second one. */
    private const val NEAR = 3

    /**
     * The shift in pixels (positive: the page moved up, as when scrolling down), or null when it cannot be
     * told for sure or there is none. [a] and [b] are [w] x [h] ARGB frames; [covers] are left out. Frames come
     * 8 times a second, so a page does not move more than [maxShift] between two; a feed whose posts look alike
     * would otherwise also fit a shift of one post, in either direction.
     */
    fun estimate(a: IntArray, b: IntArray, w: Int, h: Int, covers: List<CoverArea>, maxShift: Int = h / 4): Int? {
        if (w < BLOCKS || h < ROW_STEP * 40 || a.size != w * h || b.size != w * h) return null
        val sa = signature(a, w, h, covers)
        val sb = signature(b, w, h, covers)
        val rows = h / ROW_STEP
        val detailA = detailRows(sa, rows)
        val detailB = detailRows(sb, rows)
        val limit = (maxShift / ROW_STEP).coerceAtMost(rows / 2)
        if (limit < 1) return null
        // No rows with detail in both at the same place: "no shift" fits nothing.
        val still = score(sa, sb, rows, detailA, detailB, 0) ?: 0f
        val scores = FloatArray(2 * limit + 1) { -1f }
        var best = 0
        var bestScore = still
        for (d in -limit..limit) {
            if (d == 0) continue
            val v = score(sa, sb, rows, detailA, detailB, d) ?: continue
            scores[d + limit] = v
            if (v > bestScore) {
                bestScore = v
                best = d
            }
        }
        val why = "best=${best * ROW_STEP} score=%.2f still=%.2f detail=%d/%d".format(bestScore, still, detailA.count { it }, detailB.count { it })
        if (best == 0 || bestScore < MIN_SCORE || bestScore - still < MIN_GAIN) {
            lastWhy = "weak $why"
            return null
        }
        if (ambiguous(scores, limit, best, bestScore)) {
            lastWhy = "ambiguous $why"
            return null
        }
        lastWhy = ""
        return best * ROW_STEP
    }

    /**
     * Another shift, not next to the best, that scores about as well: rows that repeat (lines of text), so the
     * page could have moved by either. Not sure, so nothing moves.
     */
    private fun ambiguous(scores: FloatArray, limit: Int, best: Int, bestScore: Float): Boolean {
        for (d in -limit..limit) {
            if (kotlin.math.abs(d - best) <= NEAR || d == 0) continue
            if (scores[d + limit] > bestScore - MARGIN) return true
        }
        return false
    }

    /** Rows of [a] with detail: they differ from the next sampled row. */
    internal fun detailRows(a: FloatArray, rows: Int): BooleanArray = BooleanArray(rows) { y ->
        if (y + 1 >= rows) return@BooleanArray false
        var diff = 0f
        var n = 0
        for (k in 0 until BLOCKS) {
            val u = a[y * BLOCKS + k]
            val v = a[(y + 1) * BLOCKS + k]
            if (u < 0f || v < 0f) continue
            diff += kotlin.math.abs(u - v)
            n++
        }
        n >= BLOCKS / 2 && diff >= DETAIL
    }

    /**
     * Share of blocks that match when row y of [a] is laid on row y - [d] of [b]; only rows with detail in both
     * count, so a plain band of colour fits nothing, and an edge only where an edge lies in the other frame.
     * Null with too few to tell.
     */
    internal fun score(a: FloatArray, b: FloatArray, rows: Int, detailA: BooleanArray, detailB: BooleanArray, d: Int): Float? {
        var match = 0
        var n = 0
        val from = maxOf(0, d)
        val to = minOf(rows, rows + d)
        for (y in from until to) {
            if (!detailA[y] || !detailB[y - d]) continue
            val ia = y * BLOCKS
            val ib = (y - d) * BLOCKS
            for (k in 0 until BLOCKS) {
                val va = a[ia + k]
                val vb = b[ib + k]
                if (va < 0f || vb < 0f) continue
                if (kotlin.math.abs(va - vb) <= MATCH) match++
                n++
            }
        }
        return if (n < MIN_BLOCKS) null else match.toFloat() / n
    }

    /** [BLOCKS] mean brightnesses per sampled row; -1 for a block mostly under a cover. */
    internal fun signature(px: IntArray, w: Int, h: Int, covers: List<CoverArea>): FloatArray {
        val rows = h / ROW_STEP
        val out = FloatArray(rows * BLOCKS) { -1f }
        val blockW = w / BLOCKS
        val rects = covers.map {
            intArrayOf((it.left * w).toInt(), (it.top * h).toInt(), kotlin.math.ceil(it.right * w).toInt(), kotlin.math.ceil(it.bottom * h).toInt())
        }
        for (r in 0 until rows) {
            val y = r * ROW_STEP
            for (k in 0 until BLOCKS) {
                var sum = 0
                var n = 0
                var x = k * blockW
                val end = x + blockW
                while (x < end) {
                    if (rects.none { x >= it[0] && x < it[2] && y >= it[1] && y < it[3] }) {
                        val c = px[y * w + x]
                        sum += (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
                        n++
                    }
                    x += 2
                }
                if (n >= blockW / 2 * MIN_OPEN) out[r * BLOCKS + k] = sum.toFloat() / n
            }
        }
        return out
    }
}
