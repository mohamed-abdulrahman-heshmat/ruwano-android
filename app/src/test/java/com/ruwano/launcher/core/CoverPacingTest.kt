package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPacingTest {
    @Test
    fun aChangedScreenIsAlwaysLookedAt() {
        val p = CoverPacing()
        repeat(10) { assertEquals(CoverPass.Detect, p.next(changed = true, waiting = false, turns = 3)) }
    }

    @Test
    fun aStillScreenIsLookedAtUntilEveryPieceHadItsTurnThenRests() {
        val p = CoverPacing()
        assertEquals(CoverPass.Detect, p.next(changed = true, waiting = false, turns = 3))
        assertEquals(CoverPass.Detect, p.next(changed = false, waiting = false, turns = 3))
        assertEquals(CoverPass.Detect, p.next(changed = false, waiting = false, turns = 3))
        repeat(5) { assertEquals(CoverPass.Rest, p.next(changed = false, waiting = false, turns = 3)) }
    }

    @Test
    fun aStillScreenGoesOnWithoutLookingWhileAnAnswerIsOwed() {
        val p = CoverPacing()
        repeat(2) { p.next(changed = true, waiting = false, turns = 2) }
        p.next(changed = false, waiting = true, turns = 2)
        assertEquals(CoverPass.Reuse, p.next(changed = false, waiting = true, turns = 2))
        assertEquals(CoverPass.Rest, p.next(changed = false, waiting = false, turns = 2))
        // The answer came later: the loop goes on again, still without looking.
        assertEquals(CoverPass.Reuse, p.next(changed = false, waiting = true, turns = 2))
    }

    @Test
    fun aChangeAfterRestingStartsOver() {
        val p = CoverPacing()
        repeat(4) { p.next(changed = false, waiting = false, turns = 2) }
        assertEquals(CoverPass.Rest, p.next(changed = false, waiting = false, turns = 2))
        assertEquals(CoverPass.Detect, p.next(changed = true, waiting = false, turns = 2))
        assertEquals(CoverPass.Detect, p.next(changed = false, waiting = false, turns = 2))
        assertEquals(CoverPass.Rest, p.next(changed = false, waiting = false, turns = 2))
    }

    @Test
    fun aHotPhoneIsLookedAtLessOften() {
        val normal = CoverPacing.intervalMs(0)
        assertEquals(1000L / CoverRules.FPS, normal)
        assertEquals(normal, CoverPacing.intervalMs(2))
        assertEquals(normal * 2, CoverPacing.intervalMs(CoverPacing.THERMAL_SEVERE))
        assertEquals(normal * 4, CoverPacing.intervalMs(CoverPacing.THERMAL_CRITICAL))
        assertEquals(normal * 4, CoverPacing.intervalMs(6))
    }
}

class CoverGhostsTest {
    @Test
    fun `with one window the time to the first frame without the cover is known`() {
        val g = CoverGhosts()
        val up = listOf(CoverArea(0.1f, 0.1f, 0.5f, 0.3f, 0.9f, CoverKind.Face))
        g.applied(g.changing(up, emptyList()), 1000 * ms)
        assertEquals(false, g.settled(1010 * ms, 1040 * ms, atOnce = true))
        assertEquals(true, g.settled(1025 * ms, 1040 * ms, atOnce = true))
        // No frame came: the page stands still, and the last one shows it.
        g.applied(g.changing(up, emptyList()), 2000 * ms)
        assertEquals(false, g.settled(null, 2100 * ms, atOnce = true))
        assertEquals(true, g.settled(null, 2200 * ms, atOnce = true))
    }

    private val cover = CoverArea(0.1f, 0.1f, 0.3f, 0.3f, 0.9f, CoverKind.Face)
    private val under = CoverArea(0.12f, 0.12f, 0.28f, 0.28f, 0.5f, CoverKind.Face)
    private val elsewhere = CoverArea(0.6f, 0.6f, 0.8f, 0.8f, 0.5f, CoverKind.Face)
    private val ms = 1_000_000L

    @Test fun aFindingUnderACoverThatJustCameDownWaitsForAFrameDrawnAfterIt() {
        val g = CoverGhosts()
        val change = g.changing(listOf(cover), emptyList())
        // Asked, not done yet: any frame can still show the cover.
        assertEquals(false, g.settled(100 * ms, 101 * ms))
        assertTrue(g.hides(under))
        assertEquals(false, g.hides(elsewhere))
        g.applied(change, 110 * ms)
        // A frame drawn before the cover was gone.
        assertEquals(false, g.settled(105 * ms, 120 * ms))
        assertTrue(g.hides(under))
        // The frame drawn after it: what is found there now is the screen.
        assertTrue(g.settled(125 * ms, 130 * ms))
        assertEquals(false, g.hides(under))
    }

    @Test fun aCoverThatOnlyGoesUpLeavesNothingBehind() {
        val g = CoverGhosts()
        g.changing(emptyList(), listOf(cover))
        assertTrue(g.settled(null, 0))
        assertEquals(false, g.hides(under))
    }

