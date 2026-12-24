package com.ruwano.launcher.core

import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An emoji is nobody: its face gets no cover. A photographed face always does (owner, 2026-12-24). */
class DrawnFaceTest {
    private val w = 360
    private val h = 200
    private val page = rgb(11, 20, 26)
    private val yellow = rgb(255, 202, 40)
    private val skin = rgb(191, 143, 104)
    private val eyes = rgb(64, 48, 36)

    private fun rgb(r: Int, g: Int, b: Int) = (0xff shl 24) or (r shl 16) or (g shl 8) or b

    private fun box(size: Int, kind: CoverKind = CoverKind.Face) =
        CoverArea(100f / w, 60f / h, (100f + size) / w, (60f + size) / h, 0.9f, kind)

    /** A round face [size] wide with two eyes and a mouth, each point of the skin from [fill]. */
    private fun face(size: Int, fill: (x: Int, y: Int) -> Int): IntArray {
        val f = IntArray(w * h) { page }
        val r = size / 2f
        for (y in 0 until size) for (x in 0 until size) {
            if (hypot(x - r, y - r) > r) continue
            val eye = hypot(x - size * 0.33f, y - size * 0.4f) < size * 0.07f || hypot(x - size * 0.67f, y - size * 0.4f) < size * 0.07f
            val mouth = y in (size * 0.66f).toInt()..(size * 0.72f).toInt() && x in (size * 0.35f).toInt()..(size * 0.65f).toInt()
            f[(60 + y) * w + 100 + x] = if (eye || mouth) eyes else fill(x, y)
        }
        return f
    }

    /** Skin as a camera gives it: lighter on one side, and never the same from pixel to pixel. */
    private fun photo(size: Int): IntArray {
        val random = Random(7)
        return face(size) { x, y ->
            val light = 0.6 + 0.5 * x / size + 0.08 * sin(y / 3.0)
            fun part(v: Int) = (v * light + random.nextInt(-6, 7)).roundToInt().coerceIn(0, 255)
            rgb(part(191), part(143), part(104))
        }
    }

    @Test
    fun aYellowEmojiIsDrawn() {
        for (size in listOf(20, 32, 48)) assertTrue("$size", DrawnFace.isDrawn(face(size) { _, _ -> yellow }, w, h, box(size)))
    }

    @Test
    fun anEmojiWithTheColourOfSkinIsDrawn() {
        // The size it has in a line of text. A larger one can still be taken for a person.
        assertTrue(DrawnFace.isDrawn(face(32) { _, _ -> skin }, w, h, box(32)))
    }

    @Test
    fun aPhotographedFaceIsNotDrawn() {
        for (size in listOf(20, 32, 48, 80)) assertFalse("$size", DrawnFace.isDrawn(photo(size), w, h, box(size)))
    }

    @Test
    fun aWideFaceIsNeverTakenForADrawing() {
        val size = 100
        assertFalse(DrawnFace.isDrawn(face(size) { _, _ -> yellow }, w, h, box(size)))
    }

    @Test
    fun aFaceUnderACoverIsNotJudgedByTheCoverOverIt() {
        val f = face(32) { _, _ -> yellow }
        assertFalse(DrawnFace.isDrawn(f, w, h, box(32), covers = listOf(box(40))))
        assertTrue(DrawnFace.isDrawn(f, w, h, box(32), covers = listOf(CoverArea(0f, 0f, 0.1f, 0.1f, 1f, CoverKind.Face))))
    }

    @Test
    fun aWholePersonIsLeftAlone() {
        assertFalse(DrawnFace.isDrawn(face(32) { _, _ -> yellow }, w, h, box(32, CoverKind.Person)))
    }

    @Test
    fun aFaceTooSmallOrOutsideTheFrameIsNotMeasured() {
        assertNull(DrawnFace.measure(IntArray(w * h), w, h, box(5)))
        assertNull(DrawnFace.measure(IntArray(10), w, h, box(32)))
        assertNull(DrawnFace.measure(IntArray(w * h), w, h, CoverArea(1.2f, 0f, 1.4f, 0.2f, 1f, CoverKind.Face)))
    }
}
