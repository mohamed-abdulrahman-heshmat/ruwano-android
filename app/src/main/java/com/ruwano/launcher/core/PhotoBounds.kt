package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The frame of the photo a face is in, found on the screen picture. A photo in a feed or a page is a rectangle whose
 * edges are long straight lines where its colours meet the page's; inside it, lines that long are rare. So from the
 * face outward, in each of the four directions, the first column or row with a run of strong edges as long as a
 * thumb's width is the photo's edge; where none comes within a few face widths, the search stops there (a photo
 * that runs off the screen, or whose edge is too faint to see). Tested on real portraits placed on feeds, grids and
 * articles, light and dark: the frame found overlaps the real one by 0.85 on average, 74 in 100 by more than 0.8,
 * where a box grown from the face overlapped it by 0.16 (see tools/face-judge). Pure, so it is unit-tested.
 */
object PhotoBounds {
    /** How different two neighbouring pixels' grey must be to count as an edge. */
    const val EDGE = 32

    /** How far past the face the search goes, in widths (heights) of the face. */
    const val CAP = 7f

    /**
     * How far a side goes where no edge was found within reach, in widths (heights) of the face. A side with no edge
     * must not run on to the reach: it would take in the next photo, or the app's own bars. Tested the same way: the
     * frame found then overlaps the real one by 0.75 on average (0.85 with the full reach), and takes in 37 photos
     * in 424 that are larger than the real one by a third, where the full reach did it for 61.
     */
    const val MISS = 2f

    /** The status bar and the navigation bar, as shares of the screen's height: a photo's cover stops short of them. */
    private const val TOP_BAR = 0.04f
    private const val BOTTOM_BAR = 0.07f

    /** The shortest straight edge that is a photo's border, in pixels of a 360 wide screen. */
    private const val RUN_AT_360 = 70f

    /** The window along the edge that is looked at, at least, in pixels of a 360 wide screen. */
    private const val WINDOW_AT_360 = 60f

    /** A photo this large is the screen, not a photo. */
    private const val MAX_SHARE = 0.9f

    /**
     * The photo [face] is in, from [luma] (the grey of each pixel of the [w] x [h] screen picture, 0..255), or null
     * when the face is too small to tell or the frame found is no photo (it holds the whole screen).
     */
    fun of(luma: IntArray, w: Int, h: Int, face: CoverArea): Extent? {
        val fx0 = (face.left * w).toInt().coerceIn(0, w - 1)
        val fy0 = (face.top * h).toInt().coerceIn(0, h - 1)
        val fx1 = (face.right * w).toInt().coerceIn(fx0 + 1, w)
        val fy1 = (face.bottom * h).toInt().coerceIn(fy0 + 1, h)
        val fw = fx1 - fx0
        val fh = fy1 - fy0
        val scale = w / 360f
        if (fw < MIN_FACE * scale || fh < MIN_FACE * scale) return null
        val run = (RUN_AT_360 * scale).toInt()
        val window = WINDOW_AT_360 * scale
        val cx = (fx0 + fx1) / 2
        val cy = (fy0 + fy1) / 2
        val y0 = max(0, cy - max(window, 2f * fh).toInt())
        val y1 = min(h, cy + max(window, 2f * fh).toInt())
        val x0 = max(0, cx - max(window, 2f * fw).toInt())
        val x1 = min(w, cx + max(window, 2f * fw).toInt())
        val reachX = (CAP * fw).toInt()
        val reachY = (CAP * fh).toInt()
        // A vertical edge in column x is a break between x and x + 1; a horizontal one in row y, between y and y + 1.
        val left = (fx0 - 2 downTo max(0, fx0 - 2 - reachX)).firstOrNull { verticalRun(luma, w, it, y0, y1) >= run }
        val right = (fx1 + 1..min(w - 2, fx1 + 1 + reachX)).firstOrNull { verticalRun(luma, w, it, y0, y1) >= run }
        val top = (fy0 - 2 downTo max(0, fy0 - 2 - reachY)).firstOrNull { horizontalRun(luma, w, it, x0, x1) >= run }
        val bottom = (fy1 + 1..min(h - 2, fy1 + 1 + reachY)).firstOrNull { horizontalRun(luma, w, it, x0, x1) >= run }
        // No edge within reach: the picture runs off the screen or its edge is faint; the side goes a little way out.
        val missX = (MISS * fw).toInt()
        val missY = (MISS * fh).toInt()
        val l = if (left != null) left + 1 else max(0, fx0 - missX)
        val r = if (right != null) right + 1 else min(w, fx1 + missX)
        val barTop = (TOP_BAR * h).toInt()
        val barBottom = h - (BOTTOM_BAR * h).toInt()
        val t = max(if (top != null) top + 1 else max(0, fy0 - missY), min(barTop, fy0))
        val b = min(if (bottom != null) bottom + 1 else min(h, fy1 + missY), max(barBottom, fy1))
        if (r - l >= w * MAX_SHARE && b - t >= h * MAX_SHARE) return null
        if (r <= l || b <= t || cx !in l..r || cy !in t..b) return null
        return Extent(l.toFloat() / w, t.toFloat() / h, r.toFloat() / w, b.toFloat() / h)
    }

    /** The grey of every pixel of [argb] pixels, as the mean of red, green and blue. */
    fun lumaOf(argb: IntArray, out: IntArray = IntArray(argb.size)): IntArray {
        for (i in argb.indices) {
            val p = argb[i]
            out[i] = (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)) / 3
        }
        return out
    }

    /** The longest run of rows in [y0, y1) where the grey changes by more than [EDGE] between column [x] and the next. */
    private fun verticalRun(g: IntArray, w: Int, x: Int, y0: Int, y1: Int): Int {
        var best = 0
        var cur = 0
        for (y in y0 until y1) {
            if (abs(g[y * w + x + 1] - g[y * w + x]) > EDGE) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 0
            }
        }
        return best
    }

    /** The longest run of columns in [x0, x1) where the grey changes by more than [EDGE] between row [y] and the next. */
    private fun horizontalRun(g: IntArray, w: Int, y: Int, x0: Int, x1: Int): Int {
        var best = 0
        var cur = 0
        for (x in x0 until x1) {
            if (abs(g[(y + 1) * w + x] - g[y * w + x]) > EDGE) {
                cur++
                if (cur > best) best = cur
            } else {
                cur = 0
            }
        }
        return best
    }

    private const val MIN_FACE = 8f
}