    @Test fun withoutANewFrameTheWaitEnds() {
        val g = CoverGhosts(maxWaitNs = 1000 * ms)
        g.applied(g.changing(listOf(cover), emptyList()), 100 * ms)
        assertEquals(false, g.settled(null, 600 * ms))
        assertTrue(g.settled(null, 1200 * ms))
    }

    @Test fun aFrameTimeFromAnotherClockIsReplacedByTheTimeItWasTaken() {
        val g = CoverGhosts()
        g.applied(g.changing(listOf(cover), emptyList()), 100_000 * ms)
        assertTrue(g.settled(0, 100_050 * ms))
    }

    @Test fun eachCoverThatCameDownClearsOnItsOwnWhileOtherCoversKeepChanging() {
        // Owner's phone: the covers changed on almost every look, so the last change was never drawn yet, the
        // old rule never let go, and nothing found under any cover that ever came down was believed.
        val g = CoverGhosts(maxWaitNs = 1000 * ms)
        g.applied(g.changing(listOf(cover), emptyList()), 100 * ms)
        // Another cover comes down and is not drawn yet; then a frame drawn after the first one was gone.
        g.changing(listOf(elsewhere), emptyList())
        g.settled(150 * ms, 160 * ms)
        assertEquals(false, g.hides(under))
        // The second one still waits: it has not been drawn.
        assertTrue(g.hides(CoverArea(0.62f, 0.62f, 0.78f, 0.78f, 0.5f, CoverKind.Face)))
    }

    @Test fun aCoverThatCameDownNeverWaitsLongerThanTheLimitEvenWhileOthersChange() {
        val g = CoverGhosts(maxWaitNs = 1000 * ms)
        g.applied(g.changing(listOf(cover), emptyList()), 100 * ms)
        g.settled(null, 200 * ms)
        // Covers keep changing every quarter second and no new frame comes: the first one still goes on time.
        var t = 200L
        while (t <= 1200) {
            g.applied(g.changing(emptyList(), listOf(elsewhere)), t * ms)
            g.settled(null, t * ms)
            t += 250
        }
        assertEquals(false, g.hides(under))
    }
}

class FrameCellsTest {
    @Test fun anotherAppIsANewScreenABlinkingCursorIsNot() {
        val n = FrameCells.GRID * FrameCells.GRID
        val page = IntArray(n) { it }
        val other = IntArray(n) { it + 1000 }
        val cursor = page.copyOf().also { it[5] = -1 }
        assertTrue(FrameCells.newScreen(page, other, emptyList()))
        assertFalse(FrameCells.newScreen(page, cursor, emptyList()))
        assertFalse(FrameCells.newScreen(page, page, emptyList()))
        // Only what no cover touches counts: here the top half is covered and the rest did not change.
        val top = CoverArea(0f, 0f, 1f, 0.5f, 1f, CoverKind.Person)
        val half = IntArray(n) { if (it < n / 2) it + 1000 else it }
        assertFalse(FrameCells.newScreen(page, half, listOf(top)))
        assertTrue(FrameCells.newScreen(page, half, emptyList()))
    }

    @Test fun aPageThatMovesStopsAFullLookAVideoInAPartOfItDoesNot() {
        val n = FrameCells.GRID * FrameCells.GRID
        val page = IntArray(n) { it }
        // A swipe: four in ten cells changed, under the half a new screen needs.
        val swiped = IntArray(n) { if (it % 10 < 4) it + 1000 else it }
        assertTrue(FrameCells.moved(page, swiped, emptyList()))
        assertFalse(FrameCells.newScreen(page, swiped, emptyList()))
        // A video in the top fifth of the page.
        val video = IntArray(n) { if (it < n / 5) it + 1000 else it }
        assertFalse(FrameCells.moved(page, video, emptyList()))
        assertFalse(FrameCells.moved(page, page, emptyList()))
        // What changed under Ruwano's own covers does not count.
        val top = CoverArea(0f, 0f, 1f, 0.5f, 1f, CoverKind.Person)
        val underCovers = IntArray(n) { if (it < n / 2) it + 1000 else it }
        assertFalse(FrameCells.moved(page, underCovers, listOf(top)))
        // Frames that cannot be compared count as moved.
        assertTrue(FrameCells.moved(page, IntArray(4), emptyList()))
    }

    private val w = 48
    private val h = 96

    private fun frame(change: (IntArray) -> Unit = {}): IntArray = IntArray(w * h) { it * 7 }.also(change)

    private fun cover(l: Float, t: Float, r: Float, b: Float) = CoverArea(l, t, r, b, 1f, CoverKind.Face)

    @Test
    fun theStatusBarRowsCanBeLeftOut() {
        // The phone's network speed in the status bar changes every second or two; it is not the page.
        val a = FrameCells.of(frame(), w, h, skipTop = 4)
        val b = FrameCells.of(frame { for (x in 0 until w) it[2 * w + x] = 0 }, w, h, skipTop = 4)
        assertTrue(FrameCells.same(a, b, emptyList()))
        val c = FrameCells.of(frame { it[4 * w + 3] = 0 }, w, h, skipTop = 4)
        assertFalse(FrameCells.same(a, c, emptyList()))
    }

