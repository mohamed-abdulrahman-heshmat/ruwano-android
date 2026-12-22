package com.ruwano.launcher.core

import kotlin.math.abs

/**
 * Which window each cover keeps. The windows were given out by the covers' order: a new face at the front of the list moved
 * every window on to the next cover, and the last cover waited for a window of its own, so faces that were covered showed
 * for about 0.2 s each time a new one was found (owner's phone, 2026-12-22). Pure, so it is unit-tested.
 */
object CoverSlots {
    /** For each of [covers] the index of the window in [windows] (where each is now) nearest to it, each used once; -1: a new one. */
    fun match(windows: List<CoverArea?>, covers: List<CoverArea>): IntArray {
        val slots = IntArray(covers.size) { NEW }
        val taken = BooleanArray(windows.size)
        val pairs = covers.indices.flatMap { c -> windows.indices.map { w -> Triple(c, w, far(windows[w], covers[c])) } }
        for ((c, w, _) in pairs.sortedBy { it.third }) {
            if (slots[c] != NEW || taken[w]) continue
            slots[c] = w
            taken[w] = true
        }
        return slots
    }

    private fun far(a: CoverArea?, b: CoverArea): Float =
        if (a == null) Float.MAX_VALUE else abs(a.left + a.right - b.left - b.right) + abs(a.top + a.bottom - b.top - b.bottom)

    const val NEW = -1
}
