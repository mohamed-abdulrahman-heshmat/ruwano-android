package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Follows one cover when the page moved and nobody can say by how much (a swipe sideways, a grid whose rows look
 * alike, a photo panned while zoomed, an app whose list does not report its scroll).
 *
 * The face under a cover cannot be seen, but the screen around it can: the picture just outside the cover on the
 * frame before is looked for on the frame after, and the cover moves by what is found. Before, a cover whose
 * surroundings changed was taken down after two looks and put up again once its face was found again, 1-2 s
 * later: it came and went. The search is done twice: on a picture a quarter of the size for the whole range, then
 * on the real pixels a few pixels around the result. A result is used only when it is clearly better than
 * standing still and than every other place; else null, and the cover stays where it is, as before.
 *
 * Pure, so it can be unit-tested with a picture and the same picture moved.
 */
object CoverFollow {
    /** The content that was at (x, y) is now at (x + [dx], y + [dy]); pixels of the frame given to [track]. */
    class Move(val dx: Int, val dy: Int)

    private const val K = 4
    private const val MIN_SAMPLES = 40
    private const val MIN_SPREAD = 30f
    private const val STILL = 3f
    private const val GOOD = 12f
    private const val MAX_SAMPLES = 2500

    /**
     * How [area] (the cover as drawn, fractions of the frame) moved between [prev] and [cur], two [w] x [h] ARGB
     * frames; [covers] (everything drawn) and [area] itself are left out of both. [maxX] and [maxY] are the
     * furthest it can have moved, in pixels. Null when it cannot be told for sure.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount") // one search in two passes; kept in one place as written
    fun track(prev: IntArray, cur: IntArray, w: Int, h: Int, area: CoverArea, covers: List<CoverArea>, maxX: Int, maxY: Int): Move? {
        if (w < 16 * K || h < 16 * K || prev.size != w * h || cur.size != w * h) return null
        val lw = w / K
        val lh = h / K
        val a = reduce(prev, w, lw, lh)
        val b = reduce(cur, w, lw, lh)
        val box = rectOf(area, w, h, 2)
        val masks = (covers.map { rectOf(it, w, h, 2) } + listOf(box))
        val low = masks.map { intArrayOf(it[0] / K, it[1] / K, (it[2] + K - 1) / K, (it[3] + K - 1) / K) }
        val margin = max(12, (0.35f * max(box[2] - box[0], box[3] - box[1])).toInt())
        val lb = intArrayOf(box[0] / K, box[1] / K, (box[2] + K - 1) / K, (box[3] + K - 1) / K)
        val l0 = max(0, (box[0] - margin) / K)
        val t0 = max(0, (box[1] - margin) / K)
        val r0 = min(lw, (box[2] + margin + K - 1) / K)
        val b0 = min(lh, (box[3] + margin + K - 1) / K)
        val step = if ((r0 - l0) * (b0 - t0) > MAX_SAMPLES * 2) 2 else 1
        val sx = IntArray(MAX_SAMPLES)
        val sy = IntArray(MAX_SAMPLES)
        val sv = IntArray(MAX_SAMPLES)
        var n = 0
        var y = t0
        while (y < b0 && n < MAX_SAMPLES) {
            var x = l0
            while (x < r0 && n < MAX_SAMPLES) {
                if (!(x >= lb[0] && x < lb[2] && y >= lb[1] && y < lb[3]) && !under(low, x, y)) {
                    sx[n] = x
                    sy[n] = y
                    sv[n] = a[y * lw + x]
                    n++
                }
                x += step
            }
            y += step
        }
        if (n < MIN_SAMPLES || spread(sv, n) < MIN_SPREAD) return null
        val still = sad(sx, sy, sv, n, b, lw, lh, low, 0, 0)
        if (still <= STILL) return Move(0, 0)
        val rx = maxX / K
        val ry = maxY / K
        var best = Float.MAX_VALUE
        var bestX = 0
        var bestY = 0
        val width = 2 * rx + 1
        val scores = FloatArray(width * (2 * ry + 1))
        for (dy in -ry..ry) {
            for (dx in -rx..rx) {
                val s = sad(sx, sy, sv, n, b, lw, lh, low, dx, dy)
                scores[(dy + ry) * width + (dx + rx)] = s
                if (s < best) {
                    best = s
                    bestX = dx
                    bestY = dy
                }
            }
        }
        if (best == Float.MAX_VALUE) return null
        var second = Float.MAX_VALUE
        for (key in scores.indices) {
            val s = scores[key]
            val dx = key % width - rx
            val dy = key / width - ry
            if ((abs(dx - bestX) > 3 || abs(dy - bestY) > 3) && s < second) second = s
        }
        if (best > still * 0.5f || best > GOOD || second < best * 1.2f + 1f) return null
        // The real pixels, a few around the coarse answer.
        val fx = IntArray(MAX_SAMPLES)
        val fy = IntArray(MAX_SAMPLES)
        val fv = IntArray(MAX_SAMPLES)
        var m = 0
        val fl = max(0, box[0] - margin)
        val ft = max(0, box[1] - margin)
        val fr = min(w, box[2] + margin)
        val fb = min(h, box[3] + margin)
        val fstep = if ((fr - fl) * (fb - ft) > MAX_SAMPLES * 9) 6 else 3
        val full = masks
        var yy = ft
        while (yy < fb && m < MAX_SAMPLES) {
            var xx = fl
            while (xx < fr && m < MAX_SAMPLES) {
                if (!(xx >= box[0] && xx < box[2] && yy >= box[1] && yy < box[3]) && !under(full, xx, yy)) {
                    fx[m] = xx
                    fy[m] = yy
                    fv[m] = luma(prev[yy * w + xx])
                    m++
                }
                xx += fstep
            }
            yy += fstep
        }
        if (m < MIN_SAMPLES) return null
        var bestF = Float.MAX_VALUE
        var fdx = bestX * K
        var fdy = bestY * K
        for (dy in bestY * K - K..bestY * K + K) {
            for (dx in bestX * K - K..bestX * K + K) {
                val s = sad(fx, fy, fv, m, cur, w, h, full, dx, dy, true)
                if (s < bestF) {
                    bestF = s
                    fdx = dx
                    fdy = dy
                }
            }
        }
        if (bestF == Float.MAX_VALUE || bestF > GOOD) return null
        if (abs(fdx) > maxX || abs(fdy) > maxY) return null
        return Move(fdx, fdy)
    }

    /** [pixels] at a quarter of their size in each direction (the average of each K x K block), as brightness. */
    private fun reduce(pixels: IntArray, w: Int, lw: Int, lh: Int): IntArray {
        val out = IntArray(lw * lh)
        for (y in 0 until lh) {
            for (x in 0 until lw) {
                var sum = 0
                for (j in 0 until K) {
                    val row = (y * K + j) * w + x * K
                    for (i in 0 until K) sum += luma(pixels[row + i])
                }
                out[y * lw + x] = sum / (K * K)
            }
        }
        return out
    }

