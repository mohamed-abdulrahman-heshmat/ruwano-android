package com.ruwano.launcher.data.screen

import android.graphics.Bitmap

/**
 * A blur over a small picture: three box-blur passes each way, which together come close to a Gaussian blur.
 * The picture is a few dozen pixels a side, so this is cheap; it runs on the capture loop's thread
 * ([CoverWindows.pictures]), not the main one.
 */
internal object CoverBlur {
    /** Returns [src] blurred, as a new mutable bitmap; [src] is recycled. On any failure [src] comes back as it is. */
    fun apply(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 2 || h < 2 || radius < 1) return src
        return try {
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            val tmp = IntArray(px.size)
            repeat(PASSES) {
                pass(px, tmp, w, h, radius, horizontal = true)
                pass(tmp, px, w, h, radius, horizontal = false)
            }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(px, 0, w, 0, 0, w, h)
            src.recycle()
            out
        } catch (expected: RuntimeException) {
            src
        } catch (expected: OutOfMemoryError) {
            // Runs in the process that also runs Home: memory short means the unblurred blocks, never a crash.
            src
        }
    }

    /** One box pass along rows or columns; the edge pixel repeats past the picture's border. */
    private fun pass(from: IntArray, to: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val lines = if (horizontal) h else w
        val len = if (horizontal) w else h
        val span = 2 * r + 1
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
                to[index(line, i, w, horizontal)] = ((a / span) shl 24) or ((red / span) shl 16) or ((g / span) shl 8) or (b / span)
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
