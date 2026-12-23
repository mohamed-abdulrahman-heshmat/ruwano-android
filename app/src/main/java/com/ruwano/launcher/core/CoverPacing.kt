package com.ruwano.launcher.core

/** What the cover loop does on one tick: look for people, go on with what was found, or do nothing. */
enum class CoverPass { Detect, Reuse, Rest }

/**
 * Keeps the cover loop from doing the same work twice. Looking for people is the costly part (the screen is
 * looked at in pieces, see [CoverTiles]), so a screen that did not change is looked at only until every piece
 * had its turn. After that the loop only goes on while an answer is still owed (a judge's or the explicit-picture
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

    /** The look [next] asked for was put off to a later tick: it is still to be done. */
    fun postponed() {
        if (looks > 0) looks--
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
 * Which looks on a changing screen are quick ones (the large faces, about 0.25 s on a slow phone) and which are full (small
 * faces and whole people too, 1-2 s). A screen that never stops gets a full one after [IN_A_ROW] quick ones.
 *
 * Covers that move or shrink ask for a quick look at what they hid ([revealed]). On a film they do so at nearly every step,
 * and the full look never came. So those only go on up to [SINCE_FULL] quick ones after the last full look; on a page that
 * scrolls they always go on, since the faces that come in matter more there than small ones.
 */
class QuickLooks {
    private var inARow = 0
    private var sinceFull = 0

    /** Whether the look that starts now is a quick one. [fresh]: the screen changed; [scrolling]: because the page moved. */
    fun next(fresh: Boolean, scrolling: Boolean): Boolean {
        val quick = fresh && inARow < IN_A_ROW && (scrolling || sinceFull < SINCE_FULL)
        if (quick) {
            inARow++
            if (!scrolling) sinceFull++
        } else {
            inARow = 0
            sinceFull = 0
        }
        return quick
    }

    /** A cover came down or moved: what it hid is looked at quickly, however many quick looks went before. */
    fun revealed() {
        inARow = 0
    }

    private companion object {
        const val IN_A_ROW = 4
        const val SINCE_FULL = 12
    }
}

/**
 * A move of the page that was not measured because the app's word on it may come late ([PageFollow.waiting]). A page that
 * then stands still gives no more frames, so the wait has to end by the clock: with the late word ([told]), or as a page
 * that changed and nobody knows how ([over]). Before, it never ended, and a page opened right after a scroll was taken
 * for the old one. Times in milliseconds since any fixed start.
 */
class AwaitedMove {
    private var since = NONE

    /** When the whole screen changed with it ([whole]): perhaps no scroll at all, but another page. */
    var changedAt = NONE
        private set

    /** When the first look that saw that page was taken in: covers from then on belong to it. */
    var takenAt = Long.MAX_VALUE
        private set

    /** The change took what stays of the app away too: another page, unless the app calls it a scroll after all. */
    var otherPage = false
        private set

    val on: Boolean get() = since != NONE
    val whole: Boolean get() = changedAt != NONE

    fun wait(whole: Boolean, now: Long, otherPage: Boolean = false) {
        if (!on) since = now
        if (!whole) return
        if (otherPage) this.otherPage = true
        changedAt = now
        takenAt = Long.MAX_VALUE
    }

    /** A look that began at [began] is taken in [now]: whether it saw the page after the change. */
    fun saw(began: Long, now: Long): Boolean {
        if (!whole || began < changedAt) return false
        if (takenAt == Long.MAX_VALUE) takenAt = now
        return true
    }

    /** The page was seen to scroll: it is the same one. */
    fun scrolled() {
        otherPage = false
    }

    fun over(now: Long): Boolean = on && now - since >= LATEST_MS

    fun end() {
        since = NONE
        changedAt = NONE
        takenAt = Long.MAX_VALUE
        otherPage = false
    }

    private companion object {
        const val NONE = Long.MIN_VALUE

        /** An app's report comes at most this late (see ScrollFeed). */
        const val LATEST_MS = 500L
    }
}

/**
 * Takes the newest frame of a screen that is being drawn all the time. Android's own acquireLatestImage takes the next one
 * for as long as there is a next one, and each is waited for until it is drawn. While a page scrolls at 60 frames a second a
 * newer one has come by then, every time: the cover loop stood still for 0.3-0.7 s until the page rested, and the women who
 * scrolled in were open (owner's phone, 2026-12-23).
 */
object NewestFrame {
    /** Frames that wait are gone through in less; a wait for one that is still being drawn takes longer. */
    private const val ENOUGH_MS = 8L

    /** [next] takes the next frame that waits (null: none does), [drop] gives one back, [now] is a clock in milliseconds. */
    fun <T : Any> take(next: () -> T?, drop: (T) -> Unit, now: () -> Long): T? {
        val began = now()
        var frame = next() ?: return null
        while (now() - began < ENOUGH_MS) {
            val newer = next() ?: return frame
            drop(frame)
            frame = newer
        }
        return frame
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
    fun newScreen(a: IntArray, b: IntArray, covers: List<CoverArea>, grid: Int = GRID): Boolean =
        changedShare(a, b, covers, grid) >= NEW_SCREEN

    /**
     * True when the page moved as a whole between [a] and [b] (a swipe, a new page, another app): at least
     * [MOVED] of the cells that no cover touches changed. A clock, a cursor or a video that fills a part of the
     * page does not count.
     */
    fun moved(a: IntArray, b: IntArray, covers: List<CoverArea>, grid: Int = GRID): Boolean = changedShare(a, b, covers, grid) >= MOVED

    /** The share of the cells that no cover touches that differ; 1 when the frames cannot be compared. */
    private fun changedShare(a: IntArray, b: IntArray, covers: List<CoverArea>, grid: Int): Float {
        if (a.size != b.size || a.size != grid * grid) return 1f
        var open = 0
        var changed = 0
        for (i in a.indices) {
            if (covered(i, covers, grid)) continue
            open++
            if (a[i] != b[i]) changed++
        }
        return if (open < MIN_OPEN_CELLS) 0f else changed.toFloat() / open
    }

    private const val NEW_SCREEN = 0.5f
    private const val MOVED = 0.3f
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

    /** The last changes that were drawn, and when: written by the main thread, read by the loop. */
    private val drawn = ArrayDeque<Pair<Int, Long>>()

    val pending: Boolean get() = ghosts.isNotEmpty()

    /** The covers on screen go from [before] to [after]. Returns the number to hand to [applied]. */
    fun changing(before: List<CoverArea>, after: List<CoverArea>): Int {
        val change = ++asked
        if (CoverRules.uncovers(before, after)) ghosts = (ghosts + before.map { Ghost(it, change) }).takeLast(CoverRules.MAX_AREAS * 2)
        return change
    }

    /** The cover windows now show what change number [change] asked for. */
    fun applied(change: Int, nowNs: Long) {
        synchronized(drawn) {
            drawn.addLast(change to nowNs)
            if (drawn.size > DRAWN) drawn.removeFirst()
        }
        doneNs = nowNs
        done = change
    }

    /** When the windows first showed change number [change] or a later one; 0 while they do not. */
    fun drawnAt(change: Int): Long = synchronized(drawn) { drawn.firstOrNull { it.first >= change }?.second ?: 0L }

    /**
     * Lets go of each cover that came down once the frames show the screen without it: the newest frame
     * ([frameNs], null when there is no new one) was drawn after that cover was gone, or its wait is over.
     * True when none is left. [atOnce]: all covers are drawn in one window ([LatelyCovered.atOnce]), so the time from a drawing to
     * the first frame that shows it is known, and that frame always comes.
     */
    fun settled(frameNs: Long?, nowNs: Long, atOnce: Boolean = false): Boolean {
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
            val sure = if (atOnce) SHOWN_AFTER_NS else 0L
            (drawn != null && drawn >= g.goneNs + sure) || nowNs - g.goneNs > if (atOnce) SURELY_SHOWN_NS else maxWaitNs
        }
        return ghosts.isEmpty()
    }

    /** True when [area] lies under a cover that may still be in the frame. */
    fun hides(area: CoverArea): Boolean = ghosts.isNotEmpty() && CoverRules.hidden(area, areas)

    fun reset() {
        ghosts = emptyList()
    }

    companion object {
        private const val MAX_WAIT_NS = 1_500_000_000L
        private const val DRAWN = 16

        /** One window: 20 ms after the drawing a frame shows it (see [LatelyCovered]); none after this long: the last one did. */
        const val SHOWN_AFTER_NS = 22_000_000L
        const val SURELY_SHOWN_NS = 150_000_000L
        private const val TRUSTED_NS = 10_000_000_000L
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
 * The answers (woman or man) are kept by place on the screen. After a scroll every face is somewhere else,
 * so the answers were lost and every face waited to be judged again, covered meanwhile; on a slow phone that took
 * seconds after each scroll (owner's phone, 2026-11-16). With the shift known, the answers and the covers move
 * with the page.
 *
 * Each row becomes [BLOCKS] brightness numbers; parts under Ruwano's covers are left out. Two ways of comparing
 * them are asked in turn:
 * - by edges ([ByEdges]): only blocks where the picture changes from one row to the next are compared. A page of
 *   white with a little text and a few pictures (a list of comments) fits every shift in its white blocks; when
 *   all blocks of a row counted, no shift scored clearly above standing still, and 4 of 5 scrolls with covers on
 *   the screen went unmeasured (frames of a real scroll, 2026-11-17).
 * - by rows ([ByRows]), when the edges cannot tell: all blocks of the rows with detail. Better on dense text.
 * Each uses its best shift only when it matches clearly more than no shift (bars that do not scroll, like a title
 * bar, fit no shift) and no other shift comes close (rows that repeat). A page that repeats exactly can still be
 * measured one repeat off; the answers moved with it are checked at their new places ([JudgeMemory.verify]).
 */
object ScrollShift {
    const val BLOCKS = 8

    /** Diagnostics only: why the last [estimate] gave no shift, with its scores. */
    @Volatile var lastWhy: String = ""
        private set

    /**
     * Share of the edges of the last two frames [estimate] compared that stayed where they were (0 when there were
     * too few to tell). Low: most of the page moved; high: a part changed (a video, an animation) and the rest
     * stayed.
     */
    @Volatile var lastStill: Float = 1f
        private set

    /**
     * The last two frames show one page that stood still: nearly every edge is where it was, though every pixel may differ
     * a little. An app draws its photos sharper once a scroll ends, and that changed every cell of the screen
     * ([FrameCells.newScreen] compares them to the bit): it was taken for another page, and the covers of a page that
     * stood still came down for up to a second (owner's phone, 2026-12-23).
     */
    val lastSamePage: Boolean get() = lastStill >= SAME_PAGE

    private const val SAME_PAGE = 0.9f

    /** The last two frames showed too little of the page to tell whether it moved; [lastStill] is then 0. */
    @Volatile var lastBlind: Boolean = false
        private set

    /** The row method takes every [ROW_STEP]th row. */
    const val ROW_STEP = 2
    private const val MIN_OPEN = 0.9f

    /** Pixels around a cover that are left out too: its overlay is a little larger than the area it covers. */
    private const val GROW = 6

    /**
     * The shift in pixels (positive: the page moved up, as when scrolling down), or null when it cannot be
     * told for sure or there is none. [a] and [b] are [w] x [h] ARGB frames; [covers] are left out. The frames
     * compared are 0.1-0.3 s apart while the screen moves, so a page does not move more than [maxShift] between
     * two; a feed whose posts look alike would otherwise also fit a shift of one post, in either direction. [going]: how far
     * the page went a moment ago, or 0. A swipe goes on the same way, so when a shift the other way fits about as well, it
     * is left out. Before, such a move was not known, and every cover came down (owner's phone, 2026-12-23).
     */
    @Suppress("LongParameterList") // two frames, their size, and what is known of them
    fun estimate(
        a: IntArray,
        b: IntArray,
        w: Int,
        h: Int,
        covers: List<CoverArea>,
        maxShift: Int = h / 3,
        going: Int = 0,
        coversB: List<CoverArea> = covers,
    ): Int? {
        if (w < BLOCKS || h < ROW_STEP * 40 || a.size != w * h || b.size != w * h) return null
        val sa = signatureAt(a, w, h, covers, 1)
        val sb = signatureAt(b, w, h, coversB, 1)
        val limit = maxShift.coerceAtMost(h / 2)
        if (limit < ROW_STEP) return null
        val byEdges = ByEdges.estimate(sa, sb, h, limit, going) { shifts -> SameCards.pick(shifts, a, b, w, h, sa, sb) }
        lastStill = ByEdges.still
        lastBlind = ByEdges.blind
        if (byEdges != null) {
            lastWhy = ""
            return byEdges
        }
        val rows = h / ROW_STEP
        val byRows = ByRows.estimate(everyOther(sa, rows), everyOther(sb, rows), rows, limit / ROW_STEP)?.times(ROW_STEP)
        lastWhy = if (byRows != null) "" else "edges(${ByEdges.why}) rows(${ByRows.why})"
        return byRows
    }

    /**
     * Whether what shows between the covers says that the page stood still. Asked when [estimate] could not tell: covers that
     * hide most of a page leave it too few edges, and a page of which hardly anything changed is taken for the app's own bars
     * ([StaticBands], so give the [covers] without them). Such a page was taken for one that moved, and every cover came down
     * for up to a second: 19 of 56 times in five recordings (owner's phone, 2026-12-23). The edges must lie in several places
     * of the middle of the screen: bars at the top and bottom, or one floating button, stay while the page moves.
     */
    fun stood(a: IntArray, b: IntArray, w: Int, h: Int, covers: List<CoverArea>): Boolean {
        if (w < BLOCKS || h < ROW_STEP * 40 || a.size != w * h || b.size != w * h) return false
        val sa = signatureAt(a, w, h, covers, ROW_STEP)
        val sb = signatureAt(b, w, h, covers, ROW_STEP)
        val rows = h / ROW_STEP
        val matched = IntArray(PLACES * BLOCKS)
        var n = 0
        for (i in (rows * MIDDLE_TOP).toInt() * BLOCKS until (rows * MIDDLE_BOTTOM).toInt() * BLOCKS) {
            val open = sa[i] >= 0f && sb[i] >= 0f && sa[i + BLOCKS] >= 0f && sb[i + BLOCKS] >= 0f
            if (!open || maxOf(kotlin.math.abs(sa[i] - sa[i + BLOCKS]), kotlin.math.abs(sb[i] - sb[i + BLOCKS])) < STOOD_EDGE) continue
            n++
            if (kotlin.math.abs(sa[i] - sb[i]) <= STOOD_MATCH && kotlin.math.abs(sa[i + BLOCKS] - sb[i + BLOCKS]) <= STOOD_MATCH) {
                matched[i / BLOCKS * PLACES / rows * BLOCKS + i % BLOCKS]++
            }
        }
        val heights = (0 until PLACES).count { p -> (0 until BLOCKS).any { matched[p * BLOCKS + it] > 0 } }
        return matched.sum() >= n * SAME_PAGE && heights >= STOOD_HEIGHTS && matched.count { it > 0 } >= STOOD_PLACES
    }

    private const val PLACES = 8
    private const val MIDDLE_TOP = 0.16f
    private const val MIDDLE_BOTTOM = 0.88f
    private const val STOOD_EDGE = 10f
    private const val STOOD_MATCH = 8f

    /** A floating button lies in four of them at most, and a header that stays in the middle of the page at one height. */
    private const val STOOD_PLACES = 5
    private const val STOOD_HEIGHTS = 2

    /** Every [ROW_STEP]th row of a one-row-per-pixel signature. */
    private fun everyOther(s: FloatArray, rows: Int): FloatArray = FloatArray(rows * BLOCKS) { i ->
        s[(i / BLOCKS) * ROW_STEP * BLOCKS + i % BLOCKS]
    }

    /**
     * Compares blocks where the picture changes (an edge), to the pixel. A block and the one [STEP] rows below it
     * must both match, so a lone edge lines up only at the right shift. Frames of a real scroll with covers: the
     * right shift matched 20-50% of the edge blocks, no shift 7-10%, any other shift 17% at most. Only the edge
     * blocks are visited, and the rows only when the edges cannot tell (on the owner's phone the search took up to
     * 0.2 s before).
     */
    internal object ByEdges {
        var why = ""
            private set

        /** The share of edges that match with no shift, on the last [estimate]. */
        var still = 0f
            private set

        /** Too few edges were open to say. */
        var blind = false
            private set
        private const val STEP = 2
        private const val EDGE = 10f
        private const val MATCH = 8f
        private const val MIN_BLOCKS = 60
        private const val MIN_SCORE = 0.18f
        private const val MIN_GAIN = 0.1f

        /** ...and at least this many times what no shift matches. */
        private const val MIN_RATIO = 2f
        private const val MARGIN = 0.12f

        /** Shifts this close to the best (in pixels) are the same answer, not a second one. */
        private const val NEAR = 6

        /** [pick]: asked which of several shifts that fit about as well is the right one; null when it cannot tell. */
        fun estimate(sa: FloatArray, sb: FloatArray, rows: Int, limit: Int, going: Int = 0, pick: (List<Int>) -> Int? = { null }): Int? {
            val ea = edges(sa, rows)
            val eb = edges(sb, rows)
            // The edge blocks of each frame, by the row's parity: a shift visits only the rows it compares.
            val listA = Array(STEP) { p -> ea.indices.filter { ea[it] && (it / BLOCKS) % STEP == p }.toIntArray() }
            val listB = Array(STEP) { p -> eb.indices.filter { eb[it] && (it / BLOCKS) % STEP == p }.toIntArray() }
            val inPlace = score(sa, sb, ea, listA, listB, rows, 0)
            blind = inPlace == null
            still = inPlace ?: 0f
            val found = Found(limit, still)
            // Every pixel: an edge lines up at one shift only, so every other shift would miss half of them.
            for (d in -limit..limit) if (d != 0) score(sa, sb, ea, listA, listB, rows, d)?.let { found.saw(d, it) }
            // Cards that look alike: what is in them says which one it is, also when the edges fit another card a little better, or
            // when the finger has turned back and the way it went before says otherwise.
            if (!found.weak) pick(peaks(found.scores, limit, found.score))?.let { return it }
            if (going != 0 && found.unclear) found.only(if (going > 0) 1..limit else -limit..-1)
            why = "best=${found.best} score=%.2f still=%.2f edges=%d/%d".format(found.score, still, listA.sumOf { it.size }, listB.sumOf { it.size })
            if (!found.weak && !found.unclear) return found.best
            why = (if (found.weak) "weak " else "ambiguous ") + why
            return null
        }

        /** How well each shift up to [limit] fits, and the best of them; [still]: how well no shift does. */
        private class Found(private val limit: Int, private val still: Float) {
            /** By the shift plus [limit]; -1: not known, or left out. */
            val scores = FloatArray(2 * limit + 1) { -1f }
            var best = 0
                private set
            var score = still
                private set

            /** The best fits too badly, or hardly better than no shift. */
            val weak: Boolean get() = best == 0 || score < MIN_SCORE || score - still < MIN_GAIN || score < still * MIN_RATIO

            /** Another shift fits about as well. */
            val unclear: Boolean get() = ambiguous(scores, limit, best, score, NEAR, MARGIN)

            fun saw(shift: Int, fits: Float) {
                scores[shift + limit] = fits
                if (fits > score) {
                    score = fits
                    best = shift
                }
            }

            /** Leaves out all shifts but those in [way]. */
            fun only(way: IntRange) {
                for (d in -limit..limit) if (d !in way) scores[d + limit] = -1f
                best = way.maxBy { scores[it + limit] }
                score = scores[best + limit]
            }
        }

        /** The shifts that score at least [PEAK] of the best, the best first; of those next to each other the better one. */
        private fun peaks(scores: FloatArray, limit: Int, bestScore: Float): List<Int> {
            val out = ArrayList<Int>()
            for (i in scores.indices.filter { scores[it] > bestScore * PEAK && it != limit }.sortedByDescending { scores[it] }) {
                if (out.none { kotlin.math.abs(it - (i - limit)) <= NEAR }) out.add(i - limit)
                if (out.size == MAX_PEAKS) break
            }
            return out
        }

        private const val PEAK = 0.45f
        private const val MAX_PEAKS = 6

        private fun edges(s: FloatArray, rows: Int) = BooleanArray(rows * BLOCKS) { i ->
            if (i / BLOCKS + STEP >= rows) return@BooleanArray false
            val u = s[i]
            val v = s[i + STEP * BLOCKS]
            u >= 0f && v >= 0f && kotlin.math.abs(u - v) >= EDGE
        }

        /**
         * Share of the edge blocks (of either frame) that match when a's row y lies on b's row y - [d], for every
         * [STEP]th row y of a from max(0, [d]). Only the edges are visited ([listA], [listB]): most of a page is not.
         */
        private fun score(a: FloatArray, b: FloatArray, ea: BooleanArray, listA: Array<IntArray>, listB: Array<IntArray>, rows: Int, d: Int): Float? {
            val from = maxOf(0, d)
            // a's rows from, from + STEP, ...; b's rows d below them.
            val parityA = from % STEP
            val parityB = Math.floorMod(from - d, STEP)
            val to = minOf(rows - STEP, rows - STEP + d)
            val below = STEP * BLOCKS
            var match = 0
            var n = 0
            // a's edges, then b's edges whose block in a is not an edge (those were counted already).
            for (pass in 0..1) {
                val list = if (pass == 0) listA[parityA] else listB[parityB]
                for (i in list) {
                    // The row in a: b's row y - d lies on a's row y.
                    val y = i / BLOCKS + if (pass == 0) 0 else d
                    if (y < from || y >= to || (y - from) % STEP != 0) continue
                    val ia = if (pass == 0) i else i + d * BLOCKS
                    if (pass == 1 && ea[ia]) continue
                    when (pairOf(a, b, ia, ia - d * BLOCKS, below)) {
                        MATCHED -> {
                            match++
                            n++
                        }
                        DIFFERENT -> n++
                    }
                }
            }
            return if (n < MIN_BLOCKS) null else match.toFloat() / n
        }

        /** Block [ia] of a and its block [below] further down, against block [ib] of b and its own. */
        private fun pairOf(a: FloatArray, b: FloatArray, ia: Int, ib: Int, below: Int): Int {
            val va = a[ia]
            val vb = b[ib]
            val va2 = a[ia + below]
            val vb2 = b[ib + below]
            return when {
                va < 0f || vb < 0f || va2 < 0f || vb2 < 0f -> HIDDEN
                kotlin.math.abs(va - vb) <= MATCH && kotlin.math.abs(va2 - vb2) <= MATCH -> MATCHED
                else -> DIFFERENT
            }
        }

        private const val HIDDEN = 0
        private const val MATCHED = 1
        private const val DIFFERENT = 2
    }

    /**
     * Cards that look alike (a feed, a grid of photos) fit as well one card further. Their edges are the same; what is in
     * them is not: the pixels of the photos and names that show tell which of a few shifts is the right one. Before, such a
     * move was not known, the covers looked for their surroundings for up to 0.3 s, and then all came down in the middle of the
     * swipe (owner's phone, 2026-12-23).
     */
    internal object SameCards {
        /** Every [STEP]th pixel of every [STEP]th row, where the picture is not plain. */
        private const val STEP = 3
        private const val PLAIN = 12
        private const val SAME = 30
        private const val MIN_PIXELS = 150
        private const val MIN_SHARE = 0.55f
        private const val MIN_LEAD = 0.12f

        @Suppress("LongParameterList") // Two frames, each with its size and its blocks.
        fun pick(shifts: List<Int>, a: IntArray, b: IntArray, w: Int, h: Int, sa: FloatArray, sb: FloatArray): Int? {
            val rated = shifts.map { it to share(it, a, b, w, h, sa, sb) }.sortedByDescending { it.second }
            val best = rated.firstOrNull() ?: return null
            val next = rated.getOrNull(1)?.second ?: 0f
            if (best.second < MIN_SHARE || best.second - next < MIN_LEAD) return null
            // The edges can fit as well one pixel beside it; the pixels then say which.
            return listOf(best.first, best.first - 1, best.first + 1).maxBy { if (it == best.first) best.second else share(it, a, b, w, h, sa, sb) }
        }

        /** Share of the open pixels of [a] with detail that [b] shows again [d] rows further up; -1 with too few to say. */
        @Suppress("LongParameterList") // As above.
        private fun share(d: Int, a: IntArray, b: IntArray, w: Int, h: Int, sa: FloatArray, sb: FloatArray): Float {
            var n = 0
            var same = 0
            for (y in maxOf(1, d) until minOf(h - 1, h + d) step STEP) {
                for (x in 1 until w - 1 step STEP) {
                    val block = x * BLOCKS / w
                    if (sa[y * BLOCKS + block] < 0f || sb[(y - d) * BLOCKS + block] < 0f) continue
                    val p = a[y * w + x]
                    if (far(p, a[y * w + x - 1]) < PLAIN && far(p, a[(y - 1) * w + x]) < PLAIN) continue
                    n++
                    if (far(p, b[(y - d) * w + x]) <= SAME) same++
                }
            }
            return if (n < MIN_PIXELS) -1f else same.toFloat() / n
        }

        /** The largest difference of one of the colors. */
        private fun far(p: Int, q: Int): Int = maxOf(
            kotlin.math.abs(((p shr 16) and 0xFF) - ((q shr 16) and 0xFF)),
            kotlin.math.abs(((p shr 8) and 0xFF) - ((q shr 8) and 0xFF)),
            kotlin.math.abs((p and 0xFF) - (q and 0xFF)),
        )
    }

    /** Compares all blocks of the rows with detail, every [ROW_STEP] rows (the way used before 0.6.8). */
    internal object ByRows {
        var why = ""
            private set
        private const val MIN_BLOCKS = 120

        /** Two blocks match when their brightness differs by at most this (out of 255). */
        private const val MATCH = 8f

        /** A row has detail when it differs from the next sampled row by this much over its blocks. */
        private const val DETAIL = 40f
        private const val MIN_SCORE = 0.5f
        private const val MIN_GAIN = 0.12f
        private const val MARGIN = 0.1f
        private const val NEAR = 3

        fun estimate(sa: FloatArray, sb: FloatArray, rows: Int, limit: Int): Int? {
            val detailA = detailRows(sa, rows)
            val detailB = detailRows(sb, rows)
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
            why = "best=${best * ROW_STEP} score=%.2f still=%.2f".format(bestScore, still)
            if (best == 0 || bestScore < MIN_SCORE || bestScore - still < MIN_GAIN) {
                why = "weak $why"
                return null
            }
            if (ambiguous(scores, limit, best, bestScore, NEAR, MARGIN)) {
                why = "ambiguous $why"
                return null
            }
            return best
        }

        /** Rows of [a] with detail: they differ from the next sampled row. */
        private fun detailRows(a: FloatArray, rows: Int): BooleanArray = BooleanArray(rows) { y ->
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

        /** Share of blocks that match when row y of [a] is laid on row y - [d] of [b]; rows with detail in both only. */
        private fun score(a: FloatArray, b: FloatArray, rows: Int, detailA: BooleanArray, detailB: BooleanArray, d: Int): Float? {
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
    }

    /**
     * Another shift, not next to the best, that scores about as well: rows that repeat (lines of text), so the
     * page could have moved by either. Not sure, so nothing moves.
     */
    private fun ambiguous(scores: FloatArray, limit: Int, best: Int, bestScore: Float, near: Int, margin: Float): Boolean {
        for (d in -limit..limit) {
            if (kotlin.math.abs(d - best) <= near || d == 0) continue
            if (scores[d + limit] > bestScore - margin) return true
        }
        return false
    }

    /** [BLOCKS] mean brightnesses per row taken (every [rowStep] pixels); -1 for a block mostly under a cover. */
    internal fun signatureAt(px: IntArray, w: Int, h: Int, covers: List<CoverArea>, rowStep: Int): FloatArray {
        val rows = h / rowStep
        val out = FloatArray(rows * BLOCKS) { -1f }
        val blockW = w / BLOCKS
        val rects = covers.map {
            intArrayOf(
                (it.left * w).toInt() - GROW,
                (it.top * h).toInt() - GROW,
                kotlin.math.ceil(it.right * w).toInt() + GROW,
                kotlin.math.ceil(it.bottom * h).toInt() + GROW,
            )
        }
        for (r in 0 until rows) {
            val y = r * rowStep
            // Only the covers across this row are asked about its pixels.
            val across = rects.filter { y >= it[1] && y < it[3] }
            for (k in 0 until BLOCKS) {
                var sum = 0
                var n = 0
                var x = k * blockW
                val end = x + blockW
                while (x < end) {
                    if (across.none { x >= it[0] && x < it[2] }) {
                        val c = px[y * w + x]
                        sum += (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000
                        n++
                    }
                    x += 2
                }
                if (n > 0 && n >= blockW / 2 * MIN_OPEN) out[r * BLOCKS + k] = sum.toFloat() / n
            }
        }
        return out
    }
}
