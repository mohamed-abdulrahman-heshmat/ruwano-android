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
    /**
     * The content that was at (x, y) is now at (x + [dx], y + [dy]); pixels of the frame given to [track]. With a
     * [scale] other than 1 the page was pinched: what was at p is now at c + (dx, dy) + scale * (p - c), c being the
     * cover's centre on the frame before.
     */
    class Move(val dx: Int, val dy: Int, val scale: Float = 1f)

    private const val K = 4
    private const val MIN_SAMPLES = 40
    private const val MIN_SPREAD = 30f
    private const val STILL = 3f
    private const val GOOD = 12f
    private const val MAX_SAMPLES = 2500

    /** Sizes tried for a pinch, when no plain move fits: one frame of a pinch rarely changes the size by more. */
    private val SCALES = floatArrayOf(0.8f, 0.86f, 0.91f, 0.95f, 1.05f, 1.1f, 1.16f, 1.25f)

    /** Fewer samples for a pinch: six sizes cost six times as much as a move. */
    private const val SCALED_SAMPLES = 500
    private const val FINE_SCALE = 0.03f
    private const val FINE_SCALE_STEP = 0.01f

    /** A move that fits less well than this is also tried as a pinch: one frame of a slow pinch looks like a move. */
    private const val TRY_PINCH = 3f

    /** A rival within this share and this much of the best place makes the answer unsure. */
    private const val RIVAL = 1.2f
    private const val RIVAL_BY = 1f

    /** A place is given up on after this many samples at a time, once it is too bad to matter. */
    private const val CHUNK = 64

    /** A little more than the exact sum, so a rounded mean right at the edge is still worked out. */
    private const val ROUNDING = 1.001

    /** A pixel under a cover: it says nothing of the page. */
    private const val HIDDEN = -1

    /**
     * How [area] (the cover as drawn, fractions of the frame) moved between [prev] and [cur], two [w] x [h] ARGB
     * frames; [covers] (everything drawn) and [area] itself are left out of both. [maxX] and [maxY] are the
     * furthest it can have moved, in pixels. Null when it cannot be told for sure, or when [late] said so: it is asked
     * before each row of places, because one search took 2-3 s on the owner's phone (2026-12-22) and nothing was
     * covered meanwhile.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "LongParameterList") // one search in two passes; kept in one place
    fun track(
        prev: IntArray, cur: IntArray, w: Int, h: Int, area: CoverArea, covers: List<CoverArea>, maxX: Int, maxY: Int,
        late: () -> Boolean = { false },
    ): Move? {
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
        hide(b, lw, lh, low)
        val still = sad(sx, sy, sv, n, b, lw, lh, 0, 0)
        if (still <= STILL) return Move(0, 0)
        val rx = maxX / K
        val ry = maxY / K
        var best = Float.MAX_VALUE
        var bestX = 0
        var bestY = 0
        val width = 2 * rx + 1
        val scores = FloatArray(width * (2 * ry + 1))
        // What a place must beat to be the answer or a rival of it; only ever lower from here.
        val limit = min(still * 0.5f, GOOD)
        var enough = if (still == Float.MAX_VALUE) still else limit * RIVAL + RIVAL_BY
        for (dy in -ry..ry) {
            if (late()) return null
            for (dx in -rx..rx) {
                val s = sad(sx, sy, sv, n, b, lw, lh, dx, dy, enough)
                scores[(dy + ry) * width + (dx + rx)] = s
                if (s < best) {
                    best = s
                    enough = min(enough, best * RIVAL + RIVAL_BY)
                    bestX = dx
                    bestY = dy
                }
            }
        }
        if (best == Float.MAX_VALUE && still == Float.MAX_VALUE) return null
        var second = Float.MAX_VALUE
        for (key in scores.indices) {
            val s = scores[key]
            val dx = key % width - rx
            val dy = key / width - ry
            if ((abs(dx - bestX) > 3 || abs(dy - bestY) > 3) && s < second) second = s
        }
        val coarse = Coarse(a, b, lw, lh, low, lb, still, late)
        if (best > limit || second < best * RIVAL + RIVAL_BY) {
            return pinched(coarse, prev, cur, w, h, box, masks, margin, maxX, maxY)?.first
        }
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
        val full = masks.toTypedArray()
        var yy = ft
        while (yy < fb && m < MAX_SAMPLES) {
            var xx = fl
            while (xx < fr && m < MAX_SAMPLES) {
                if (!(xx >= box[0] && xx < box[2] && yy >= box[1] && yy < box[3]) && !under(masks, xx, yy)) {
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
            if (late()) return null
            for (dx in bestX * K - K..bestX * K + K) {
                val s = sadRaw(fx, fy, fv, m, cur, w, h, full, dx, dy, min(bestF, GOOD))
                if (s < bestF) {
                    bestF = s
                    fdx = dx
                    fdy = dy
                }
            }
        }
        if (bestF == Float.MAX_VALUE || bestF > GOOD || abs(fdx) > maxX || abs(fdy) > maxY) {
            return pinched(coarse, prev, cur, w, h, box, masks, margin, maxX, maxY)?.first
        }
        // A move that fits only roughly may be one step of a slow pinch: the cover then also has to grow, or the face
        // grows out from under it frame by frame. The pinch is taken only when it fits clearly better.
        if (bestF > TRY_PINCH) {
            val pinch = pinched(coarse, prev, cur, w, h, box, masks, margin, maxX, maxY)
            if (pinch != null && pinch.second < bestF * 0.8f) return pinch.first
        }
        return Move(fdx, fdy)
    }

    /** What the coarse search of [track] already has: both frames at a quarter size, the masks and the samples. */
    private class Coarse(
        val a: IntArray, val b: IntArray, val lw: Int, val lh: Int, val low: List<IntArray>, val lb: IntArray, val still: Float,
        val late: () -> Boolean,
    )

    /**
     * No plain move fits: the page may have been pinched (a photo zoomed in or out). Before, the cover then stayed
     * where it was at its old size while the face grew out from under it, open until the next look found it, 5 to
     * 19 s on the owner's phone (2026-12-18). The same search with the samples placed at each of [SCALES] about the
     * cover's centre; the same rules for a sure answer as a move. Null when no size fits clearly; else the move and
     * how well it fits on the real pixels.
     */
    @Suppress("LongMethod", "CyclomaticComplexMethod", "ReturnCount", "LongParameterList", "NestedBlockDepth")
    private fun pinched(
        c: Coarse, prev: IntArray, cur: IntArray, w: Int, h: Int, box: IntArray, masks: List<IntArray>, moveMargin: Int,
        maxX: Int, maxY: Int,
    ): Pair<Move, Float>? {
        // A wider ring than for a move: a size shows only over distance (5 % is 2 px at 40 px from the centre).
        val margin = max(moveMargin, max(box[2] - box[0], box[3] - box[1]))
        val l0 = max(0, (box[0] - margin) / K)
        val t0 = max(0, (box[1] - margin) / K)
        val r0 = min(c.lw, (box[2] + margin + K - 1) / K)
        val b0 = min(c.lh, (box[3] + margin + K - 1) / K)
        val cstep = max(1, kotlin.math.sqrt(((r0 - l0) * (b0 - t0)).toFloat() / SCALED_SAMPLES).toInt())
        val sx = IntArray(SCALED_SAMPLES * 2)
        val sy = IntArray(SCALED_SAMPLES * 2)
        val sv = IntArray(SCALED_SAMPLES * 2)
        var n = 0
        var y0 = t0
        while (y0 < b0 && n < sx.size) {
            var x0 = l0
            while (x0 < r0 && n < sx.size) {
                if (!(x0 >= c.lb[0] && x0 < c.lb[2] && y0 >= c.lb[1] && y0 < c.lb[3]) && !under(c.low, x0, y0)) {
                    sx[n] = x0
                    sy[n] = y0
                    sv[n] = c.a[y0 * c.lw + x0]
                    n++
                }
                x0 += cstep
            }
            y0 += cstep
        }
        if (n < MIN_SAMPLES) return null
        val cx = (box[0] + box[2]) / 2f / K
        val cy = (box[1] + box[3]) / 2f / K
        val rx = maxX / K
        val ry = maxY / K
        var best = Float.MAX_VALUE
        var bestX = 0
        var bestY = 0
        var bestS = 0
        // The best score of every size, and where: a size whose best is far from the winner's is its rival.
        val perScale = FloatArray(SCALES.size) { Float.MAX_VALUE }
        val perX = IntArray(SCALES.size)
        val perY = IntArray(SCALES.size)
        val limit = min(c.still * 0.5f, GOOD)
        for (si in SCALES.indices) {
            val sc = SCALES[si]
            var dy = -ry
            while (dy <= ry) {
                if (c.late()) return null
                var dx = -rx
                while (dx <= rx) {
                    val enough = min(perScale[si], min(limit, best) * RIVAL + RIVAL_BY)
                    val sc0 = scaledSad(sx, sy, sv, n, c.b, c.lw, c.lh, null, cx, cy, dx.toFloat(), dy.toFloat(), sc, enough)
                    if (sc0 < perScale[si]) {
                        perScale[si] = sc0
                        perX[si] = dx
                        perY[si] = dy
                    }
                    dx += 2
                }
                dy += 2
            }
            if (perScale[si] < best) {
                best = perScale[si]
                bestX = perX[si]
                bestY = perY[si]
                bestS = si
            }
        }
        if (best == Float.MAX_VALUE || best > limit) return null
        // A clear winner: no other size scores nearly as well somewhere else, nor the winning size two steps away.
        for (si in SCALES.indices) {
            if (si == bestS) continue
            val far = abs(perX[si] - bestX) > 3 || abs(perY[si] - bestY) > 3
            if (far && perScale[si] < best * RIVAL + RIVAL_BY) return null
        }
        // The real pixels, a few around the coarse answer and its size.
        val fl = max(0, box[0] - margin)
        val ft = max(0, box[1] - margin)
        val fr = min(w, box[2] + margin)
        val fb = min(h, box[3] + margin)
        val fstep = max(3, kotlin.math.sqrt(((fr - fl) * (fb - ft)).toFloat() / SCALED_SAMPLES).toInt())
        val fx = IntArray(SCALED_SAMPLES * 2)
        val fy = IntArray(SCALED_SAMPLES * 2)
        val fv = IntArray(SCALED_SAMPLES * 2)
        var m = 0
        var yy = ft
        while (yy < fb && m < fx.size) {
            var xx = fl
            while (xx < fr && m < fx.size) {
                if (!(xx >= box[0] && xx < box[2] && yy >= box[1] && yy < box[3]) && !under(masks, xx, yy)) {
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
        val fcx = (box[0] + box[2]) / 2f
        val fcy = (box[1] + box[3]) / 2f
        val full = masks.toTypedArray()
        var bestF = Float.MAX_VALUE
        var fdx = bestX * K
        var fdy = bestY * K
        var fs = SCALES[bestS]
        var sc = SCALES[bestS] - FINE_SCALE
        while (sc <= SCALES[bestS] + FINE_SCALE + FINE_SCALE_STEP / 2) {
            var dy = bestY * K - 2 * K
            while (dy <= bestY * K + 2 * K) {
                if (c.late()) return null
                var dx = bestX * K - 2 * K
                while (dx <= bestX * K + 2 * K) {
                    val v = scaledSad(fx, fy, fv, m, cur, w, h, full, fcx, fcy, dx.toFloat(), dy.toFloat(), sc, min(bestF, GOOD))
                    if (v < bestF) {
                        bestF = v
                        fdx = dx
                        fdy = dy
                        fs = sc
                    }
                    dx += 2
                }
                dy += 2
            }
            sc += FINE_SCALE_STEP
        }
        if (bestF == Float.MAX_VALUE || bestF > GOOD || abs(fdx) > maxX || abs(fdy) > maxY) return null
        return Move(fdx, fdy, fs) to bestF
    }

    /**
     * [sad] for a pinch: sample i is looked for at (cx, cy) + (dx, dy) + scale * (p - (cx, cy)). The same rules: outside the
     * frame or under a cover is not counted, and under 60 % left cannot be judged. [cur] holds ARGB pixels and [covers] says
     * what is under a cover, or without them [cur] is a [hide]den reduced frame.
     */
    @Suppress("LongParameterList") // hot loop: plain arrays, no wrapper objects
    private fun scaledSad(
        sx: IntArray, sy: IntArray, sv: IntArray, n: Int, cur: IntArray, cw: Int, ch: Int,
        covers: Array<IntArray>?, cx: Float, cy: Float, dx: Float, dy: Float, scale: Float, enough: Float,
    ): Float {
        val most = mostFor(enough, n)
        var total = 0L
        var count = 0
        for (i in 0 until n) {
            if (i % CHUNK == 0 && total > most) return Float.MAX_VALUE
            val x = (cx + dx + scale * (sx[i] - cx) + 0.5f).toInt()
            val y = (cy + dy + scale * (sy[i] - cy) + 0.5f).toInt()
            if (x < 0 || y < 0 || x >= cw || y >= ch) continue
            val v = if (covers == null) cur[y * cw + x] else if (under(covers, x, y)) HIDDEN else luma(cur[y * cw + x])
            if (v == HIDDEN) continue
            total += abs(sv[i] - v)
            count++
        }
        return score(total, count, n)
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

    /** [under] for the hot loops: an array makes no iterator. */
    private fun under(rects: Array<IntArray>, x: Int, y: Int): Boolean {
        for (r in rects) if (x >= r[0] && x < r[2] && y >= r[1] && y < r[3]) return true
        return false
    }

    /** Marks what lies under [covers] on a reduced frame, so the search asks each pixel once and not every cover each time. */
    private fun hide(frame: IntArray, lw: Int, lh: Int, covers: List<IntArray>) {
        for (r in covers) {
            for (y in r[1] until min(lh, r[3])) for (x in r[0] until min(lw, r[2])) frame[y * lw + x] = HIDDEN
        }
    }

    /** The sum of differences past which [n] samples cannot come to a mean of [enough] any more, whatever the rest are. */
    private fun mostFor(enough: Float, n: Int): Long =
        if (enough == Float.MAX_VALUE) Long.MAX_VALUE else (enough.toDouble() * n * ROUNDING).toLong() + 1

    /** The mean, or [Float.MAX_VALUE] when fewer than 60 % of the [n] samples could be judged. */
    private fun score(total: Long, count: Int, n: Int): Float =
        if (count * 10 < n * 6) Float.MAX_VALUE else total.toFloat() / count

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
     * move of ([dx], [dy]) on [cur], a reduced and [hide]den frame; samples that land outside it or under a cover are not
     * counted, and with fewer than 60 % left the move cannot be judged ([Float.MAX_VALUE]). A place that can no longer
     * come to [enough] is given up on early, also with [Float.MAX_VALUE]: most places of a search are far off, and are
     * known to be after a part of the samples.
     */
    @Suppress("LongParameterList") // hot loop: plain arrays, no wrapper objects
    private fun sad(
        sx: IntArray, sy: IntArray, sv: IntArray, n: Int, cur: IntArray, cw: Int, ch: Int, dx: Int, dy: Int,
        enough: Float = Float.MAX_VALUE,
    ): Float {
        val most = mostFor(enough, n)
        var total = 0L
        var count = 0
        for (i in 0 until n) {
            if (i % CHUNK == 0 && total > most) return Float.MAX_VALUE
            val x = sx[i] + dx
            val y = sy[i] + dy
            if (x < 0 || y < 0 || x >= cw || y >= ch) continue
            val v = cur[y * cw + x]
            if (v == HIDDEN) continue
            total += abs(sv[i] - v)
            count++
        }
        return score(total, count, n)
    }

    /** [sad] on the real pixels, ARGB, with the [covers] of that frame. */
    @Suppress("LongParameterList") // hot loop: plain arrays, no wrapper objects
    private fun sadRaw(
        sx: IntArray, sy: IntArray, sv: IntArray, n: Int, cur: IntArray, cw: Int, ch: Int,
        covers: Array<IntArray>, dx: Int, dy: Int, enough: Float,
    ): Float {
        val most = mostFor(enough, n)
        var total = 0L
        var count = 0
        for (i in 0 until n) {
            if (i % CHUNK == 0 && total > most) return Float.MAX_VALUE
            val x = sx[i] + dx
            val y = sy[i] + dy
            if (x < 0 || y < 0 || x >= cw || y >= ch || under(covers, x, y)) continue
            total += abs(sv[i] - luma(cur[y * cw + x]))
            count++
        }
        return score(total, count, n)
    }
}