    private fun luma(p: Int): Int = (((p shr 16) and 0xFF) * 77 + ((p shr 8) and 0xFF) * 150 + (p and 0xFF) * 29) shr 8

    private fun rectOf(a: CoverArea, w: Int, h: Int, pad: Int): IntArray = intArrayOf(
        max(0, floor(a.left * w).toInt() - pad),
        max(0, floor(a.top * h).toInt() - pad),
        min(w, ceil(a.right * w).toInt() + pad),
        min(h, ceil(a.bottom * h).toInt() + pad),
    )

    private fun under(rects: List<IntArray>, x: Int, y: Int): Boolean {
        for (r in rects) if (x >= r[0] && x < r[2] && y >= r[1] && y < r[3]) return true
        return false
    }

    private fun spread(v: IntArray, n: Int): Float {
        var sum = 0L
        for (i in 0 until n) sum += v[i]
        val mean = sum.toFloat() / n
        var acc = 0f
        for (i in 0 until n) acc += (v[i] - mean) * (v[i] - mean)
        return acc / n
    }

    /**
     * The mean difference between the [n] samples (taken from the frame before) and where they would be after a
     * move of ([dx], [dy]) on [cur]; samples that land outside the frame or under a cover are not counted, and
     * with fewer than 60 % left the move cannot be judged ([Float.MAX_VALUE]). [raw]: [cur] holds ARGB pixels
     * and not brightness.
     */
    @Suppress("LongParameterList") // hot loop: plain arrays, no wrapper objects
    private fun sad(
        sx: IntArray, sy: IntArray, sv: IntArray, n: Int, cur: IntArray, cw: Int, ch: Int,
        covers: List<IntArray>, dx: Int, dy: Int, raw: Boolean = false,
    ): Float {
        var total = 0L
        var count = 0
        for (i in 0 until n) {
            val x = sx[i] + dx
            val y = sy[i] + dy
            if (x < 0 || y < 0 || x >= cw || y >= ch || under(covers, x, y)) continue
            val v = if (raw) luma(cur[y * cw + x]) else cur[y * cw + x]
            total += abs(sv[i] - v)
            count++
        }
        return if (count * 10 < n * 6) Float.MAX_VALUE else total.toFloat() / count
    }
}
