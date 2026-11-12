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

class FrameCellsTest {
    private val w = 48
    private val h = 96

    private fun frame(change: (IntArray) -> Unit = {}): IntArray = IntArray(w * h) { it * 7 }.also(change)

    private fun cover(l: Float, t: Float, r: Float, b: Float) = CoverArea(l, t, r, b, 1f, CoverKind.Face)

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
    fun framesOfAnotherSizeAreNotTheSame() {
        assertFalse(FrameCells.same(IntArray(4), FrameCells.of(frame(), w, h), emptyList()))
    }
}
