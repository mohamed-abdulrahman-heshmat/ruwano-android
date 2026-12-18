package com.ruwano.launcher.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The cover pictures: true averages, a blur that keeps the brightness, and pictures kept where a cover stays. */
class CoverPictureTest {
    private fun gray(v: Int) = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    private fun level(c: Int) = c and 0xFF

    @Test
    fun everySourcePixelBelongsToOneOutputPixel() {
        for (len in 2..40) {
            for (outLen in 1..len) {
                assertEquals(0, CoverPicture.start(0, len, outLen))
                assertEquals(len, CoverPicture.start(outLen, len, outLen))
                for (i in 0 until outLen) {
                    val rows = CoverPicture.start(i + 1, len, outLen) - CoverPicture.start(i, len, outLen)
                    assertTrue(rows >= 1)
                    assertTrue(rows <= CoverPicture.bandRows(len, outLen))
                }
            }
        }
    }

    @Test
    fun aBlockIsTheAverageOfAllItsPixelsNotOneOfThem() {
        // One bright pixel in a dark 4 x 4 block: sampling could show it whole or miss it; the average shows a sixteenth.
        val px = IntArray(16) { gray(0) }
        px[5] = gray(255)
        val out = CoverPicture.shrink(px, 4, 4, 1, 1)
        assertEquals(16, level(out[0]))
        assertEquals(0xFF, out[0] ushr 24)
    }

    @Test
    fun shrinkingAveragesEachBlock() {
        // A 4 x 2 picture: left half 10 and 30, right half 200 and 220.
        val px = intArrayOf(gray(10), gray(30), gray(200), gray(220), gray(30), gray(10), gray(220), gray(200))
        val out = CoverPicture.shrink(px, 4, 2, 2, 1)
        assertArrayEquals(intArrayOf(gray(20), gray(210)), out)
    }

    @Test
    fun theAverageIsRoundedNotCutDown() {
        val px = intArrayOf(gray(0), gray(1), gray(1), gray(1))
        assertEquals(1, level(CoverPicture.shrink(px, 4, 1, 1, 1)[0]))
    }

    @Test
    fun aFlatPictureStaysTheSameThroughTheBlur() {
        val px = IntArray(12 * 9) { gray(137) }
        CoverPicture.blur(px, 12, 9, 2)
        assertTrue(px.all { it == gray(137) })
    }

    @Test
    fun blurringAgainAndAgainDoesNotDarkenThePicture() {
        // Cut down at every step, a picture blurred many times went darker each time (most of a step a time).
        val w = 16
        val h = 16
        val px = IntArray(w * h) { i -> gray((i * 37 + (i / w) * 11) % 200 + 20) }
        val before = px.sumOf { level(it) }.toDouble() / px.size
        repeat(20) { CoverPicture.blur(px, w, h, 2) }
        val after = px.sumOf { level(it) }.toDouble() / px.size
        assertTrue("before $before, after $after", kotlin.math.abs(after - before) < 3.0)
    }

    @Test
    fun theBlurSpreadsABrightPointAndKeepsItsLight() {
        val w = 15
        val h = 15
        val px = IntArray(w * h) { gray(0) }
        px[7 * w + 7] = gray(255)
        CoverPicture.blur(px, w, h, 2)
        assertTrue("the point is no longer bright", level(px[7 * w + 7]) < 32)
        assertTrue("its neighbours got some of it", level(px[7 * w + 9]) > 0)
        assertTrue("alpha stays", px.all { it ushr 24 == 0xFF })
    }

    @Test
    fun aCoverThatStayedKeepsItsPicture() {
        val before = listOf(PictureCut(10, 10, 40, 50), PictureCut(100, 200, 30, 30))
        assertEquals(1, CoverPicture.reusable(before, PictureCut(100, 200, 30, 30)))
        assertEquals(0, CoverPicture.reusable(before, PictureCut(10, 10, 40, 50)))
    }

    @Test
    fun aCoverThatMovedWithItsFaceKeepsItsPicture() {
        val before = listOf(PictureCut(10, 100, 40, 50))
        // Scrolled up by 12 frame pixels and a pixel narrower from rounding.
        assertEquals(0, CoverPicture.reusable(before, PictureCut(10, 88, 39, 50)))
    }

    @Test
    fun aNewOrResizedCoverGetsANewPicture() {
        val before = listOf(PictureCut(10, 100, 40, 50), null)
        // Far away: nothing overlaps.
        assertEquals(-1, CoverPicture.reusable(before, PictureCut(200, 300, 40, 50)))
        // Same place, much larger (a whole person now): cut again.
        assertEquals(-1, CoverPicture.reusable(before, PictureCut(10, 100, 80, 120)))
        assertEquals(-1, CoverPicture.reusable(emptyList(), PictureCut(10, 100, 40, 50)))
    }

    @Test
    fun theCoverThatOverlapsMostIsKept() {
        val before = listOf(PictureCut(0, 0, 40, 40), PictureCut(30, 0, 40, 40))
        assertEquals(1, CoverPicture.reusable(before, PictureCut(28, 0, 40, 40)))
    }

    @Test
    fun aCoverThatKeepsGrowingGetsANewPictureOnceItHasGrownEnough() {
        val made = PictureCut(10, 10, 40, 40)
        var remembered = made
        var kept = 0
        for (step in 1..5) {
            val now = PictureCut(10, 10, 40 + step, 40 + step)
            if (CoverPicture.reusable(listOf(remembered), now) < 0) break
            kept++
            remembered = CoverPicture.kept(now, remembered)
        }
        assertEquals("kept while within the slack of the size it was made at", CoverPicture.SIZE_SLACK, kept)
        assertEquals(PictureCut(10, 10, 40, 40), remembered)
    }
}
