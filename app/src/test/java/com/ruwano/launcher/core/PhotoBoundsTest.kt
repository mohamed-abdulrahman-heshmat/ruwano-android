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

    /** Cards of a white page, each with a light photo (a wall of 224) of a person in a white shirt with a dark tie. */
    private fun cards(vararg tops: Int): IntArray {
        val g = IntArray(w * h) { 255 }
        fun fill(l: Int, t: Int, r: Int, b: Int, grey: Int) {
            for (y in t until minOf(b, h)) for (x in l until r) g[y * w + x] = grey
        }
        for (t in tops) {
            fill(22, t, 167, t + 94, 224)
            fill(76, t + 4, 115, t + 60, 120)
            fill(45, t + 62, 145, t + 94, 245)
            fill(90, t + 62, 98, t + 94, 30)
            // The name under the photo and the button under it.
            for (x in 60 until 150 step 3) fill(x, t + 104, x + 1, t + 112, 60)
            fill(22, t + 157, 167, t + 190, 243)
        }
        return g
    }

    @Test fun aLightPhotoOnAWhiteCardEndsAtItsOwnEdges() {
        // The owner's phone, 2026-12-22: the cover of the middle photo took in the cards above and below it.
        val e = PhotoBounds.of(cards(150, 372, 594), w, h, face(76, 376, 115, 432))!!
        near(22, e.left, w)
        near(372, e.top, h)
        near(167, e.right, w)
        near(466, e.bottom, h)
    }

    @Test fun aHeadThatBeginsAboveItsPhotoDoesNotReachTheCardAbove() {
        // The owner's phone, 2026-12-22: the box of a head at the very top of the photo began a little above it.
        for (above in listOf(0, 3, 8)) {
            val e = PhotoBounds.of(cards(150, 372, 594), w, h, face(76, 372 - above, 115, 432))!!
            near(372, e.top, h)
            near(466, e.bottom, h)
        }
    }

    @Test fun aPhotoEndsAtACoverThatHidesItsEdge() {
        // An old cover, 26 pixels too high, over the top of the photo and the button above it.
        val g = cards(150, 372, 594)
        for (y in 300 until 376) for (x in 22 until 167) g[y * w + x] = if ((x / 18 + y / 18) % 2 == 0) 120 else 140
        val old = CoverArea(22f / w, 300f / h, 167f / w, 376f / h, 0.9f, CoverKind.Face)
        val e = PhotoBounds.of(g, w, h, face(76, 380, 115, 432), listOf(old))!!
        near(376, e.top, h)
        near(466, e.bottom, h)
        assertEquals(PhotoBounds.UNDER, e.above)
        assertEquals(255, e.below)
    }

    @Test fun aPhotoHalfUnderTheTabsKeepsItsOwnSides() {
        val g = cards(638)
        // The app's tabs from row 692 on, with a sign under the photo.
        for (y in 692 until h) for (x in 0 until w) g[y * w + x] = if (y in 705..720 && x in 90..104) 90 else 255
        val e = PhotoBounds.of(g, w, h, face(74, 650, 117, 722))!!
        near(22, e.left, w)
        near(167, e.right, w)
    }

    @Test fun aCoverBesideItsPhotoAfterAScrollFindsTheWayBack() {
        val grey = cards(150, 372, 594)
        val argb = IntArray(grey.size) { val v = grey[it]; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
        val f = face(76, 376, 115, 432)
        val found = f.copy(photo = PhotoBounds.of(grey, w, h, f))
        assertEquals(255, found.photo!!.above)
        assertEquals(255, found.photo!!.below)
        fun place(by: Int, others: List<CoverArea> = emptyList(), from: Float = 0f) =
            PhotoBounds.beside(argb, w, h, CoverRules.shift(found, by.toFloat() / h)!!, others, from, 1f)
        fun beside(by: Int) = place(by).by
        // Where it belongs, or a pixel or two off.
        assertEquals(0, beside(0))
        assertEquals(0, beside(2))
        // The owner's phone, 2026-12-22: 19 and 53 pixels too low (below 0), and 53 too high. At 40, 53 and -60 the button of a
        // card is beside the other edge of the cover, and that does not hide the way back.
        for (by in listOf(-60, -53, -19, 40, 53, 60)) assertEquals("$by", by.toFloat(), beside(by)!!.toFloat(), 2f)
        // The rim of a photo as pale as that: 4 pixels off is moved back, not taken down.
        for (by in listOf(3, 4, 6, 8)) assertEquals("$by", by.toFloat(), beside(by)!!.toFloat(), 4f)
        // Too high, and only the white shirt sticks out below: a card's button is as pale, so the way back is not known.
        assertEquals(null, beside(19))
        // The side that shows the photo is under another cover, or under the app's title: nothing can be said.
        assertEquals(0, place(-53, listOf(CoverRules.cover(found))).by)
        assertEquals(0, place(-53, from = 0.55f).by)
        // Right and seen to be right is not the same as nobody can tell.
        assertEquals(PhotoBounds.Place(0, seen = true), place(0))
        assertEquals(PhotoBounds.Place(0, seen = false), place(0, from = 0.9f))
    }

    @Test fun anEdgeThatWasUnderACoverIsFoundWhenThePageStandsStill() {
        // The photo is 372..466. Found with its top, or both its ends, under covers that are gone now.
        val grey = cards(150, 372, 594)
        val argb = argb(grey)
        val f = face(76, 390, 115, 432)
        val sides = PhotoBounds.of(grey, w, h, f)!!
        fun place(top: Int, bottom: Int, above: Int, below: Int, by: Int = 0): PhotoBounds.Place {
            val a = f.copy(photo = sides.copy(top = top.toFloat() / h, bottom = bottom.toFloat() / h, above = above, below = below))
            return PhotoBounds.beside(argb, w, h, CoverRules.shift(a, by.toFloat() / h)!!, emptyList(), 0f, 1f, page = 255)
        }
        val top = place(385, 466, PhotoBounds.UNDER, 255)
        assertEquals(0, top.by)
        near(372, top.photo!!.top, h)
        near(466, top.photo!!.bottom, h)
        // Below, only the white shirt sticks out: it could be a button, so that edge stays unknown.
        val both = place(385, 440, PhotoBounds.UNDER, PhotoBounds.UNDER)
        near(372, both.photo!!.top, h)
        assertEquals(listOf(255, PhotoBounds.UNDER), both.photo!!.let { listOf(it.above, it.below) })
        // 40 pixels too high as well: the edge that was seen says so, and the cover and the photo move down by that.
        val high = place(385, 466, PhotoBounds.UNDER, 255, by = 40)
        assertEquals(40f, high.by!!.toFloat(), 3f)
        // It ends at the photo: nothing to add, and it is known now.
        val right = sides.copy(top = 372f / h, bottom = 466f / h, above = 255, below = 255)
        assertEquals(PhotoBounds.Place(0, seen = true, photo = right), place(372, 466, PhotoBounds.UNDER, 255))
    }

    private fun argb(g: IntArray) = IntArray(g.size) { val v = g[it]; (0xFF shl 24) or (v shl 16) or (v shl 8) or v }

    @Test fun aSmallRoundPictureIsTakenWithoutTheNameAndThePicturesAroundIt() {
        for (page in listOf(255, 18)) {
            val g = IntArray(w * h) { page }
            val rnd = java.util.Random(3)
            // Pictures of 48 pixels one under the other, each with a name beside it.
            for (row in 0..5) {
                val cy = 124 + row * 62
                val round = (0 until 48 * 48).filter { (it % 48 - 24) * (it % 48 - 24) + (it / 48 - 24) * (it / 48 - 24) < 24 * 24 }
                for (i in round) g[(cy - 24 + i / 48) * w + 16 + i % 48] = 70 + rnd.nextInt(90)
                for (y in cy - 10 until cy - 2) for (x in 78 until 220 step 3) g[y * w + x] = 128
            }
            val e = PhotoBounds.of(g, w, h, face(28, 296, 53, 326))!!
            near(16, e.left, w)
            near(286, e.top, h)
            near(64, e.right, w)
            near(334, e.bottom, h)
        }
    }

    @Test fun aWallBehindTheHeadThatIsNotThePagesGreyDoesNotEndASmallPicture() {
        // A picture of 40 x 50 with a flat wall, and a shirt that goes down to its end: the wall is not the page.
        val g = IntArray(w * h) { 255 }
        for (y in 300 until 350) for (x in 60 until 100) g[y * w + x] = 200
        for (y in 306 until 330) for (x in 70 until 90) g[y * w + x] = 90 + (x * 7 + y * 5) % 40
        for (y in 330 until 350) for (x in 64 until 96) g[y * w + x] = 40 + (x * 3 + y) % 30
        val e = PhotoBounds.of(g, w, h, face(68, 304, 92, 333))!!
        near(60, e.left, w)
        near(300, e.top, h)
        near(100, e.right, w)
        near(350, e.bottom, h)
    }

    @Test fun theButtonOfTheCardAboveIsNotThePage() {
        // The cover of a head at the very top of its photo ends on the button above, of 243: the page around the photo is 255.
        val e = PhotoBounds.of(cards(150, 372, 594), w, h, face(60, 366, 130, 440))!!
        near(372, e.top, h)
        assertEquals(255, e.page)
        // Cut off below, its rest ends at the page, and not at its own button.
        val argb = argb(cards(150, 372, 594))
        val half = face(60, 366, 130, 410).copy(photo = e.copy(bottom = 410f / h, above = 243, below = PhotoBounds.CUT))
        near(466, PhotoBounds.rest(argb, w, h, half, emptyList(), 0f, 1f)!!.bottom, h)
    }

    @Test fun aPaleWallInASmallPictureIsNotThePage() {
        // Pictures of 50 pixels with a wall of 244 all around the head, one under the other on a white page.
        val g = IntArray(w * h) { 255 }
        for (top in listOf(180, 260, 340, 420, 500)) {
            for (y in top until top + 50) for (x in 20 until 70) g[y * w + x] = 244
            for (y in top + 8 until top + 42) for (x in 32 until 58) g[y * w + x] = 90 + (x * 7 + y * 5) % 60
        }
        val e = PhotoBounds.of(g, w, h, face(32, 348, 58, 382))!!
        near(20, e.left, w)
        near(340, e.top, h)
        near(70, e.right, w)
        near(390, e.bottom, h)
    }

    @Test fun aPhotoThatTheScreensEdgeCutOffTakesInWhatAScrollBrings() {
        // 200 x 220, and only its upper 100 rows are on the screen; the page goes up by [by] after that.
        val long = page(intArrayOf(40, 700, 240, 800))
        fun after(by: Int) = argb(page(intArrayOf(40, 700 - by, 240, minOf(h, 920 - by))))
        val f = face(100, 745, 160, 800)
        val cut = PhotoBounds.of(long, w, h, f)!!
        near(700, cut.top, h)
        assertEquals(PhotoBounds.CUT, cut.below)
        fun moved(by: Int) = CoverRules.shift(f.copy(photo = cut), by.toFloat() / h)!!
        // Another part of it: still cut off.
        val part = PhotoBounds.rest(after(60), w, h, moved(60), emptyList(), 0f, 1f)!!
        near(640, part.top, h)
        near(h, part.bottom, h)
        assertEquals(PhotoBounds.CUT, part.below)
        // All of it.
        val all = PhotoBounds.rest(after(300), w, h, moved(300), emptyList(), 0f, 1f)!!
        near(400, all.top, h)
        near(620, all.bottom, h)
        assertEquals(250, all.below)
        assertEquals(all, PhotoBounds.beside(after(300), w, h, moved(300), emptyList(), 0f, 1f).photo)
        // Also when neither end was seen, the upper one being under a cover then: the page beside the photo tells.
        val old = CoverArea(40f / w, 640f / h, 240f / w, 720f / h, 0.9f, CoverKind.Face)
        val middle = PhotoBounds.of(long, w, h, f, listOf(old))!!
        assertEquals(listOf(PhotoBounds.UNDER, PhotoBounds.CUT, 250), listOf(middle.above, middle.below, middle.page))
        val both = PhotoBounds.rest(after(300), w, h, CoverRules.shift(f.copy(photo = middle), 300f / h)!!, emptyList(), 0f, 1f)!!
        near(400, both.top, h)
        near(620, both.bottom, h)
        // Nothing more once it is known, nor where another cover hides it.
        assertNull(PhotoBounds.rest(after(300), w, h, moved(300).copy(photo = all), emptyList(), 0f, 1f))
        assertNull(PhotoBounds.rest(after(300), w, h, moved(300), listOf(face(40, 498, 240, 640)), 0f, 1f))
    }

    @Test fun aPlainWallBehindTheHeadIsNotThePage() {
        // A photo of 280 x 400 with one flat wall all around the head and the shoulders: the wall is part of it.
        val g = IntArray(w * h) { 255 }
        for (y in 200 until 600) for (x in 40 until 320) g[y * w + x] = 200
        for (y in 280 until 350) for (x in 150 until 210) g[y * w + x] = 120
        for (y in 350 until 600) for (x in 180 - (y - 350) / 2 until 180 + (y - 350) / 2) if (x in 40 until 320) g[y * w + x] = 60
        val e = PhotoBounds.of(g, w, h, face(150, 280, 210, 350))!!
        near(40, e.left, w)
        near(200, e.top, h)
        near(320, e.right, w)
        near(600, e.bottom, h)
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

    private val wide = face(150, 280, 180, 315).copy(photo = Extent(0f, 200f / h, 1f, 600f / h))
    private fun looked(f: CoverArea, vararg hints: CoverArea) = CoverRules.alone(listOf(f), hints.toList()) { true }.single()
    private fun person(l: Int, t: Int, r: Int, b: Int) = face(l, t, r, b).copy(score = 0.2f, kind = CoverKind.Person)

    @Test fun aPhotoWithNobodyElseIsCoveredWhereThePersonIs() {
        val c = CoverRules.cover(looked(wide, person(120, 270, 210, 600)))
        // Two faces of 30 to each side of the middle (165), over the whole height of the photo.
        assertEquals(105f / w, c.left, 1e-4f)
        assertEquals(225f / w, c.right, 1e-4f)
        assertEquals(200f / h, c.top, 1e-4f)
        assertEquals(600f / h, c.bottom, 1e-4f)
        // With "Face only": the face and a third of it around it.
        val small = CoverRules.cover(looked(wide).copy(faceOnly = true))
        assertTrue(small.width < 60f / w && small.bottom < 340f / h && small.top < 280f / h && small.left < 150f / w)
    }

    @Test fun aSignOfSomebodyElseKeepsTheWholePhotoCovered() {
        for (hint in listOf(person(260, 300, 340, 600), face(280, 300, 300, 325).copy(score = 0.3f))) {
            val f = looked(wide, person(120, 270, 210, 600), hint)
            assertEquals(CoverRules.photoCover(f), CoverRules.cover(f))
            assertEquals(CoverRules.photoCover(f).width, CoverRules.cover(f.copy(faceOnly = true)).width, 1e-6f)
        }
        // In the photo below it, somebody is somebody else's matter.
        assertTrue(CoverRules.cover(looked(wide, person(260, 650, 340, 790))).width < 0.5f)
    }

    @Test fun theWholePhotoIsCoveredWhileNobodyLookedOrThePageMoves() {
        assertEquals(1f, CoverRules.cover(wide).width, 1e-6f)
        val near = CoverRules.alone(listOf(wide), emptyList()) { false }.single()
        assertEquals(1f, CoverRules.cover(near).width, 1e-6f)
        assertEquals(1f, CoverRules.cover(looked(wide).copy(guessed = true)).width, 1e-6f)
        // More of the photo came into view: nobody looked there yet. Scrolled as it is, nothing changes.
        val f = looked(wide)
        assertEquals(1f, CoverRules.cover(f.copy(photo = f.photo!!.copy(bottom = 700f / h))).width, 1e-6f)
        assertEquals(CoverRules.cover(f).width, CoverRules.cover(CoverRules.shift(f, 0.1f)!!).width, 1e-5f)
    }

    @Test fun theCoverDoesNotJumpBetweenLooks() {
        val tracker = CoverTracker()
        val cells = IntArray(FrameCells.GRID * FrameCells.GRID)
        fun shown(f: CoverArea, at: Long) = CoverRules.cover(tracker.update(cells, listOf(f), at).first()).width
        assertEquals(1f, shown(wide, 0), 1e-6f)
        assertTrue(shown(looked(wide), 1000) < 0.5f)
        // A quick look found the face again and did not look for people.
        assertTrue(shown(wide, 2000) < 0.5f)
        // Somebody was seen: that stays, also when the next look misses them.
        assertEquals(1f, shown(looked(wide, person(260, 300, 340, 600)), 3000), 1e-6f)
        assertEquals(1f, shown(looked(wide), 4000), 1e-6f)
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

    @Test fun aPhotoWithNoEndInSightStopsAtTheNextOne() {
        // A list of profile pictures: the end of the first was not seen (a see-through bar over it), the next two were seen whole.
        val woman = face(25, 56, 72, 120).copy(photo = Extent(0f, 33f / h, 90f / w, 236f / h, above = 100, below = -1))
        val man = face(20, 136, 68, 192).copy(photo = Extent(16f / w, 134f / h, 72f / w, 192f / h, above = 255, below = 255))
        val next = face(20, 212, 68, 266).copy(photo = Extent(16f / w, 209f / h, 72f / w, 266f / h, above = 255, below = 255))
        val (a, b, c) = CoverRules.photosApart(listOf(woman, man, next))
        assertEquals(134f / h, a.photo!!.bottom, 1e-6f)
        assertEquals(33f / h, a.photo!!.top, 1e-6f)
        assertEquals("what was seen whole stays", listOf(man, next), listOf(b, c))
        // The same upwards.
        val last = face(20, 288, 68, 342).copy(photo = Extent(16f / w, 180f / h, 72f / w, 400f / h, above = -1, below = 255))
        assertEquals(266f / h, CoverRules.photosApart(listOf(man, next, last)).last().photo!!.top, 1e-6f)
    }

    @Test fun aPhotoIsNotCutForOneBesideItOrOneOnlyGuessed() {
        val woman = face(25, 56, 72, 120).copy(photo = Extent(0f, 33f / h, 90f / w, 236f / h, above = 100, below = -1))
        val beside = face(220, 136, 268, 192).copy(photo = Extent(216f / w, 134f / h, 272f / w, 192f / h, above = 255, below = 255))
        // Two people in one picture whose edges were not seen: neither photo was seen to begin, so both stay whole.
        val guessed = face(20, 136, 68, 192).copy(photo = Extent(0f, 33f / h, 90f / w, 300f / h))
        // The end of the picture was seen: a second frame inside it is part of it.
        val whole = woman.copy(photo = woman.photo!!.copy(below = 255))
        val inIt = face(20, 136, 68, 192).copy(photo = Extent(16f / w, 134f / h, 72f / w, 192f / h, above = 180, below = 180))
        for (faces in listOf(listOf(woman, beside), listOf(woman, guessed), listOf(whole, inIt), listOf(woman, face(20, 136, 68, 192)))) {
            assertEquals(faces, CoverRules.photosApart(faces))
        }
    }
}
