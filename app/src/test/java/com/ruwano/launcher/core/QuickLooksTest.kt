package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLooksTest {
    private val looks = QuickLooks()

    @Test
    fun `a screen that keeps changing gets a full look after four quick ones`() {
        assertEquals(listOf(true, true, true, true, false, true), List(6) { looks.next(fresh = true, scrolling = false) })
        assertFalse(looks.next(fresh = false, scrolling = false))
    }

    @Test
    fun `covers that move at every step do not put the full look off for good`() {
        val quick = List(40) {
            looks.revealed()
            looks.next(fresh = true, scrolling = false)
        }
        assertEquals(12, quick.indexOf(false))
        assertEquals(3, quick.count { !it })
    }

    @Test
    fun `on a page that scrolls a cover that moved is always looked under quickly`() {
        repeat(40) {
            looks.revealed()
            assertTrue(looks.next(fresh = true, scrolling = true))
        }
        assertTrue(looks.next(fresh = true, scrolling = false))
    }
}

class AwaitedMoveTest {
    private val awaited = AwaitedMove()

    @Test fun `a page that opened right after a scroll is another one until the page is seen to scroll`() {
        awaited.wait(whole = true, now = 0L, otherPage = true)
        // The frames after it wait too, and tell nothing new.
        awaited.wait(whole = false, now = 100L)
        assertTrue(awaited.otherPage)
        awaited.scrolled()
        assertFalse(awaited.otherPage)
        awaited.wait(whole = true, now = 200L, otherPage = true)
        awaited.end()
        assertFalse(awaited.otherPage)
    }

    @Test
    fun `the wait ends by the clock although no frame comes`() {
        assertFalse(awaited.over(5_000))
        awaited.wait(whole = false, now = 1_000)
        assertTrue(awaited.on)
        assertFalse(awaited.whole)
        awaited.wait(whole = true, now = 1_300)
        assertFalse(awaited.over(1_499))
        assertTrue(awaited.over(1_500))
        assertTrue(awaited.whole)
        awaited.end()
        assertFalse(awaited.on || awaited.whole || awaited.over(9_000))
    }

    @Test
    fun `only a look that began after the change saw the new page`() {
        awaited.wait(whole = true, now = 1_000)
        assertFalse(awaited.saw(began = 900, now = 1_100))
        assertEquals(Long.MAX_VALUE, awaited.takenAt)
        assertTrue(awaited.saw(began = 1_000, now = 1_250))
        assertTrue(awaited.saw(began = 1_250, now = 1_400))
        assertEquals(1_250L, awaited.takenAt)
    }

    @Test
    fun `covers of the page before go and those of the new page stay`() {
        val tracker = CoverTracker()
        val screen = IntArray(256) { 100 }
        val old = CoverArea(0.1f, 0.1f, 0.3f, 0.3f, 0.9f, CoverKind.Face)
        val new = CoverArea(0.6f, 0.6f, 0.8f, 0.8f, 0.9f, CoverKind.Face)
        tracker.update(screen, listOf(old), now = 900)
        tracker.update(screen, listOf(new), now = 1_250)
        tracker.newScreen(before = 1_250)
        repeat(3) { tracker.update(screen, emptyList(), now = 1_600L + it * 100) }
        assertEquals(listOf(new), tracker.current)
    }
}
