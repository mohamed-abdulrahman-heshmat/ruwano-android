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
    fun places(frameNs: Long, ghosts: CoverGhosts): List<CoverArea> {
        sets.removeAll { s ->
            if (s.leaves != 0 && s.goneNs == 0L) s.goneNs = ghosts.drawnAt(s.leaves)
            s.goneNs != 0L && frameNs > s.goneNs + SETTLE_NS
        }
        return sets.flatMap { it.covers }
    }

    fun clear() = sets.clear()

    private companion object {
        /** More than this many sets in the time it takes to draw one: the oldest are long gone. */
        const val KEEP = 6

        /** From the moment a window is told to move until the screen shows it: a few frames, on a slow phone. */
        const val SETTLE_NS = 100_000_000L
    }
}
