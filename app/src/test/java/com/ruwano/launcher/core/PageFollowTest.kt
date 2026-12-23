package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageFollowTest {
    private val follow = PageFollow()

    private fun word(before: Double?, now: Double?, recent: Boolean = true, line: Int = 1, ms: Long = 0) =
        PageFollow.Word(line, before, now, recent, ms)

    @Test
    fun `the app's word moves the covers when the pixels cannot tell`() {
        assertEquals(40, follow.move(word(0.0, 40.0), pixels = null, still = 0.1f))
        assertEquals(60, follow.move(word(40.0, 100.0), pixels = 58, still = 0.1f))
    }

    @Test
    fun `a word that comes late is made up on the next frame`() {
        assertEquals(40, follow.move(word(0.0, 40.0), pixels = null, still = 0.1f))
        // The page went on, but the app has not said so yet.
        assertEquals(0, follow.move(word(40.0, 40.0), pixels = null, still = 0.1f))
        // Now it has, for the frame before too: only the whole way from 40 puts the covers right.
        assertEquals(50, follow.move(word(70.0, 90.0), pixels = null, still = 0.1f))
    }

    @Test
    fun `what the pixels told is not counted again when the word comes`() {
        assertEquals(40, follow.move(word(0.0, 40.0), pixels = 40, still = 0.1f))
        assertEquals(30, follow.move(word(40.0, 40.0), pixels = 30, still = 0.1f))
        assertEquals(20, follow.move(word(70.0, 90.0), pixels = 20, still = 0.1f))
        assertEquals(0, follow.told(word(90.0, 90.0)))
    }

    @Test
    fun `a wrong answer of the pixels is put right by the next word`() {
        assertEquals(-100, follow.move(word(0.0, -100.0), pixels = -100, still = 0.1f))
        // Rows that repeat every 221 pixels: the pixels are one row off, the same way as the page.
        assertEquals(-20, follow.move(word(-100.0, -341.0), pixels = -20, still = 0.1f))
        assertEquals(-271, follow.move(word(-341.0, -391.0), pixels = null, still = 0.1f))
    }

    @Test
    fun `a list over the page does not move the covers of the page`() {
        assertEquals(0, follow.move(word(0.0, 80.0), pixels = null, still = 0.9f))
        assertEquals(0, follow.told(word(80.0, 80.0)))
        assertEquals(80, follow.move(word(80.0, 160.0), pixels = null, still = 0.9f, covered = true))
    }

    @Test
    fun `a word about another list is let go when it disagrees twice`() {
        assertEquals(10, follow.move(word(0.0, 100.0), pixels = 10, still = 0.1f))
        assertEquals(10, follow.move(word(100.0, 200.0), pixels = 10, still = 0.1f))
        assertEquals(0, follow.told(word(200.0, 200.0)))
    }

    @Test
    fun `a word refused at the start of a scroll is still owed when the screen shows it`() {
        follow.take(word(0.0, 0.0))
        follow.refused(word(0.0, 20.0, ms = 1_000))
        follow.refused(word(20.0, 55.0, ms = 1_100))
        assertEquals(130, follow.move(word(55.0, 130.0, ms = 1_200), pixels = null, still = 0.1f))
    }

    @Test
    fun `a sheet that scrolls over a page is not added to the next scroll of the page`() {
        follow.take(word(0.0, 0.0))
        follow.refused(word(0.0, 200.0, ms = 1_000))
        follow.refused(word(200.0, 300.0, ms = 1_100))
        assertEquals(0, follow.told(word(300.0, 300.0, ms = 1_600)))
        assertEquals(100, follow.move(word(300.0, 400.0, ms = 5_000), pixels = null, still = 0.1f))
        assertEquals(30, follow.told(word(400.0, 430.0, ms = 5_100)))
    }

    @Test
    fun `when the list is the page, the app is right about it and not the pixels`() {
        assertEquals(-60, follow.move(word(0.0, -60.0), pixels = null, still = 0.0f))
        assertEquals(-65, follow.move(word(-60.0, -59.0), pixels = -65, still = 0.1f))
        assertEquals(27, follow.move(word(-59.0, -98.0), pixels = -18, still = 0.1f))
        assertEquals(0, follow.told(word(-98.0, -98.0)))
    }

    @Test
    fun `the last bit of a scroll is taken although covers hide most of the page`() {
        // The owner's phone, 2026-12-23: 138 up and 38 back moved the whole page, then 49 with three quarters of it still.
        assertEquals(138, follow.move(word(0.0, 138.0, ms = 1_000), pixels = null, still = 0f))
        assertEquals(-38, follow.move(word(138.0, 100.0, ms = 1_130), pixels = null, still = 0f))
        assertEquals(49, follow.move(word(100.0, 149.0, ms = 1_250), pixels = null, still = 0.75f))
        // The page stopped dead and something else on it changed: the word is a guess that it goes on.
        assertEquals(0, follow.move(word(149.0, 249.0, ms = 1_350), pixels = null, still = 1f))
        // The report that comes says where it stopped: nothing is owed, or only what is left.
        assertEquals(0, follow.told(word(149.0, 149.0, ms = 1_400)))
        assertEquals(12, follow.move(word(249.0, 161.0, ms = 1_450), pixels = null, still = 0.75f))
        // Later it can be a sheet over the page again.
        assertEquals(0, follow.move(word(249.0, 349.0, ms = 3_000), pixels = null, still = 0.75f))
    }

    @Test
    fun `a word that was waited for is taken although the page stands by now`() {
        follow.move(word(0.0, 40.0), pixels = null, still = 0.1f)
        assertFalse(follow.waiting)
        assertEquals(0, follow.move(word(40.0, 40.0), pixels = null, still = 0.1f))
        assertTrue(follow.waiting)
        assertEquals(60, follow.move(word(100.0, 100.0), pixels = null, still = 0.9f))
        assertFalse(follow.waiting)
    }

    @Test
    fun `the wait for a late word ends`() {
        follow.move(word(0.0, 40.0), pixels = null, still = 0.1f)
        repeat(3) { assertEquals(0, follow.move(word(40.0, 40.0), pixels = null, still = 0.1f)) }
        assertNull(follow.move(word(40.0, 40.0), pixels = null, still = 0.1f))
    }

    @Test
    fun `an app that reports nothing leaves it to the pixels and owes nothing`() {
        assertEquals(25, follow.move(word(null, null, recent = false), pixels = 25, still = 0.1f))
        assertNull(follow.move(word(null, null, recent = false), pixels = null, still = 0.1f))
        assertEquals(25, follow.move(word(300.0, 300.0, recent = false), pixels = 25, still = 0.1f))
        assertEquals(0, follow.told(word(300.0, 300.0)))
    }

    @Test
    fun `places that start anew are not compared with the old ones`() {
        follow.move(word(0.0, 4000.0), pixels = null, still = 0.1f)
        assertEquals(30, follow.told(word(0.0, 30.0, line = 2)))
        assertEquals(30, follow.take(word(0.0, 30.0, line = 2)))
        follow.forget()
        assertEquals(5, follow.told(word(30.0, 35.0, line = 2)))
    }

    @Test
    fun `cards that look alike do not turn the covers the wrong way`() {
        assertEquals(117, follow.move(word(0.0, 117.0), pixels = -174, still = 0.01f))
        // A page that mostly stands still goes by the pixels, as before.
        follow.forget()
        assertEquals(-30, follow.move(word(0.0, 117.0), pixels = -30, still = 0.8f))
    }

    @Test
    fun `a face found on a frame whose place was a guess is moved by what the guess was off`() {
        // A slowing page: the covers were taken to 378, and the reports that came later say it was at 312 then.
        follow.take(word(0.0, 378.0))
        val place = follow.place()
        assertEquals(66.0, PageFollow.late(place, line = 1, then = 312.0, most = 200.0), 0.0)
        assertEquals(0.0, PageFollow.late(place, line = 1, then = 100.0, most = 200.0), 0.0)
        assertEquals(0.0, PageFollow.late(place, line = 2, then = 312.0, most = 200.0), 0.0)
        assertEquals(0.0, PageFollow.late(place, line = 1, then = null, most = 200.0), 0.0)
        follow.refused(word(378.0, 420.0))
        assertEquals(null, follow.place())
    }
}
