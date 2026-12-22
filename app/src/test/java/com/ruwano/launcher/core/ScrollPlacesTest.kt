package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollPlacesTest {
    private val places = ScrollPlaces()

    private fun flutter(place: Int, furthest: Int = 798, items: Int = 6, app: String = "app") =
        places.moved(ScrollPlaces.Report(app, named = false, delta = -1, place = place, furthest = furthest, items = items), 2f, 1600)

    private fun named(delta: Int, place: Int) =
        places.moved(ScrollPlaces.Report("app", named = true, delta = delta, place = place, furthest = 5000, items = 9), 2f, 1600)

    @Test
    fun `a true move of one pixel back is told from the last place, not from one long ago`() {
        assertEquals(0, named(-1, 100))
        assertEquals(800, named(800, 900))
        assertEquals(-1, named(-1, 899))
    }

    @Test
    fun `after a reset the first report is compared with nothing`() {
        flutter(100)
        places.reset()
        assertEquals(0, flutter(600))
        assertEquals(4, flutter(602))
    }

    @Test
    fun `a move to the side is told from a move up or down`() {
        assertTrue(places.across("app", delta = 40, place = 0))
        assertFalse(places.across("app", delta = 0, place = 0))
        // Vertical lists of Flutter and of web pages: no distance, and no place across or always the same one.
        assertFalse(places.across("app", delta = -1, place = -1))
        assertFalse(places.across("app", delta = -1, place = 0))
        assertTrue(places.across("app", delta = -1, place = 360))
        assertFalse(places.across("app", delta = -1, place = 360))
        assertFalse(places.across("other", delta = -1, place = 0))
    }

    @Test
    fun `a flutter list moves by the difference of its places, in screen pixels`() {
        assertEquals(0, flutter(87))
        assertEquals(20, flutter(97))
        assertEquals(4, flutter(99))
        assertEquals(-24, flutter(87))
        assertEquals(0, flutter(87))
    }

    @Test
    fun `the distance is used as it is when the app gives one`() {
        assertEquals(120, named(120, 0))
        assertEquals(-40, named(-40, 700))
    }

    @Test
    fun `minus one is a distance for a list that never says where it is`() {
        assertEquals(30, named(30, 0))
        assertEquals(-1, named(-1, 0))
        assertEquals(-1, named(-1, 0))
    }

    @Test
    fun `a web page moves by its places in pixels`() {
        assertEquals(0, named(-1, 300))
        assertEquals(150, named(-1, 450))
        assertEquals(-450, named(-1, 0))
    }

    @Test
    fun `another list, another app and a jump are no move`() {
        flutter(100)
        assertEquals(0, flutter(500, furthest = 300, items = 2))
        assertEquals(0, flutter(700, furthest = 300, items = 2, app = "other"))
        flutter(0, app = "other")
        assertEquals(0, flutter(5000, app = "other"))
    }

    @Test
    fun `a list that loads more is the same list`() {
        flutter(100)
        assertEquals(40, flutter(120, furthest = 1600))
        assertEquals(40, flutter(140, furthest = 1600, items = 12))
    }

    @Test
    fun `a report without any number is no move`() {
        assertEquals(0, places.moved(ScrollPlaces.Report("app", named = true, delta = -1, place = -1, furthest = -1, items = -1), 2f, 1600))
    }

    @Test
    fun `the follow search ends when its time is up`() {
        val w = 160
        val h = 320
        val rnd = java.util.Random(5)
        val before = IntArray(w * h) { rnd.nextInt(0x1000000) or (0xFF shl 24) }
        val after = IntArray(w * h) { rnd.nextInt(0x1000000) or (0xFF shl 24) }
        val area = CoverArea(0.3f, 0.3f, 0.6f, 0.5f, 0.9f, CoverKind.Face)
        var asked = 0
        assertNull(CoverFollow.track(before, after, w, h, area, listOf(area), 40, 50) { ++asked > 3 })
        assertEquals(4, asked)
    }
}
