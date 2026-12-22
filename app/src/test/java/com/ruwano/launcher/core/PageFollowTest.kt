package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageFollowTest {
    private val follow = PageFollow()

    private fun word(before: Double?, now: Double?, recent: Boolean = true, line: Int = 1) = PageFollow.Word(line, before, now, recent)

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
        // Rows that repeat every 221 pixels: the pixels are one row off.
        assertEquals(36, follow.move(word(-100.0, -285.0), pixels = 36, still = 0.1f))
        assertEquals(-271, follow.move(word(-285.0, -335.0), pixels = null, still = 0.1f))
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
}
