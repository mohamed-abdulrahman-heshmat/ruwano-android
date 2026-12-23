package com.ruwano.launcher.core

/**
 * Where covers are, and where they were so lately that a frame can still show them there. Two frames are compared
 * outside all of these, or a cover that moved would count as the page changing.
 *
 * A place is let go once both frames were on the screen after the covers had left it. Before, the last three sets of
 * places stayed until new covers were drawn: after a scroll they hid most of a still page, the next scroll was not seen
 * through them, and the covers stood still while the faces went by (owner's phone, 2026-12-22).
 *
 * Covers that are drawn in one window all change in one frame ([atOnce]): a frame then shows one set of covers, and which
 * one is known from the time ([inFrame]). With a window for each cover, any of the last places can be in it.
 *
 * Pure, so it is unit-tested. One thread only; the times are those of [CoverGhosts].
 */
class LatelyCovered {
    /** [leaves]: the number of the change that took these covers away, 0 while they are up. The times are 0 until known. */
    private class Shown(val covers: List<CoverArea>, val comes: Int, var leaves: Int = 0, var upNs: Long = 0L, var goneNs: Long = 0L)

    private val sets = ArrayDeque<Shown>()

    /** All covers are drawn in one window, so they come, move and go in one frame. */
    var atOnce = false
        private set

    /** [covers] replace the ones before them, with change number [change] ([CoverGhosts.changing]). */
    fun show(covers: List<CoverArea>, change: Int, atOnce: Boolean = false) {
        this.atOnce = atOnce
        sets.lastOrNull()?.leaves = change
        sets.addLast(Shown(covers, change))
        if (sets.size > KEEP) sets.removeFirst()
    }

    /**
     * All places to leave out for two frames, the older of which was on the screen at [frameNs] and the newer one at [newerNs];
     * [ghosts] knows what was drawn.
     */
    fun places(frameNs: Long, ghosts: CoverGhosts, newerNs: Long = frameNs): List<CoverArea> =
        if (atOnce) (inFrame(frameNs, ghosts) + inFrame(newerNs, ghosts)).distinct() else shownAt(frameNs, ghosts, SETTLE_NS)

    /**
     * The covers that the frame that was on the screen at [frameNs] shows. Mostly one set; two when a change was drawn so
     * shortly before the frame that it can show either.
     */
    fun inFrame(frameNs: Long, ghosts: CoverGhosts): List<CoverArea> {
        if (!atOnce) return shownAt(frameNs, ghosts, SETTLE_NS)
        return shownAt(frameNs, ghosts, LATEST_NS, SOONEST_NS)
    }

    /**
     * The covers that the newest frame there is shows; it was on the screen at [frameNs], and now it is [nowNs]. A page that
     * stands still gives no frame after the one that showed the last change. That one can lie in the short time in which nobody
     * can tell what a frame shows, and all faces of the page then counted as covered by covers that were gone: they stayed open
     * for 2-3 s, to the next move of the page (owner's phone, 2026-12-23). Had the frame not shown the change, another one
     * would have come.
     */
    fun inNewest(frameNs: Long, nowNs: Long, ghosts: CoverGhosts): List<CoverArea> {
        if (!atOnce) return shownAt(frameNs, ghosts, SETTLE_NS)
        learnGone(ghosts)
        val last = sets.lastOrNull { it.upNs != 0L && frameNs >= it.upNs + SOONEST_NS } ?: return inFrame(frameNs, ghosts)
        val shown = frameNs >= last.upNs + CoverGhosts.SHOWN_AFTER_NS || nowNs > last.upNs + CoverGhosts.SURELY_SHOWN_NS
        return if (shown) last.covers else inFrame(frameNs, ghosts)
    }

    /**
     * All places where the frame that was on the screen at [frameNs] may show a cover, on a slow phone too. The edges of a
     * photo are looked for on it, and a cover that was not known to be there hid the gap to the next card: the photo took in
     * the name and the button between them (owner's phone, 2026-12-23).
     */
    fun mayShow(frameNs: Long, ghosts: CoverGhosts): List<CoverArea> =
        if (atOnce) inFrame(frameNs, ghosts) else shownAt(frameNs, ghosts, SLOW_NS)

    /**
     * Whether a picture of the screen as it is at [nowNs] shows the covers where they are, on a slow phone too. A check of the
     * covers on an earlier one took their old places for a photo that stuck out, and moved them off it (owner's phone, 2026-12-23).
     */
    fun arrived(nowNs: Long, ghosts: CoverGhosts): Boolean {
        learnGone(ghosts)
        return sets.all { it.leaves == 0 || it.goneNs != 0L && nowNs > it.goneNs + if (atOnce) LATEST_NS else SLOW_NS }
    }

    private fun learnGone(ghosts: CoverGhosts) {
        for (s in sets) {
            if (s.upNs == 0L) s.upNs = ghosts.drawnAt(s.comes)
            if (s.leaves != 0 && s.goneNs == 0L) s.goneNs = ghosts.drawnAt(s.leaves)
        }
    }

    /**
     * The covers in a frame when a change is on the screen at most [settle] after it was drawn and at least [soonest] after;
     * [soonest] null: covers that are not known to be drawn yet count too.
     */
    private fun shownAt(frameNs: Long, ghosts: CoverGhosts, settle: Long, soonest: Long? = null): List<CoverArea> {
        learnGone(ghosts)
        sets.removeAll { it.goneNs != 0L && frameNs > it.goneNs + SLOW_NS }
        return sets.filter {
            (it.goneNs == 0L || frameNs <= it.goneNs + settle) && (soonest == null || it.upNs != 0L && frameNs >= it.upNs + soonest)
        }.flatMap { it.covers }
    }

    fun clear() = sets.clear()

    private companion object {
        /** More than this many sets in the time it takes to draw one: the oldest are long gone. */
        const val KEEP = 6

        /** From the moment a window is told to move until the screen shows it: a few frames, on a slow phone. */
        const val SETTLE_NS = 100_000_000L
        const val SLOW_NS = 250_000_000L

        /**
         * With all covers in one window: a change drawn 20 ms before a frame or later was not in it on the owner's phone, one
         * drawn 20 ms or longer before was, in 83 frames of 84 (2026-12-23). A little room on either side.
         */
        const val SOONEST_NS = 13_000_000L
        const val LATEST_NS = 40_000_000L
    }
}
