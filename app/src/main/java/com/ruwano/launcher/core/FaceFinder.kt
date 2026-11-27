package com.ruwano.launcher.core

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The geometry and the arithmetic around the face detector (YuNet: 75 thousand numbers, MIT licence, from OpenCV
 * Zoo), so it is unit-tested apart from the model. The detector takes a picture of up to 640 x 640 (any size in
 * multiples of 32: it costs as much as its pixels). A whole tall screen squeezed into it shrinks every face to 0.8
 * of its size on the half-size capture; a face of 20 pixels, the smallest the judge looks at, would then be 16 and
 * often missed. The screen is therefore looked at in bands that each fill the detector's picture at a larger scale
 * ([bands]), or at once in one smaller look ([whole]).
 */
object FaceFinder {
    const val INPUT = 640

    /** The detector's three outputs divide its picture into cells of these sides, in pixels. */
    val STRIDES = intArrayOf(8, 16, 32)

    /** Faces below this score are not faces. */
    const val SCORE_FLOOR = 0.5f
    private const val NMS_OVERLAP = 0.3f

    /** A piece of the frame ([x], [y], [w], [h] in its pixels) looked at after scaling it by [scale]. */
    data class Region(val x: Int, val y: Int, val w: Int, val h: Int, val scale: Float)

    /** A face in the pixels of the detector's picture. */
    data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float, val score: Float)

    /** The whole frame in one look, as large as fits. Quick, and sure only for faces that are not small. */
    fun whole(w: Int, h: Int): Region = Region(0, 0, w, h, min(INPUT.toFloat() / w, INPUT.toFloat() / h))

    /**
     * Bands of the frame, each scaled up to fill the detector's picture: [UP] times where the width allows, else as
     * much as fits. Neighbouring bands share a tenth of their height, so a face on the seam is whole in one.
     */
    fun bands(w: Int, h: Int): List<Region> {
        val scale = min(UP, INPUT.toFloat() / w)
        val bandH = min(h, (INPUT / scale).toInt())
        if (bandH >= h) return listOf(Region(0, 0, w, h, min(scale, INPUT.toFloat() / h)))
        val step = bandH * (1 - OVERLAP)
        val count = ceil((h - bandH) / step.toDouble()).toInt() + 1
        return List(count) { i -> Region(0, ((h - bandH).toFloat() * i / (count - 1)).roundToInt(), w, bandH, scale) }
    }

    /** The side of the detector's picture for a look [side] pixels long: the next multiple of 32, which its grids need. */
    fun padded(side: Int): Int = (side + 31) / 32 * 32

    /**
     * Faces from the detector's outputs, the nine that matter: [cls], [obj] and [bbox] for each of the three
     * [STRIDES], each flattened row by row over its grid of [width] / stride cells a row ([bbox]: four numbers a
     * cell), [width] being the width of the picture the detector was given. A cell's score is the square root of
     * class and object scores; the box is its centre offset and the log of its size, in cells.
     */
    fun decode(
        cls: List<FloatArray>,
        obj: List<FloatArray>,
        bbox: List<FloatArray>,
        width: Int = INPUT,
        threshold: Float = SCORE_FLOOR,
    ): List<Box> {
        val out = ArrayList<Box>()
        for ((i, stride) in STRIDES.withIndex()) {
            val cells = width / stride
            val c = cls[i]
            val o = obj[i]
            val b = bbox[i]
            for (j in c.indices) {
                val score = sqrt(c[j].coerceIn(0f, 1f) * o[j].coerceIn(0f, 1f))
                if (score < threshold) continue
                val row = j / cells
                val col = j % cells
                val cx = (col + b[j * 4]) * stride
                val cy = (row + b[j * 4 + 1]) * stride
                val w = exp(b[j * 4 + 2]) * stride
                val h = exp(b[j * 4 + 3]) * stride
                out += Box(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, score)
            }
        }
        return nms(out)
    }

    /** Strongest first; a box that overlaps a stronger one by more than 0.3 is the same face. */
    fun nms(boxes: List<Box>): List<Box> {
        val kept = ArrayList<Box>()
        for (b in boxes.sortedByDescending { it.score }) if (kept.none { iou(it, b) > NMS_OVERLAP }) kept += b
        return kept
    }

    private fun iou(a: Box, b: Box): Float {
        val inter = max(0f, min(a.right, b.right) - max(a.left, b.left)) * max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val union = (a.right - a.left) * (a.bottom - a.top) + (b.right - b.left) * (b.bottom - b.top) - inter
        return if (union <= 0f) 0f else inter / union
    }

    /** [boxes] of the look at [region] as areas of the frame ([frameW] x [frameH]); the detector's padding is cut off. */
    fun toAreas(boxes: List<Box>, region: Region, frameW: Int, frameH: Int): List<CoverArea> = boxes.mapNotNull { b ->
        val l = (b.left / region.scale + region.x) / frameW
        val t = (b.top / region.scale + region.y) / frameH
        val r = (b.right / region.scale + region.x) / frameW
        val bt = (b.bottom / region.scale + region.y) / frameH
        val area = CoverArea(l.coerceIn(0f, 1f), t.coerceIn(0f, 1f), r.coerceIn(0f, 1f), bt.coerceIn(0f, 1f), b.score, CoverKind.Face)
        area.takeIf { it.width > 0f && it.height > 0f }
    }

    private const val UP = 1.5f
    private const val OVERLAP = 0.1f
}
