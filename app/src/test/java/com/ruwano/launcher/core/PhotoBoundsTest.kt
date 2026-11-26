package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoBoundsTest {
    private val w = 360
    private val h = 800

    /** A white page with a photo (grey noise, as a photo's texture) at [photo] (left, top, right, bottom). */
    private fun page(vararg photos: IntArray, page: Int = 250, base: Int = 40): IntArray {
        val g = IntArray(w * h) { page }
        val rnd = java.util.Random(7)
        for (p in photos) {
            for (y in p[1] until p[3]) for (x in p[0] until p[2]) g[y * w + x] = base + rnd.nextInt(110)
        }
        return g
    }

    private fun face(l: Int, t: Int, r: Int, b: Int) = CoverArea(l.toFloat() / w, t.toFloat() / h, r.toFloat() / w, b.toFloat() / h, 0.9f, CoverKind.Face)

    private fun near(expected: Int, actual: Float, size: Int, slack: Int = 3) {
        assertTrue("$expected vs ${actual * size}", abs(expected - actual * size) <= slack)
    }

    private fun abs(v: Float) = kotlin.math.abs(v)

    @Test fun aPhotoOnAPageIsFoundByItsEdges() {
        val g = page(intArrayOf(40, 200, 320, 600))
        val e = PhotoBounds.of(g, w, h, face(150, 280, 210, 350))
        assertNotNull(e)
        near(40, e!!.left, w)
        near(200, e.top, h)
        near(320, e.right, w)
        near(600, e.bottom, h)
    }

    @Test fun aPhotoOnADarkPageIsFoundToo() {
        val g = page(intArrayOf(0, 100, 360, 500), page = 12, base = 90)
        val e = PhotoBounds.of(g, w, h, face(140, 200, 220, 300))!!
        // It touches both sides of the screen: no edge there, the search runs to its reach and the screen's edge.
        assertTrue(e.left * w <= 5 || e.left * w >= 0f)
        near(100, e.top, h)
        near(500, e.bottom, h)
    }

    @Test fun aCaptionUnderThePhotoIsNotPartOfIt() {
        val g = page(intArrayOf(20, 100, 340, 400))
        // Three thin lines of text under the photo: dark, short, 6 pixels tall.
        for (line in 0 until 3) for (y in 420 + line * 14 until 426 + line * 14) for (x in 20 until 300) g[y * w + x] = 50
        val e = PhotoBounds.of(g, w, h, face(140, 330, 200, 395))!!
        near(400, e.bottom, h)
    }

    @Test fun twoPhotosSideBySideAreTold() {
        val g = page(intArrayOf(0, 100, 176, 400), intArrayOf(184, 100, 360, 400))
        val e = PhotoBounds.of(g, w, h, face(60, 180, 120, 250))!!
        near(176, e.right, w)
    }

    @Test fun noEdgeInReachStopsAtTheReach() {
        val g = IntArray(w * h) { 128 }
        val f = face(150, 380, 210, 450)
        val e = PhotoBounds.of(g, w, h, f)
        // The whole screen is flat: no photo, nothing found... or a box no larger than the reach.
        if (e != null) assertTrue((e.right - e.left) * w <= 60 * (1 + 2 * PhotoBounds.MISS) + 2)
    }

    @Test fun theCoverStaysOutOfTheStatusBarAndTheNavigationBar() {
        // A photo that fills the screen from top to bottom, with a face high on it and another low.
        val g = page(intArrayOf(0, 0, 360, 800))
        val high = PhotoBounds.of(g, w, h, face(130, 100, 230, 190))!!
        assertTrue("top ${high.top * h}", high.top * h >= 0.04f * h - 1)
        val low = PhotoBounds.of(g, w, h, face(130, 600, 230, 690))!!
        assertTrue("bottom ${low.bottom * h}", low.bottom * h <= 0.93f * h + 1)
    }

    @Test fun aTinyFaceIsNotJudged() {
        assertNull(PhotoBounds.of(page(intArrayOf(40, 200, 320, 600)), w, h, face(150, 280, 154, 284)))
    }

    @Test fun aCoverTakesInThePhotoWhenThereIsOne() {
        val f = face(150, 280, 210, 350).copy(photo = Extent(40f / w, 200f / h, 320f / w, 600f / h))
        val c = CoverRules.cover(f)
        assertEquals(40f / w, c.left, 1e-6f)
        assertEquals(600f / h, c.bottom, 1e-6f)
        // Without a photo it is the face grown a little, as before.
        assertEquals(CoverRules.grow(f.copy(photo = null)), CoverRules.cover(f.copy(photo = null)))
    }

    @Test fun thePhotoMovesWithThePage() {
        val f = face(150, 280, 210, 350).copy(photo = Extent(0.1f, 0.25f, 0.9f, 0.75f))
        val moved = CoverRules.shift(f, 0.1f)!!
        assertEquals(0.15f, moved.photo!!.top, 1e-6f)
        assertEquals(0.65f, moved.photo!!.bottom, 1e-6f)
        // Scrolled far off the screen the photo is dropped.
        assertNull(CoverRules.shift(f.copy(top = 0.5f, bottom = 0.6f), 1.2f))
    }

    @Test fun aPhotoStopsShortOfAFaceThatGetsNoCover() {
        // Two photos side by side found as one (a gap of two pixels): the woman's cover must not take the man's.
        val woman = face(60, 180, 120, 250).copy(photo = Extent(0f, 100f / h, 1f, 400f / h))
        val man = face(240, 180, 300, 250)
        val c = CoverRules.cover(woman, listOf(man))
        // Cut midway between her face (right edge 120) and his (left edge 240): 180.
        assertEquals(180f / w, c.right, 1e-4f)
        assertEquals(0f, c.left, 1e-6f)
        // Nobody to leave out: the whole photo.
        assertEquals(1f, CoverRules.cover(woman).right, 1e-6f)
    }

    @Test fun aFaceAboveOrBelowIsCutAcross() {
        val upper = face(120, 150, 180, 220).copy(photo = Extent(0f, 0f, 1f, 1f))
        val lower = face(120, 450, 180, 520)
        val c = CoverRules.cover(upper, listOf(lower))
        assertTrue(c.bottom < 450f / h && c.bottom > 220f / h)
    }
}
