package com.ruwano.launcher.core

/**
 * Where covers are, and where they were so lately that a frame can still show them there. Two frames are compared
 * outside all of these, or a cover that moved would count as the page changing.
 *
 * A place is let go once both frames were on the screen after the covers had left it. Before, the last three sets of
 * places stayed until new covers were drawn: after a scroll they hid most of a still page, the next scroll was not seen
 * through them, and the covers stood still while the faces went by (owner's phone, 2026-12-22).
 *
 * Pure, so it is unit-tested. One thread only; the times are those of [CoverGhosts].
 */
class LatelyCovered {
    /** [leaves]: the number of the change that took these covers away, 0 while they are up. */
    private class Shown(val covers: List<CoverArea>, var leaves: Int = 0, var goneNs: Long = 0L)

    private val sets = ArrayDeque<Shown>()

    /** [covers] replace the ones before them, with change number [change] ([CoverGhosts.changing]). */
    fun show(covers: List<CoverArea>, change: Int) {
        sets.lastOrNull()?.leaves = change
        sets.addLast(Shown(covers))
        if (sets.size > KEEP) sets.removeFirst()
    }

    /** All places to leave out for two frames, the older of which was on the screen at [frameNs]; [ghosts] knows what was drawn. */
    fun places(frameNs: Long, ghosts: CoverGhosts): List<CoverArea> = shownAt(frameNs, ghosts, SETTLE_NS)

    /**
     * All places where the frame that was on the screen at [frameNs] may show a cover, on a slow phone too. The edges of a
     * photo are looked for on it, and a cover that was not known to be there hid the gap to the next card: the photo took in
     * the name and the button between them (owner's phone, 2026-12-23).
     */
    fun mayShow(frameNs: Long, ghosts: CoverGhosts): List<CoverArea> = shownAt(frameNs, ghosts, SLOW_NS)

    /**
     * Whether a picture of the screen as it is at [nowNs] shows the covers where they are, on a slow phone too. A check of the
     * covers on an earlier one took their old places for a photo that stuck out, and moved them off it (owner's phone, 2026-12-23).
     */
    fun arrived(nowNs: Long, ghosts: CoverGhosts): Boolean {
        learnGone(ghosts)
        return sets.all { it.leaves == 0 || it.goneNs != 0L && nowNs > it.goneNs + SLOW_NS }
    }

    private fun learnGone(ghosts: CoverGhosts) {
        for (s in sets) if (s.leaves != 0 && s.goneNs == 0L) s.goneNs = ghosts.drawnAt(s.leaves)
    }

    private fun shownAt(frameNs: Long, ghosts: CoverGhosts, settle: Long): List<CoverArea> {
        learnGone(ghosts)
        sets.removeAll { it.goneNs != 0L && frameNs > it.goneNs + SLOW_NS }
        return sets.filter { it.goneNs == 0L || frameNs <= it.goneNs + settle }.flatMap { it.covers }
    }

    fun clear() = sets.clear()

    private companion object {
        /** More than this many sets in the time it takes to draw one: the oldest are long gone. */
        const val KEEP = 6

        /** From the moment a window is told to move until the screen shows it: a few frames, on a slow phone. */
        const val SETTLE_NS = 100_000_000L
        const val SLOW_NS = 250_000_000L
    }
}
