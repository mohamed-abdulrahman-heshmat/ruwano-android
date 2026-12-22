package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * How far a list moved, for apps whose scroll reports say where the list is and not how far it went.
 *
 * Android's own lists give the distance. Flutter apps (DPC for one) and web pages give only the place, and "not set"
 * for the distance, which Android writes as -1: it was taken for a move of one pixel, so a swipe of 500 pixels counted
 * as 3, the covers stayed behind and the faces that moved out from under them showed for 2-4 s (owner's phone,
 * 2026-12-22). The distance is then the difference with the place in the report before.
 *
 * Pure, so it is unit-tested. One thread only.
 */
class ScrollPlaces {
    /** One scroll report. [named]: it names the kind of view it is from; Flutter's do not. */
    class Report(val app: String, val named: Boolean, val delta: Int, val place: Int, val furthest: Int, val items: Int)

    private var last: Report? = null
    private var lastAcross: Pair<String, Int>? = null

    /** The report [moved] was asked about last is of a move that nobody can tell: the first place of a list ([LostMove]). */
    var lost = false
        private set

    /**
     * The move of [r] in screen pixels (up positive), or 0 when it cannot be told or there is none. [density]: pixels
     * in one of the units Flutter counts in. [longest]: a jump of more than this is another list, not a move.
     */
    fun moved(r: Report, density: Float, longest: Int): Int {
        lost = false
        if (r.delta != NOT_SET) {
            // Kept too: the -1 of a later report can be a true distance, told from "not set" by the place before it.
            if (r.place != NOT_SET) last = r
            return r.delta
        }
        if (r.place == NOT_SET) return 0
        val before = last?.takeIf { sameList(it, r) }
        last = r
        // A list that never says where it is (always 0) and moved back by one pixel: the -1 is the distance.
        if (r.named && r.place == 0 && (before == null || before.place == 0)) return r.delta
        if (before == null) {
            lost = true
            return 0
        }
        val scale = if (r.named) 1f else density
        // Between rounded places, not a rounded difference: the rounding then never adds up over a long scroll.
        val by = (r.place * scale).roundToInt() - (before.place * scale).roundToInt()
        return if (abs(by) > longest) 0 else by
    }

    /**
     * Whether a report of [app] is about a move to the side: [delta] is its distance, [place] where it is now. One pixel to
     * the left looks like "not set" and is let go.
     */
    fun across(app: String, delta: Int, place: Int): Boolean {
        val before = lastAcross
        if (place != NOT_SET) lastAcross = app to place
        if (delta != 0 && delta != NOT_SET) return true
        if (place == NOT_SET) return false
        return if (before?.first == app) before.second != place else place != 0
    }

    fun reset() {
        last = null
        lastAcross = null
    }

    /** A list that loads more gets longer or gets more items; one where both differ is another list of the app. */
    private fun sameList(a: Report, b: Report): Boolean =
        a.app == b.app && a.named == b.named && (a.furthest == b.furthest || a.items == b.items)

    private companion object {
        const val NOT_SET = -1
    }
}
