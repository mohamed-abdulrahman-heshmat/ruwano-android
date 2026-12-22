package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The bars of an app that lie over its page: a title and a search field above, tabs and the phone's own buttons below.
 * A photo that scrolls goes under them; its cover, a window over everything, stayed on top of them and hid the search
 * field and the tabs (owner's phone, 2026-12-22). Learnt while the page scrolls: the rows at the top and at the bottom
 * that did not change in any of its moves. A cover is cut there, and only what is drawn: the cover
 * itself goes on under the bar and comes back with its photo. A face that a look finds in a bar keeps its whole cover. Pure, so it is unit-tested.
 */
class PageBars {
    /**
     * What each row of the screen did in the moves that showed it: how far the page went while it stayed (shares of the
     * height), how often it stayed and how often it changed. A row under a cover says nothing in that move, and what it said
     * before counts: a cover that a scroll left on the search field kept the field from being learnt, and so stayed there
     * (owner's phone, 2026-12-22).
     */
    private var far = FloatArray(0)
    private var stays = IntArray(0)
    private var changes = IntArray(0)

    /** Goes up by one with each move that a row stayed in, to [SURE] at most, and down by two with each that changed it. */
    private var score = IntArray(0)
    private var moves = 0
    private var went = 0f

    /** The page, between the bars, as shares of the screen's height. The whole screen until the bars are known. */
    var top = 0f
        private set
    var bottom = 1f
        private set

    fun reset() {
        far = FloatArray(0)
        moves = 0
        went = 0f
        top = 0f
        bottom = 1f
    }

    /**
     * The page moved by [dy] pixels between the frames [a] and [b] (ARGB, [w] x [h]). A row that holds a cover
     * ([covered]) tells nothing: taken for a bar, it would leave the face under it open. The first
     * [skipTop] rows are the status bar, whose clock and signs change by themselves.
     */
    fun moved(a: IntArray, b: IntArray, w: Int, h: Int, covered: List<CoverArea>, dy: Int, skipTop: Int) {
        if (dy == 0 || a.size != w * h || b.size != w * h || w < 1 || h < 8) return
        val open = openRows(h, covered)
        val from = skipTop.coerceIn(0, h - 1)
        val stayed = BooleanArray(h) { it >= from && open[it] && same(a, b, w, it) }
        // Nothing changed at all: this pair says nothing about the page.
        if ((from until h).none { open[it] && !stayed[it] }) return
        if (far.size != h) {
            far = FloatArray(h)
            stays = IntArray(h)
            changes = IntArray(h)
            score = IntArray(h)
        }
        val share = abs(dy).toFloat() / h
        for (y in from until h) if (stayed[y]) far[y] += share
        for (y in from until h) {
            if (stayed[y]) {
                stays[y]++
                score[y] = min(score[y] + 1, SURE)
            } else if (open[y]) {
                changes[y]++
                score[y] = max(score[y] - 2, 0)
            }
        }
        moves++
        went += share
        if (moves >= MIN_MOVES && went >= MIN_FAR) measure(h, from)
    }

    /**
     * Whether the bars learnt so far are in both frames [a] and [b]: most of the screen changed between them, by a fast swipe
     * or because another page opened. Forgotten at every fast swipe, the bars were covered again until the page had gone on
     * for a while (owner's phone, 2026-12-23).
     */
    fun inBoth(a: IntArray, b: IntArray, w: Int, h: Int, covered: List<CoverArea>, skipTop: Int): Boolean {
        if (far.size != h || a.size != w * h || b.size != w * h) return false
        val open = openRows(h, covered)
        val from = skipTop.coerceIn(0, h)
        // Each on its own: high tabs that stay do not make up for a title that is gone. One under a cover says nothing.
        val both = listOf(from until (top * h).roundToInt(), (bottom * h).roundToInt() until h).map { bar -> bar.filter { open[it] } }
            .filter { it.size >= MIN_SEEN * h }
        return both.isNotEmpty() && both.all { bar -> bar.count { same(a, b, w, it) } >= IN_BOTH * bar.size }
    }

    /**
     * [a] with an edge of its photo that lies at a bar marked as not seen ([PhotoBounds.UNDER]): the photo goes on under the
     * bar. The bar's plain colour was taken for the page, and the check after the next scroll then moved the cover to the part
     * that came out, off the face, instead of making it longer.
     */
    fun seen(a: CoverArea): CoverArea {
        val p = a.photo ?: return a
        if (p.bottom <= top || p.top >= bottom) return a
        val above = if (top > 0f && p.top <= top + AT_BAR) PhotoBounds.UNDER else p.above
        val below = if (bottom < 1f && p.bottom >= bottom - AT_BAR) PhotoBounds.UNDER else p.below
        return if (above == p.above && below == p.below) a else a.copy(photo = p.copy(above = above, below = below))
    }

    /** The rows of a frame [h] high that hold none of [covered]. */
    private fun openRows(h: Int, covered: List<CoverArea>): BooleanArray {
        val open = BooleanArray(h) { true }
        for (c in covered) for (y in max(0, (c.top * h).toInt())..min(h - 1, (c.bottom * h).toInt())) open[y] = false
        return open
    }

    private fun measure(h: Int, from: Int) {
        var above = from
        while (above < h && isBar(above)) above++
        var below = 0
        while (below < h - above && isBar(h - 1 - below)) below++
        top = if (above > from && above >= MIN_BAR * h) above.toFloat() / h else 0f
        bottom = if (below >= MIN_BAR * h) 1f - below.toFloat() / h else 1f
    }

    /**
     * Row [y] stayed while the page went on. A change now and then is a frame that showed a cover late: two of them made the
     * search field part of the page again (owner's phone, 2026-12-23). A bar that goes away changes in every move, and is let
     * go after three. An empty row of the page can pass for a bar once: a face that this leaves open is found by the next look,
     * and is not cut then.
     */
    private fun isBar(y: Int): Boolean = far[y] >= ROW_FAR && score[y] > 0 && stays[y] >= RARE * changes[y]

    /**
     * What of [cover] is over the page; null when all of it is under a bar. [of]: the finding it covers. Where a look found a
     * face, all of the face stays covered: a bar that hides on a scroll is known for two moves more, and the face that came in
     * its place was cut open until the page moved again (council review, 2026-12-23). A cover that a scroll carried is cut.
     */
    fun clip(cover: CoverArea, of: CoverArea): CoverArea? {
        val onPage = min(of.bottom, bottom) - max(of.top, top)
        if (!of.carried && onPage < IN_PAGE * of.height) return cover
        val t = max(cover.top, if (of.carried) top else min(top, of.top))
        val b = min(cover.bottom, if (of.carried) bottom else max(bottom, of.bottom))
        return if (b - t < MIN_LEFT) null else if (t == cover.top && b == cover.bottom) cover else cover.copy(top = t, bottom = b)
    }

    private fun same(a: IntArray, b: IntArray, w: Int, y: Int): Boolean {
        var differ = 0
        val limit = (SAME_ROW * w).toInt() + 1
        for (x in y * w until (y + 1) * w) if (a[x] != b[x] && ++differ >= limit) return false
        return true
    }

    private companion object {
        /** A row is the same in both frames when fewer than this share of its pixels differ. */
        const val SAME_ROW = 0.01f

        /** A bar is at least this share of the screen's height. */
        const val MIN_BAR = 0.04f

        /** The bars are known after this many moves that went this far together: empty rows of a page look like a bar at first. */
        const val MIN_MOVES = 2
        const val MIN_FAR = 0.12f

        /** The bars are still there when this share of their rows is. */
        const val IN_BOTH = 0.7f

        /** A bar with fewer open rows than this says nothing about whether it is still there (shares of the height). */
        const val MIN_SEEN = 0.015f

        /** A photo that ends this near to a bar goes on under it. */
        const val AT_BAR = 0.012f

        /** A row is part of a bar when it stayed while the page went this far. */
        const val ROW_FAR = 0.04f

        /** The most [score] a row can have, and how many times as often as it changes a bar's row stays. */
        const val SURE = 6
        const val RARE = 3

        /** A face with less of its height than this on the page is one in the bar. */
        const val IN_PAGE = 0.25f

        /** A strip thinner than this is not drawn. */
        const val MIN_LEFT = 0.004f
    }
}