    @Test
    fun theSameFrameIsTheSame() {
        assertTrue(FrameCells.same(FrameCells.of(frame(), w, h), FrameCells.of(frame(), w, h), emptyList()))
    }

    @Test
    fun oneChangedPixelAnywhereShows() {
        val a = FrameCells.of(frame(), w, h)
        for (i in listOf(0, w - 1, w * h / 2 + 5, w * h - 1)) {
            val b = FrameCells.of(frame { it[i] = it[i] xor 1 }, w, h)
            assertFalse("pixel $i", FrameCells.same(a, b, emptyList()))
        }
    }

    @Test
    fun aChangeUnderACoverDoesNotCount() {
        val a = FrameCells.of(frame(), w, h)
        // Pixel (24, 48): the middle of the picture.
        val b = FrameCells.of(frame { it[48 * w + 24] = -1 }, w, h)
        assertTrue(FrameCells.same(a, b, listOf(cover(0.4f, 0.4f, 0.6f, 0.6f))))
        assertFalse(FrameCells.same(a, b, listOf(cover(0f, 0f, 0.2f, 0.2f))))
    }

    @Test
    fun aChangeBesideACoverCounts() {
        val a = FrameCells.of(frame(), w, h)
        val b = FrameCells.of(frame { it[5 * w + 5] = -1 }, w, h)
        assertFalse(FrameCells.same(a, b, listOf(cover(0.4f, 0.4f, 0.6f, 0.6f))))
    }

    @Test
    fun underAWholeScreenCoverNothingCanBeSeen() {
        val a = FrameCells.of(frame(), w, h)
        val b = FrameCells.of(frame { it.fill(3) }, w, h)
        assertTrue(FrameCells.same(a, b, listOf(cover(0f, 0f, 1f, 1f))))
    }

    @Test
    fun aCoverThatComesDownMovesOrShrinksUncovers() {
        val a = cover(0.2f, 0.2f, 0.4f, 0.4f)
        val b = cover(0.6f, 0.6f, 0.8f, 0.8f)
        assertFalse(CoverRules.uncovers(emptyList(), listOf(a)))
        assertFalse(CoverRules.uncovers(listOf(a), listOf(a, b)))
        assertFalse(CoverRules.uncovers(listOf(a), listOf(cover(0.1f, 0.1f, 0.5f, 0.5f))))
        assertTrue(CoverRules.uncovers(listOf(a, b), listOf(a)))
        assertTrue(CoverRules.uncovers(listOf(a), listOf(cover(0.25f, 0.2f, 0.45f, 0.4f))))
        assertTrue(CoverRules.uncovers(listOf(a), listOf(cover(0.25f, 0.25f, 0.35f, 0.35f))))
        assertTrue(CoverRules.uncovers(listOf(a), emptyList()))
    }

    @Test
    fun aFindingUnderCoversIsHidden() {
        val a = cover(0.2f, 0.2f, 0.4f, 0.4f)
        assertTrue(CoverRules.hidden(cover(0.22f, 0.22f, 0.38f, 0.38f), listOf(a)))
        assertTrue(CoverRules.hidden(cover(0.2f, 0.2f, 0.4f, 0.55f), listOf(a)))
        // Two covers hide a person between them.
        assertTrue(CoverRules.hidden(cover(0.2f, 0.2f, 0.4f, 0.8f), listOf(a, cover(0.2f, 0.6f, 0.4f, 0.8f))))
        assertFalse(CoverRules.hidden(cover(0.2f, 0.2f, 0.4f, 0.8f), listOf(a)))
        assertFalse(CoverRules.hidden(cover(0.6f, 0.6f, 0.8f, 0.8f), listOf(a)))
        assertFalse(CoverRules.hidden(a, emptyList()))
    }

    @Test
    fun aPageThatKeepsMovingDoesNotHoldTheLoop() {
        // Each frame is waited for until it is drawn, and by then the next one is there: on and on.
        var clock = 0L
        var given = 0
        val dropped = ArrayList<Int>()
        val got = NewestFrame.take(next = { clock += 16; if (++given < 60) given else null }, drop = { dropped += it }, now = { clock })
        assertEquals(1, got)
        assertEquals(emptyList<Int>(), dropped)
        // Frames that wait already are gone through, and each but the newest is given back.
        val waiting = ArrayDeque(listOf(1, 2, 3))
        assertEquals(3, NewestFrame.take(next = { clock += 1; waiting.removeFirstOrNull() }, drop = { dropped += it }, now = { clock }))
        assertEquals(listOf(1, 2), dropped)
        assertEquals(null, NewestFrame.take(next = { null as Int? }, drop = { dropped += it }, now = { clock }))
    }

    @Test
    fun framesOfAnotherSizeAreNotTheSame() {
        assertFalse(FrameCells.same(IntArray(4), FrameCells.of(frame(), w, h), emptyList()))
    }
}
