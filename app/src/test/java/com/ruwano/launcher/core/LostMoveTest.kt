package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LostMoveTest {
    private val lost = LostMove()

    private fun saw(fromMs: Int, toMs: Int, moved: Boolean = true, measured: Boolean = false) =
        lost.saw(fromMs * MS, toMs * MS, moved, measured)

    @Test fun `a first report whose move nobody measured was missed, once`() {
        saw(0, 100, moved = false)
        assertFalse(lost.missed(150 * MS))
        saw(100, 200)
        assertTrue(lost.missed(150 * MS))
        assertFalse(lost.missed(150 * MS))
    }

    @Test fun `a move the pixels measured was not missed`() {
        saw(100, 200, measured = true)
        saw(200, 300, measured = true)
        saw(301, 400)
        assertFalse(lost.missed(150 * MS))
    }

    @Test fun `a move the pixels measured only the start of was missed`() {
        saw(100, 200, measured = true)
        assertFalse(lost.missed(190 * MS))
        saw(200, 300)
        assertTrue(lost.missed(190 * MS))
    }

    @Test fun `the screen can show the move after the report, and the report can come after the frame`() {
        saw(100, 200, moved = false)
        assertFalse(lost.missed(150 * MS))
        saw(200, 300)
        saw(300, 400, measured = true)
        assertTrue(lost.missed(150 * MS))
    }

    @Test fun `a list that moved while the page stood still is let go`() {
        for (i in 0 until 8) saw(i * 100, i * 100 + 100, moved = false)
        assertFalse(lost.missed(150 * MS))
        saw(800, 900)
        assertFalse(lost.missed(150 * MS))
        assertFalse(lost.missed(0L))
    }

    @Test fun `the first place of a list is a move nobody can tell`() {
        val places = ScrollPlaces()
        fun at(place: Int, app: String = "app") = places.moved(ScrollPlaces.Report(app, false, -1, place, 798, 6), 2f, 1600)
        assertEquals(0, at(60))
        assertTrue(places.lost)
        assertEquals(20, at(70))
        assertFalse(places.lost)
        at(5, app = "other")
        assertTrue(places.lost)
    }

    @Test fun `a carried cover on a photo that has its own cover now goes`() {
        val tracker = CoverTracker()
        val cells = IntArray(256) { 200 }
        fun face(top: Float, carried: Boolean = false, photo: Extent? = null) =
            CoverArea(0.2f, top, 0.3f, top + 0.06f, 0.9f, CoverKind.Face, photo = photo, carried = carried)
        tracker.update(cells, listOf(face(0.40f)), 0)
        tracker.shift(-0.06f)
        // Found lower in the same photo: the two boxes hardly touch, the photo holds both.
        val now = face(0.515f, photo = Extent(0.06f, 0.45f, 0.46f, 0.60f))
        assertEquals(listOf(now), tracker.update(cells, listOf(now), 100))
        // A face beside the photo keeps its cover.
        tracker.reset()
        tracker.update(cells, listOf(face(0.70f)), 0)
        tracker.shift(-0.01f)
        assertEquals(2, tracker.update(cells, listOf(now), 100).size)
    }

    @Test fun `a second cover from a fast scroll goes, the photo's own stays`() {
        val tracker = CoverTracker()
        val cells = IntArray(256) { 200 }
        fun face(top: Float, guessed: Boolean) = CoverArea(
            0.2f, top, 0.3f, top + 0.06f, 0.9f, CoverKind.Face, photo = Extent(0.06f, top - 0.01f, 0.46f, top + 0.11f, 255, 255), guessed = guessed,
        )
        val own = face(0.32f, guessed = false)
        val second = face(0.40f, guessed = true)
        val far = face(0.60f, guessed = true)
        tracker.update(cells, listOf(own, second, far), 0)
        assertEquals(listOf(second to null), tracker.settle { CoverTracker.Place(0f, seen = false) })
        assertEquals(listOf(own, far), tracker.update(cells, emptyList(), 100))
        // One that is a little off moves to its photo.
        assertEquals(1, tracker.settle { CoverTracker.Place(if (it.top > 0.5f) 0.02f else 0f, seen = true) }.size)
        assertEquals(0.62f, tracker.current.last().top, 1e-4f)
    }

    private companion object {
        const val MS = 1_000_000L
    }
}
