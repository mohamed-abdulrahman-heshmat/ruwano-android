package com.ruwano.launcher.core

/** Where a cover's picture was cut from the frame, in frame pixels. */
data class PictureCut(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * The math of the Pixelate and Blur cover pictures, on ARGB pixels as Bitmap.getPixels gives them. Pure, so it is
 * unit-tested; the screen cover reads the frame and makes the bitmaps (CoverWindows).
 */
object CoverPicture {
    /**
     * Two cuts this much apart in width or height still show the same cover: placing a cover rounds its edges to
     * whole pixels, so a cover that moved with its face can be a pixel wider or narrower.
     */
    const val SIZE_SLACK = 2

    /**
     * The first of the [len] source pixels (or rows) that make output pixel [i] of [outLen]. Pixels
     * [start] (i) until [start] (i + 1) make it; every source pixel belongs to exactly one output pixel.
     */
    fun start(i: Int, len: Int, outLen: Int): Int = (i.toLong() * len / outLen).toInt()

    /** The most source rows any output row of [outLen] takes from [len] rows, to size the band read for it. */
    fun bandRows(len: Int, outLen: Int): Int = (len + outLen - 1) / outLen

    /**
     * Averages the [rows] rows in [band] ([w] pixels each) into [outW] pixels, written to [out] from [at]. Every
     * source pixel counts once, an area average. Scaling straight down took a few pixels for each output pixel, so the
     * picture shimmered while the page moved and one bright pixel could fill a whole block.
     */
    fun averageRow(band: IntArray, w: Int, rows: Int, outW: Int, out: IntArray, at: Int) {
        require(outW in 1..w && rows >= 1 && band.size >= w * rows)
        for (x in 0 until outW) {
            val x0 = start(x, w, outW)
            val x1 = start(x + 1, w, outW)
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (row in 0 until rows) {
                val base = row * w
                for (i in x0 until x1) {
                    val c = band[base + i]
                    a += c ushr 24
                    r += (c shr 16) and 0xFF
                    g += (c shr 8) and 0xFF
                    b += c and 0xFF
                }
            }
            val n = (x1 - x0) * rows
            out[at + x] = (rounded(a, n) shl 24) or (rounded(r, n) shl 16) or (rounded(g, n) shl 8) or rounded(b, n)
        }
    }

    /** [px] ([w] x [h]) made [outW] x [outH] by [averageRow]: each output pixel is the average of its block. */
    fun shrink(px: IntArray, w: Int, h: Int, outW: Int, outH: Int): IntArray {
        require(outH in 1..h && px.size >= w * h)
        val out = IntArray(outW * outH)
        for (y in 0 until outH) {
            val y0 = start(y, h, outH)
            val y1 = start(y + 1, h, outH)
            averageRow(px.copyOfRange(y0 * w, y1 * w), w, y1 - y0, outW, out, y * outW)
        }
        return out
    }

    /**
     * Blurs [px] ([w] x [h]) in place: [PASSES] box passes of [radius] each way, which together come close to a
     * Gaussian blur. The edge pixel repeats past the border. Each average is rounded: cut down instead, every pass
     * made the picture a little darker.
     */
    fun blur(px: IntArray, w: Int, h: Int, radius: Int) {
        if (w < 2 || h < 2 || radius < 1) return
        require(px.size >= w * h)
        val tmp = IntArray(w * h)
        repeat(PASSES) {
            pass(px, tmp, w, h, radius, horizontal = true)
            pass(tmp, px, w, h, radius, horizontal = false)
        }
    }

    /**
     * Which of the pictures cut at [before] can stay for a cover now cut at [now]: one the same size (within
     * [SIZE_SLACK]) that overlaps it, the one that overlaps it most; -1 when none. The frame shows Ruwano's own covers,
     * so a picture cut again where a cover already is would be a picture of that cover: blurred again on every change
     * elsewhere on the screen, it became a flat, darker smear, and a cover moving with its face dragged the old one
     * along. A cover that stayed, or moved with its face, keeps the picture of what it covers.
     */
    fun reusable(before: List<PictureCut?>, now: PictureCut): Int {
        var best = -1
        var bestShared = 0L
        before.forEachIndexed { i, c ->
            if (c == null) return@forEachIndexed
            if (kotlin.math.abs(c.width - now.width) > SIZE_SLACK || kotlin.math.abs(c.height - now.height) > SIZE_SLACK) return@forEachIndexed
            val w = minOf(c.left + c.width, now.left + now.width) - maxOf(c.left, now.left)
            val h = minOf(c.top + c.height, now.top + now.height) - maxOf(c.top, now.top)
            if (w <= 0 || h <= 0) return@forEachIndexed
            val shared = w.toLong() * h
            if (shared > bestShared) {
                bestShared = shared
                best = i
            }
        }
        return best
    }

    /**
     * The cut to remember for a picture made at [was] and kept for a cover now at [now]: where the cover is now, at the
     * size the picture was made. A cover that grows a pixel at a time then gets a new picture once it has grown by more
     * than [SIZE_SLACK], instead of keeping an ever more stretched one.
     */
    fun kept(now: PictureCut, was: PictureCut): PictureCut = now.copy(width = was.width, height = was.height)

    private fun rounded(sum: Int, n: Int) = (sum + n / 2) / n

    /** One box pass along rows or columns. */
    private fun pass(from: IntArray, to: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val span = 2 * r + 1
        val half = span / 2
        for (line in 0 until lines) {
            var a = 0
            var red = 0
            var g = 0
            var b = 0
            for (k in -r..r) {
                val c = from[index(line, k.coerceIn(0, len - 1), w, horizontal)]
                a += c ushr 24
                red += (c shr 16) and 0xFF
                g += (c shr 8) and 0xFF
                b += c and 0xFF
            }
            for (i in 0 until len) {
                to[index(line, i, w, horizontal)] =
                    ((a + half) / span shl 24) or ((red + half) / span shl 16) or ((g + half) / span shl 8) or ((b + half) / span)
                val out = from[index(line, (i - r).coerceIn(0, len - 1), w, horizontal)]
                val inn = from[index(line, (i + r + 1).coerceIn(0, len - 1), w, horizontal)]
                a += (inn ushr 24) - (out ushr 24)
                red += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
                g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
                b += (inn and 0xFF) - (out and 0xFF)
            }
        }
    }

    private fun index(line: Int, i: Int, w: Int, horizontal: Boolean) = if (horizontal) line * w + i else i * w + line

    private const val PASSES = 3
}
