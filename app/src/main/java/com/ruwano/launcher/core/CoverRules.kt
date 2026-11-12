package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CoverKind { Face, Person }

/** One found area; edges are fractions (0..1) of the picture. */
data class CoverArea(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val score: Float,
    val kind: CoverKind,
    /** CLIP's answer: the probability (0..1) that it shows a woman; null when not judged. See [PeopleJudge]. */
    val female: Float? = null,
    /** CLIP's answer: the probability (0..1) that it shows a child; null when not judged. */
    val child: Float? = null,
) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = (width * height).coerceAtLeast(0f)
}

/** Rules for covering people on the screen. Pure, so it is unit-tested. */
object CoverRules {
    /** A found area is covered when its score is at least strictness / 100. Lower = covers more. */
    const val STRICTNESS = 40
    const val MAX_AREAS = 50
    const val OVERLAP = 0.45f
    const val FPS = 8
    const val CLEAR_AFTER_EMPTY_FRAMES = 2
    const val STALE_MS = 1000L
    const val CHANGED_CELLS = 5

    fun keep(found: List<CoverArea>, strictness: Int = STRICTNESS): List<CoverArea> =
        nonMax(found.filter { it.score >= strictness / 100f && it.width > 0.01f && it.height > 0.01f }).take(MAX_AREAS)

    fun overlap(a: CoverArea, b: CoverArea): Float {
        val inter = max(0f, min(a.right, b.right) - max(a.left, b.left)) * max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val union = a.area + b.area - inter
        return if (union <= 0f) 0f else inter / union
    }

    fun nonMax(list: List<CoverArea>): List<CoverArea> {
        val kept = ArrayList<CoverArea>()
        for (d in list.sortedByDescending { it.score }) if (kept.none { it.kind == d.kind && overlap(it, d) > OVERLAP }) kept += d
        return kept
    }

    /** Grow an area a little so hair and chin are covered too. */
    fun grow(d: CoverArea, f: Float = 0.12f): CoverArea = d.copy(
        left = (d.left - d.width * f).coerceIn(0f, 1f),
        top = (d.top - d.height * f * 1.4f).coerceIn(0f, 1f),
        right = (d.right + d.width * f).coerceIn(0f, 1f),
        bottom = (d.bottom + d.height * f).coerceIn(0f, 1f),
    )

    fun cornerRadius(w: Float, h: Float): Int {
        val s = min(w, h)
        return min(min(max(0.1f * s, 10f), 40f), s / 2f).roundToInt()
    }
}

/**
 * Which covers stay on screen. The capture also sees Ruwano's own covers, so a covered face is not found
 * again on the next frame. A 16x16 brightness grid of the uncovered parts tells whether the screen moved:
 * if not, the covers stay; if it moved, they go after a few empty frames.
 */
class CoverTracker(private val grid: Int = 16, private val cellDiff: Int = 24) {
    private var previous: IntArray? = null
    private var empty = 0
    private var confirmedAt = 0L
    var current: List<CoverArea> = emptyList()
        private set

    fun update(cells: IntArray, found: List<CoverArea>, now: Long): List<CoverArea> {
        val prev = previous
        val moved = prev == null || changed(prev, cells) > CoverRules.CHANGED_CELLS
        previous = cells
        if (found.isNotEmpty()) {
            empty = 0
            confirmedAt = now
            current = if (moved) found else (found + current.filter { o -> found.none { CoverRules.overlap(it, o) > 0.1f } }).take(CoverRules.MAX_AREAS)
            return current
        }
        if (!moved && now - confirmedAt < CoverRules.STALE_MS * 30) return current
        empty++
        if (empty >= CoverRules.CLEAR_AFTER_EMPTY_FRAMES || now - confirmedAt > CoverRules.STALE_MS) current = emptyList()
        return current
    }

    /** Takes down covers that [gone] says are no longer needed. */
    fun drop(gone: (CoverArea) -> Boolean) {
        current = current.filterNot(gone)
    }

    fun reset() {
        previous = null
        empty = 0
        current = emptyList()
    }

    private fun changed(a: IntArray, b: IntArray): Int {
        var n = 0
        for (y in 0 until grid) for (x in 0 until grid) {
            val cx = (x + 0.5f) / grid
            val cy = (y + 0.5f) / grid
            if (current.any { cx in it.left..it.right && cy in it.top..it.bottom }) continue
            val i = y * grid + x
            if (abs(a[i] - b[i]) > cellDiff) n++
        }
        return n
    }
}
