package com.ruwano.launcher.core

import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A photo pinched (zoomed) under a cover: the cover follows it, growing or shrinking with the face. */
class CoverFollowPinchTest {
    private val w = 360
    private val h = 640

    /** A smooth pattern with detail everywhere, as brightness 0..255. */
    private fun pattern(x: Float, y: Float): Int {
        val v = 128 + 50 * sin(x * 0.07f) * sin(y * 0.05f) + 40 * sin((x + 2 * y) * 0.031f) + 30 * sin((3 * x - y) * 0.023f)
        return v.toInt().coerceIn(0, 255)
    }

    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    /** The frame after content at p moved to focus + scale * (p - focus); [cover] drawn flat on both frames. */
    private fun frame(scale: Float, fx: Float, fy: Float, cover: IntArray): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        if (x >= cover[0] && x < cover[2] && y >= cover[1] && y < cover[3]) {
            gray(90)
        } else {
            gray(pattern(fx + (x - fx) / scale, fy + (y - fy) / scale))
        }
    }

    private val area = CoverArea(150f / 360f, 290f / 640f, 210f / 360f, 350f / 640f, 1f, CoverKind.Face)
    private val box = intArrayOf(150, 290, 210, 350)

    @Test
    fun aPinchedPhotoMovesAndGrowsTheCoverWithIt() {
        val before = frame(1f, 100f, 200f, box)
        val after = frame(1.1f, 100f, 200f, box)
        val move = CoverFollow.track(before, after, w, h, area, listOf(area), w / 4, h / 6)
        assertNotNull(move)
        move!!
        // The cover's centre (180, 320) goes to 100 + 1.1 * 80, 200 + 1.1 * 120 = (188, 332).
        assertTrue("scale ${move.scale}", abs(move.scale - 1.1f) <= 0.05f)
        assertTrue("dx ${move.dx}", abs(move.dx - 8) <= 4)
        assertTrue("dy ${move.dy}", abs(move.dy - 12) <= 4)
    }

    @Test
    fun aPhotoZoomedOutShrinksTheCover() {
        val before = frame(1f, 300f, 500f, box)
        val after = frame(0.9f, 300f, 500f, box)
        val move = CoverFollow.track(before, after, w, h, area, listOf(area), w / 4, h / 6)
        assertNotNull(move)
        assertTrue("scale ${move!!.scale}", move.scale < 1f && abs(move.scale - 0.9f) <= 0.05f)
    }

    @Test
    fun aSlowPinchStepStillGrowsTheCover() {
        val before = frame(1f, 60f, 120f, box)
        val after = frame(1.05f, 60f, 120f, box)
        val move = CoverFollow.track(before, after, w, h, area, listOf(area), w / 4, h / 6)
        assertNotNull(move)
        assertTrue("scale ${move!!.scale}", move.scale > 1f && abs(move.scale - 1.05f) <= 0.04f)
    }

    @Test
    fun aFlatPageGivesNoAnswer() {
        val flat = IntArray(w * h) { gray(120) }
        assertEquals(null, CoverFollow.track(flat, flat.copyOf(), w, h, area, listOf(area), w / 4, h / 6))
    }

    @Test
    fun aPageThatOnlyMovedKeepsItsSize() {
        val before = frame(1f, 0f, 0f, box)
        val after = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (x >= box[0] && x < box[2] && y >= box[1] && y < box[3]) gray(90) else gray(pattern(x - 20f, y + 10f))
        }
        val move = CoverFollow.track(before, after, w, h, area, listOf(area), w / 4, h / 6)
        assertNotNull(move)
        assertEquals(1f, move!!.scale)
        assertTrue("dx ${move.dx}", abs(move.dx - 20) <= 2)
        assertTrue("dy ${move.dy}", abs(move.dy + 10) <= 2)
    }

    @Test
    fun aStepWithAZoomGrowsTheAreaAboutItsCentre() {
        val a = CoverArea(0.4f, 0.4f, 0.6f, 0.6f, 1f, CoverKind.Face)
        val moved = CoverRules.moveBy(a, CoverRules.Step(0.05f, 0f, 1.5f, 0.5f, 0.5f))!!
        assertEquals(0.4f, moved.left, 1e-4f)
        assertEquals(0.7f, moved.right, 1e-4f)
        assertEquals(0.35f, moved.top, 1e-4f)
        assertEquals(0.65f, moved.bottom, 1e-4f)
    }

    @Test
    fun theSearchEndsWhenTheFirstCoversAreNotFound() {
        val t = CoverTracker()
        val cells = IntArray(16 * 16)
        val faces = (0 until 5).map { CoverArea(0.1f, it * 0.18f, 0.3f, it * 0.18f + 0.1f, 1f, CoverKind.Face) }
        t.update(cells, faces, 0L)
        var asked = 0
        assertEquals(5, t.followSteps(giveUpAfter = 2) { asked++.let { null } })
        assertEquals(2, asked)
        // One that is found keeps the search going for the others.
        asked = 0
        assertEquals(4, t.followSteps(giveUpAfter = 2) { if (asked++ == 1) CoverRules.Step(0f, 0.01f) else null })
        assertEquals(5, asked)
    }

    @Test
    fun theTrackerGrowsItsCoverWithAPinch() {
        val t = CoverTracker()
        val cells = IntArray(16 * 16)
        t.update(cells, listOf(CoverArea(0.4f, 0.4f, 0.6f, 0.6f, 1f, CoverKind.Face)), 0L)
        val unknown = t.followSteps { CoverRules.Step(0f, 0f, 2f, 0.5f, 0.5f) }
        assertEquals(0, unknown)
        val c = t.current.single()
        assertEquals(0.3f, c.left, 1e-4f)
        assertEquals(0.7f, c.right, 1e-4f)
    }
}
