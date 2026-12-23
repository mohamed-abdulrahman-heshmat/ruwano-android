package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Measuring a scroll so the judges' answers can move with the page (owner's phone: faces re-covered after each scroll). */
class ScrollShiftTest {
    private val w = 360
    private val h = 800

    /** A feed-like page: bands of different brightness, each with its own left-right pattern. */
    private fun page(scroll: Int) = IntArray(w * h) { i ->
        val y = i / w + scroll
        val x = i % w
        val band = y / 23
        val v = ((band * 97 + (x / 45) * (band % 7 + 3) * 31) % 200) + 30
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Lines of text: the same row pattern again every 16 pixels, nothing else. */
    private fun text(scroll: Int) = IntArray(w * h) { i ->
        val y = i / w + scroll
        val v = if (y % 16 < 4) 40 else 240
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    @Test
    fun aScrollDownIsMeasured() {
        assertEquals(40, ScrollShift.estimate(page(0), page(40), w, h, emptyList()))
    }

    @Test
    fun aScrollUpIsMeasured() {
        assertEquals(-60, ScrollShift.estimate(page(60), page(0), w, h, emptyList()))
    }

    @Test
    fun aStillPageHasNoShift() {
        assertNull(ScrollShift.estimate(page(0), page(0), w, h, emptyList()))
    }

    @Test
    fun repeatingTextLinesAreNotTrusted() {
        // 32 could be 16 or 48: not sure, so answers do not move.
        assertNull(ScrollShift.estimate(text(0), text(32), w, h, emptyList()))
    }

    @Test
    fun ruwanosOwnCoversAreLeftOut() {
        // A cover stays in place on the screen while the page moves under it.
        val cover = CoverArea(0f, 0.3f, 0.5f, 0.6f, 0.9f, CoverKind.Face)
        val a = page(0)
        val b = page(40)
        for (y in (0.3f * h).toInt() until (0.6f * h).toInt()) for (x in 0 until w / 2) {
            a[y * w + x] = 0xFF777777.toInt()
            b[y * w + x] = 0xFF777777.toInt()
        }
        assertEquals(40, ScrollShift.estimate(a, b, w, h, listOf(cover)))
    }

    /**
     * A list of comments: mostly white, a picture and two short lines of text per row. (On real frames of such a
     * list, drawn smooth by the phone, the way used before 0.6.8 measured 1 scroll in 5 with covers on the screen;
     * these clean frames cannot show that, but they check every pixel of a shift is found, odd ones too.)
     */
    private fun comments(scroll: Int) = IntArray(w * h) { i ->
        val y = i / w + scroll
        val x = i % w
        val row = y / 120
        val inRow = y % 120
        val v = when {
            // The picture: its own pattern for every row.
            x in 16 until 112 && inRow in 12 until 108 -> 60 + ((x / 12 + inRow / 12 + row * 5) % 7) * 25
            // A name (bold) and a comment line, of a length that changes from row to row.
            inRow in 20 until 32 && x in 128 until 128 + 60 + (row * 37) % 120 && x % 7 < 4 -> 30
            inRow in 46 until 56 && x in 128 until 128 + 90 + (row * 53) % 140 && x % 6 < 2 -> 90
            inRow == 119 -> 220
            else -> 255
        }
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    @Test
    fun aMostlyWhiteListWithCoversIsMeasured() {
        // Every other picture covered; the covers stay where they are on the screen while the page moves.
        val covers = (0 until 7).filter { it % 2 == 1 }.map { r ->
            CoverArea(8f / w, (r * 120 + 4f) / h, 120f / w, (r * 120 + 116f) / h, 0.9f, CoverKind.Face)
        }
        for (d in listOf(13, 37, 71, -29)) {
            val from = if (d > 0) 200 else 300
            assertEquals("scroll by $d", d, ScrollShift.estimate(comments(from), comments(from + d), w, h, covers))
        }
        assertNull(ScrollShift.estimate(comments(200), comments(200), w, h, covers))
    }

    @Test
    fun twoDifferentScreensAreNoScroll() {
        assertNull(ScrollShift.estimate(comments(0), page(0), w, h, emptyList()))
        assertNull(ScrollShift.estimate(page(0), text(0), w, h, emptyList()))
    }

    @Test
    fun aPartThatChangesLeavesThePageStillAndASwipeDoesNot() {
        // A video in the middle of a page that stays: most edges are where they were.
        val a = page(0)
        val b = page(0)
        for (y in 300 until 450) for (x in 60 until 300) b[y * w + x] = 0xFF000000.toInt() or ((x * 7 + y * 3) % 256 * 0x010101)
        assertNull(ScrollShift.estimate(a, b, w, h, emptyList()))
        assertTrue("still ${ScrollShift.lastStill}", ScrollShift.lastStill >= 0.5f)
        // Another page: few edges stayed.
        assertNull(ScrollShift.estimate(comments(0), page(0), w, h, emptyList()))
        assertTrue("still ${ScrollShift.lastStill}", ScrollShift.lastStill < 0.5f)
    }

    @Test
    fun aPageWhosePhotosAreDrawnSharperIsTheSamePage() {
        // Every pixel a little different, as when an app draws a picture anew after a scroll.
        val a = page(0)
        val b = IntArray(a.size) { i -> a[i] + (1 + (i * 31 + i / w) % 3) * 0x010101 }
        // To the bit it is another screen...
        assertTrue(FrameCells.newScreen(FrameCells.of(a, w, h), FrameCells.of(b, w, h), emptyList()))
        // ...but its edges did not move.
        assertNull(ScrollShift.estimate(a, b, w, h, emptyList()))
        assertTrue("still ${ScrollShift.lastStill}", ScrollShift.lastSamePage)
        // Another page, a scroll and a page that cannot be seen are not.
        ScrollShift.estimate(comments(0), page(0), w, h, emptyList())
        assertFalse(ScrollShift.lastSamePage)
        ScrollShift.estimate(page(0), page(40), w, h, emptyList())
        assertFalse(ScrollShift.lastSamePage)
        ScrollShift.estimate(IntArray(w * h) { -1 }, IntArray(w * h) { -1 }, w, h, emptyList())
        assertFalse(ScrollShift.lastSamePage)
    }

    @Test
    fun answersMoveWithThePage() {
        val memory = JudgeMemory()
        val face = CoverArea(0.4f, 0.5f, 0.6f, 0.6f, 0.9f, CoverKind.Face)
        val look = FloatArray(FaceLook.N * FaceLook.N) { i -> 100f + 50f * kotlin.math.sin(i.toFloat()) }
        memory.store(face, female = 0.9f, child = 0.0f, now = 0, look = look)
        // Scrolled down by a tenth of the screen: the same face is now 0.1 higher, and shows there.
        memory.shift(0.1f)
        val moved = face.copy(top = 0.4f, bottom = 0.5f)
        memory.verify(50, { false }) { look }
        val annotated = memory.annotate(listOf(moved), now = 100).single()
        assertNotNull(annotated.female)
        assertEquals(0.9f, annotated.female!!, 0.0001f)
        // An answer that scrolled off the screen is dropped.
        memory.shift(0.6f)
        assertNull(memory.annotate(listOf(moved), now = 200).single().female)
    }

    @Test fun aNarrowFullyCoveredRowHasNoNumber() {
        // 10 px wide: each block is one pixel and the sampled one sits under the cover. It must read as unknown (-1),
        // not as 0/0 (NaN), which would make every comparison with it fail quietly.
        val narrow = IntArray(10 * 4) { 0xFF808080.toInt() }
        val cover = CoverArea(0f, 0f, 1f, 1f, 1f, CoverKind.Face)
        val sig = ScrollShift.signatureAt(narrow, 10, 4, listOf(cover), 1)
        assertTrue(sig.none { it.isNaN() })
    }
}
