package com.ruwano.launcher.core

/**
 * The bars of an app that stay where they are while its page scrolls: a toolbar and tabs above, a navigation bar
 * below. Left in, they outweigh the moving page when most of that is under covers (a grid of photos, half of them
 * covered), and the scroll cannot be measured: the covers then stay behind. Found by comparing two frames row by
 * row from the top and from the bottom: rows that did not change at all are a bar. Pure, so it is unit-tested.
 */
object StaticBands {
    /** A row is the same in both frames when fewer than this share of its pixels differ. */
    private const val SAME_ROW = 0.01f

    /** A bar must be at least this share of the screen's height, or it is not worth leaving out. */
    private const val MIN_BAR = 0.04f

    /** The bars of [a] and [b] (ARGB frames of [w] x [h]) as areas, the top one first. Empty when the whole screen stayed. */
    fun of(a: IntArray, b: IntArray, w: Int, h: Int): List<CoverArea> {
        if (a.size != w * h || b.size != w * h || w < 1 || h < 8) return emptyList()
        var top = 0
        while (top < h && same(a, b, w, top)) top++
        // Nothing moved at all: no page to follow, so no bars either.
        if (top >= h) return emptyList()
        var bottom = 0
        while (bottom < h - top && same(a, b, w, h - 1 - bottom)) bottom++
        val out = ArrayList<CoverArea>(2)
        if (top >= MIN_BAR * h) out += CoverArea(0f, 0f, 1f, top.toFloat() / h, 1f, CoverKind.Person)
        if (bottom >= MIN_BAR * h) out += CoverArea(0f, (h - bottom).toFloat() / h, 1f, 1f, 1f, CoverKind.Person)
        return out
    }

    private fun same(a: IntArray, b: IntArray, w: Int, y: Int): Boolean {
        var differ = 0
        val limit = (SAME_ROW * w).toInt() + 1
        val from = y * w
        for (x in from until from + w) {
            if (a[x] != b[x] && ++differ >= limit) return false
        }
        return true
    }
}
