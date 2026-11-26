package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceFinderTest {
    @Test fun aTallScreenIsLookedAtInTwoBandsThatCoverItAll() {
        val bands = FaceFinder.bands(360, 800)
        assertEquals(2, bands.size)
        assertEquals(0, bands.first().y)
        assertEquals(800, bands.last().y + bands.last().h)
        // Each band fills the detector's picture at 1.5 times, and the bands overlap so a face on the seam is whole in one.
        assertTrue(bands.all { it.scale == 1.5f && it.w * it.scale <= FaceFinder.INPUT && it.h * it.scale <= FaceFinder.INPUT })
        assertTrue(bands[0].y + bands[0].h > bands[1].y)
    }

    @Test fun aScreenThatFitsIsOneBandAndWholeFitsTheDetector() {
        assertEquals(1, FaceFinder.bands(360, 400).size)
        val whole = FaceFinder.whole(360, 800)
        assertEquals(0.8f, whole.scale, 1e-6f)
        assertTrue(360 * whole.scale <= FaceFinder.INPUT && 800 * whole.scale <= FaceFinder.INPUT)
    }

    @Test fun aWideScreenIsScaledToItsWidth() {
        val bands = FaceFinder.bands(1280, 720)
        assertTrue(bands.all { it.w * it.scale <= FaceFinder.INPUT + 1e-3 && it.h * it.scale <= FaceFinder.INPUT + 1e-3 })
        assertEquals(720, bands.last().y + bands.last().h)
    }

    /** Outputs for a 640 x 640 picture with one confident cell at (row 10, column 20) of the 8-pixel grid. */
    private fun outputs(score: Float): Triple<List<FloatArray>, List<FloatArray>, List<FloatArray>> {
        val cells = FaceFinder.STRIDES.map { (FaceFinder.INPUT / it) * (FaceFinder.INPUT / it) }
        val cls = cells.map { FloatArray(it) }
        val obj = cells.map { FloatArray(it) }
        val box = cells.map { FloatArray(it * 4) }
        val j = 10 * 80 + 20
        cls[0][j] = score
        obj[0][j] = score
        box[0][j * 4] = 0.5f
        box[0][j * 4 + 1] = 0.5f
        // size: e^2 cells of 8 pixels, about 59 pixels
        box[0][j * 4 + 2] = 2f
        box[0][j * 4 + 3] = 2f
        return Triple(cls, obj, box)
    }

    @Test fun aConfidentCellBecomesABoxAtItsPlace() {
        val (cls, obj, box) = outputs(0.9f)
        val faces = FaceFinder.decode(cls, obj, box)
        assertEquals(1, faces.size)
        val f = faces[0]
        assertEquals(0.9f, f.score, 1e-5f)
        // centre = (20.5, 10.5) cells of 8 px
        assertEquals(20.5f * 8, (f.left + f.right) / 2, 1e-3f)
        assertEquals(10.5f * 8, (f.top + f.bottom) / 2, 1e-3f)
        assertEquals(Math.exp(2.0).toFloat() * 8, f.right - f.left, 1e-2f)
    }

    @Test fun theDetectorsPictureIsPaddedToWhatItsGridsNeed() {
        assertEquals(640, FaceFinder.padded(615))
        assertEquals(544, FaceFinder.padded(540))
        assertEquals(288, FaceFinder.padded(288))
        assertEquals(32, FaceFinder.padded(1))
    }

    @Test fun aNarrowPictureHasShorterRowsOfCells() {
        // A 288 wide picture: rows of 36 cells at stride 8, 18 at 16, 9 at 32.
        val cells = FaceFinder.STRIDES.map { (640 / it) * (288 / it) }
        val cls = cells.map { FloatArray(it) }
        val obj = cells.map { FloatArray(it) }
        val box = cells.map { FloatArray(it * 4) }
        val j = 10 * 36 + 20
        cls[0][j] = 0.9f
        obj[0][j] = 0.9f
        val f = FaceFinder.decode(cls, obj, box, width = 288).single()
        // Row 10 of 36 cells, column 20 (not row 3, column 2 of a 640 wide grid): the centre is (20, 10) cells of 8 px.
        assertEquals(20f * 8, (f.left + f.right) / 2, 1e-3f)
        assertEquals(10f * 8, (f.top + f.bottom) / 2, 1e-3f)
    }

    @Test fun cellsUnderTheFloorAreNotFaces() {
        val (cls, obj, box) = outputs(0.4f)
        assertTrue(FaceFinder.decode(cls, obj, box).isEmpty())
    }

    @Test fun twoBoxesOnOneFaceAreOneFace() {
        val a = FaceFinder.Box(100f, 100f, 160f, 160f, 0.9f)
        val b = FaceFinder.Box(104f, 102f, 164f, 162f, 0.8f)
        val far = FaceFinder.Box(300f, 300f, 360f, 360f, 0.7f)
        assertEquals(listOf(a, far), FaceFinder.nms(listOf(b, far, a)))
    }

    @Test fun aBoxInABandComesBackInTheFramesFractions() {
        val region = FaceFinder.Region(x = 0, y = 400, w = 360, h = 400, scale = 1.5f)
        val area = FaceFinder.toAreas(listOf(FaceFinder.Box(150f, 300f, 300f, 450f, 0.9f)), region, 360, 800).single()
        // (150 / 1.5, 300 / 1.5 + 400) = (100, 600) .. (200, 700) of 360 x 800
        assertEquals(100f / 360, area.left, 1e-5f)
        assertEquals(600f / 800, area.top, 1e-5f)
        assertEquals(200f / 360, area.right, 1e-5f)
        assertEquals(700f / 800, area.bottom, 1e-5f)
        assertEquals(CoverKind.Face, area.kind)
    }
}
