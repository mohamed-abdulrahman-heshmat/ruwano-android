package com.ruwano.launcher.core

/** What the cover loop does on one tick: look for people, go on with what was found, or do nothing. */
enum class CoverPass { Detect, Reuse, Rest }

/**
 * Keeps the cover loop from doing the same work twice. Looking for people is the costly part (the screen is
 * looked at in pieces, see [CoverTiles]), so a screen that did not change is looked at only until every piece
 * had its turn. After that the loop only goes on while an answer is still owed (CLIP or the explicit-picture
 * check is working), and rests until the screen changes.
 */
class CoverPacing {
    private var looks = 0

    /**
     * @param changed the screen differs from the last one (outside the covers Ruwano drew)
     * @param waiting an answer is owed that a later tick must apply
     * @param turns how many looks it takes for every piece of the screen to be seen
     */
    fun next(changed: Boolean, waiting: Boolean, turns: Int): CoverPass {
        if (changed) looks = 0
        return when {
            looks < turns -> {
                looks++
                CoverPass.Detect
            }
            waiting -> CoverPass.Reuse
            else -> CoverPass.Rest
        }
    }

    fun reset() {
        looks = 0
    }

    companion object {
        /** The values of PowerManager.THERMAL_STATUS_SEVERE and THERMAL_STATUS_CRITICAL. */
        const val THERMAL_SEVERE = 3
        const val THERMAL_CRITICAL = 4

        /** Time between two ticks. A hot phone is looked at less often; what is found stays the same. */
        fun intervalMs(thermal: Int): Long {
            val base = 1000L / CoverRules.FPS
            return when {
                thermal >= THERMAL_CRITICAL -> base * 4
                thermal >= THERMAL_SEVERE -> base * 2
                else -> base
            }
        }
    }
}

/**
 * Tells whether two frames show the same screen. Each frame is cut into [GRID] x [GRID] cells and every pixel
 * of a cell goes into the number of that cell, so any change shows. Cells under the covers Ruwano drew are
 * left out: the capture sees the covers too, and redrawing one must not count as the screen changing.
 */
object FrameCells {
    const val GRID = 24

    /** One number per cell for a [w] x [h] picture given as ARGB pixels, row by row. */
    fun of(px: IntArray, w: Int, h: Int, grid: Int = GRID): IntArray {
        val cells = IntArray(grid * grid)
        if (w <= 0 || h <= 0) return cells
        val column = IntArray(w) { x -> x * grid / w }
        for (y in 0 until h) {
            val row = (y * grid / h) * grid
            val start = y * w
            for (x in 0 until w) {
                val i = row + column[x]
                cells[i] = cells[i] * 31 + px[start + x]
            }
        }
        return cells
    }

    /** True when every cell that no cover touches is the same in [a] and [b]. */
    fun same(a: IntArray, b: IntArray, covers: List<CoverArea>, grid: Int = GRID): Boolean {
        if (a.size != b.size || a.size != grid * grid) return false
        val edge = 0.5f / grid
        for (y in 0 until grid) for (x in 0 until grid) {
            val i = y * grid + x
            if (a[i] == b[i]) continue
            val left = x.toFloat() / grid
            val top = y.toFloat() / grid
            val right = (x + 1f) / grid
            val bottom = (y + 1f) / grid
            val covered = covers.any {
                left < it.right + edge && right > it.left - edge && top < it.bottom + edge && bottom > it.top - edge
            }
            if (!covered) return false
        }
        return true
    }
}
