package com.ruwano.launcher.data.screen

import com.ruwano.launcher.core.CoverArea
import com.ruwano.launcher.core.CoverKind

/**
 * While the page moves and nobody knows by how much, a cover that stayed put would let its picture slide out from
 * under it, and one that followed late would trail it. Each cover becomes a column over the whole page instead, its
 * own width: the covers do not move, and any picture that passes through their columns stays hidden. A strip at the
 * right is left open so the move still shows on the screen. It lasts [HOLD_MS] after the page last moved.
 */
internal class ScrollVeil {
    private var from = 0L
    private var base: List<CoverArea> = emptyList()

    /** The page moved under [shown] covers at [now] (a clock in ms). */
    fun moved(shown: List<CoverArea>, now: Long) {
        if (shown.isEmpty()) return
        if (from == 0L) base = shown
        from = now
    }

    /** Whether the veil is up at [now]; once it is over it is cleared. */
    fun active(now: Long): Boolean {
        if (from == 0L) return false
        if (now - from < HOLD_MS) return true
        from = 0L
        base = emptyList()
        return false
    }

    /** Puts the columns up through [put] while the veil lasts (only when they differ from [shown], or [changed]); true then. */
    fun cover(now: Long, changed: Boolean, shown: List<CoverArea>, put: (List<CoverArea>) -> Unit): Boolean {
        if (!active(now)) return false
        val columns = areas()
        if (changed || columns != shown) put(columns)
        return true
    }

    /** The columns, one for each cover that was up when the page began to move. */
    fun areas(): List<CoverArea> = base.map { CoverArea(it.left, TOP, minOf(it.right, RIGHT), BOTTOM, 1f, CoverKind.Person) }
        .filter { it.right > it.left }
        .distinct()

    fun clear() {
        from = 0L
        base = emptyList()
    }

    private companion object {
        const val HOLD_MS = 450L

        /** The page between the status bar and the navigation bar, less a strip at the right. */
        const val TOP = 0.04f
        const val BOTTOM = 0.93f
        const val RIGHT = 0.92f
    }
}
