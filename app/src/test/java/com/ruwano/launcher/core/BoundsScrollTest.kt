package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BoundsScrollTest {
    /** A grid of [rows] rows of three 229-pixel pictures, 240 pixels apart, whose first row is at [top]. */
    private fun grid(top: Int, rows: Int = 5) = (0 until rows).flatMap { r ->
        (0 until 3).map { c -> PlaceRect(8 + c * 237, top + r * 237, 8 + c * 237 + 229, top + r * 237 + 229) }
    }

    @Test fun aScrollUpIsMeasuredToThePixel() {
        assertEquals(83, BoundsScroll.shift(grid(300), grid(217), 400))
    }

    @Test fun aScrollDownIsNegative() {
        assertEquals(-60, BoundsScroll.shift(grid(300), grid(360), 400))
    }

    @Test fun aPageThatStayedIsZero() {
        assertEquals(0, BoundsScroll.shift(grid(300), grid(300), 400))
    }

    @Test fun aRowMoreIsNotMistakenForTheMove() {
        // Every row looks like the next: the move of a whole row fits as well, but fewer pictures vote for it.
        assertEquals(83, BoundsScroll.shift(grid(300), grid(217), 400))
    }

    @Test fun noPicturesCannotBeTold() {
        assertNull(BoundsScroll.shift(emptyList(), grid(0), 400))
        assertNull(BoundsScroll.shift(grid(0), emptyList(), 400))
    }

    @Test fun barsThatStayDoNotCountAsAScroll() {
        val bars = listOf(PlaceRect(0, 0, 400, 150), PlaceRect(0, 1500, 400, 1650))
        assertEquals(83, BoundsScroll.shift(bars + grid(300), bars + grid(217), 400))
    }

    @Test fun theTimelineSumsTheMovesAndGivesTheMoveBetweenTwoMoments() {
        val t = BoundsTimeline(400)
        t.add(0, grid(500))
        t.add(100_000_000, grid(450))
        t.add(200_000_000, grid(380))
        // 50 then 70 pixels; between 50 ms and 150 ms: half of each.
        assertEquals(60.0, t.moved(50_000_000, 150_000_000)!!, 1e-6)
        assertEquals(120.0, t.moved(0, 200_000_000)!!, 1e-6)
    }

    @Test fun aFrameJustAfterTheLastReadingGoesOnAtTheLastPace() {
        val t = BoundsTimeline(400)
        t.add(0, grid(500))
        t.add(100_000_000, grid(450))
        assertNotNull(t.offsetAt(150_000_000))
        assertEquals(75.0, t.offsetAt(150_000_000)!!, 1e-6)
        assertNull(t.offsetAt(400_000_000))
    }

    @Test fun aLongGapStartsANewChain() {
        val t = BoundsTimeline(400)
        t.add(0, grid(500))
        t.add(100_000_000, grid(450))
        t.add(900_000_000, grid(100))
        assertNull(t.moved(0, 100_000_000))
    }
}
