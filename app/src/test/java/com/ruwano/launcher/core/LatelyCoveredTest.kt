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

    private fun atOnce(before: List<CoverArea>, after: List<CoverArea>): Int =
        ghosts.changing(before, after).also { lately.show(after, it, atOnce = true) }

    @Test
    fun `with one window a frame shows the covers that were drawn when it was taken`() {
        ghosts.applied(atOnce(emptyList(), at(0.5f)), 1000 * ms)
        ghosts.applied(atOnce(at(0.5f), at(0.4f)), 1120 * ms)
        ghosts.applied(atOnce(at(0.4f), at(0.3f)), 1240 * ms)
        assertEquals(at(0.5f), lately.inFrame(1110 * ms, ghosts))
        assertEquals(at(0.4f), lately.inFrame(1230 * ms, ghosts))
        assertEquals(at(0.3f), lately.inFrame(1350 * ms, ghosts))
        // Two frames are compared outside the covers of both, not of every place in between.
        assertEquals(at(0.5f) + at(0.3f), lately.places(1110 * ms, ghosts, 1350 * ms))
        // Drawn so shortly before the frame that it can show either.
        assertEquals(at(0.5f) + at(0.4f), lately.inFrame(1145 * ms, ghosts))
        // Asked for, not drawn: no frame shows it yet.
        atOnce(at(0.3f), at(0.2f))
        assertEquals(at(0.3f), lately.inFrame(1400 * ms, ghosts))
        assertEquals(false, lately.arrived(1400 * ms, ghosts))
    }

    @Test
    fun `with one window covers that came down are not looked for any more`() {
        ghosts.applied(atOnce(emptyList(), at(0.5f)), 1000 * ms)
        ghosts.applied(atOnce(at(0.5f), emptyList()), 1200 * ms)
        assertEquals(emptyList<CoverArea>(), lately.inFrame(1250 * ms, ghosts))
        assertEquals(true, lately.arrived(1250 * ms, ghosts))
    }

    @Test
    fun `on a still page the last picture shows the last change`() {
        ghosts.applied(atOnce(emptyList(), at(0.5f)), 1000 * ms)
        ghosts.applied(atOnce(at(0.5f), at(0.1f)), 1200 * ms)
        // The last frame came so shortly after the change that it can show either, and the page stands still: no other comes.
        val frame = 1216 * ms
        assertEquals(at(0.5f) + at(0.1f), lately.inFrame(frame, ghosts))
        assertEquals(at(0.5f) + at(0.1f), lately.inNewest(frame, 1240 * ms, ghosts))
        assertEquals(at(0.1f), lately.inNewest(frame, 1400 * ms, ghosts))
        assertEquals(at(0.1f), lately.inNewest(1225 * ms, 1240 * ms, ghosts))
        // It came before the change could be seen: the next one is still to come.
        assertEquals(at(0.5f), lately.inNewest(1205 * ms, 1400 * ms, ghosts))
    }

    @Test
    fun `each change keeps the time it was drawn at`() {
        val first = ghosts.changing(emptyList(), at(0.5f))
        val second = ghosts.changing(at(0.5f), at(0.4f))
        val third = ghosts.changing(at(0.4f), at(0.3f))
        assertEquals(0L, ghosts.drawnAt(first))
        ghosts.applied(first, 1000 * ms)
        // The second was replaced before it was drawn: the third shows what it asked for and more.
        ghosts.applied(third, 1200 * ms)
        assertEquals(listOf(1000 * ms, 1200 * ms, 1200 * ms), listOf(first, second, third).map(ghosts::drawnAt))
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
