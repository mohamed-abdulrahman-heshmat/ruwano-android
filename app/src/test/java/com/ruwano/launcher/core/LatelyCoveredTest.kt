package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LatelyCoveredTest {
    private val ghosts = CoverGhosts()
    private val lately = LatelyCovered()
    private val ms = 1_000_000L

    private fun at(top: Float) = listOf(CoverArea(0.1f, top, 0.4f, top + 0.1f, 0.9f, CoverKind.Face))

    private fun show(before: List<CoverArea>, after: List<CoverArea>): Int =
        ghosts.changing(before, after).also { lately.show(after, it) }

    @Test
    fun `a place the covers left is let go once both frames are newer than the move`() {
        val first = show(emptyList(), at(0.5f))
        ghosts.applied(first, 1000 * ms)
        val second = show(at(0.5f), at(0.3f))
        // Asked for, not drawn yet: the frames can show either.
        assertEquals(at(0.5f) + at(0.3f), lately.places(5000 * ms, ghosts))
        ghosts.applied(second, 5400 * ms)
        assertEquals(at(0.5f) + at(0.3f), lately.places(5450 * ms, ghosts))
        assertEquals(at(0.3f), lately.places(5600 * ms, ghosts))
        // A slow phone can still show it there.
        assertEquals(at(0.5f) + at(0.3f), lately.mayShow(5600 * ms, ghosts))
        assertEquals(at(0.3f), lately.mayShow(5700 * ms, ghosts))
    }

    @Test
    fun `the covers are checked on a picture that shows them where they are`() {
        assertEquals(true, lately.arrived(1000 * ms, ghosts))
        ghosts.applied(show(emptyList(), at(0.5f)), 1000 * ms)
        val move = show(at(0.5f), at(0.3f))
        // Asked for, not drawn; drawn, but a slow phone can still show the old place; there.
        assertEquals(false, lately.arrived(5000 * ms, ghosts))
        ghosts.applied(move, 5400 * ms)
        assertEquals(false, lately.arrived(5600 * ms, ghosts))
        assertEquals(true, lately.arrived(5700 * ms, ghosts))
        // Asking changed nothing for a frame that is older.
        assertEquals(at(0.5f) + at(0.3f), lately.places(5450 * ms, ghosts))
    }

    @Test
    fun `the covers that are up are never let go`() {
        ghosts.applied(show(emptyList(), at(0.5f)), 1000 * ms)
        assertEquals(at(0.5f), lately.places(90_000 * ms, ghosts))
    }

    @Test
    fun `covers that came down leave nothing behind`() {
        show(emptyList(), at(0.5f))
        ghosts.applied(show(at(0.5f), emptyList()), 2000 * ms)
        assertEquals(emptyList<CoverArea>(), lately.places(2200 * ms, ghosts))
        lately.clear()
        assertEquals(emptyList<CoverArea>(), lately.places(0L, ghosts))
    }
}
