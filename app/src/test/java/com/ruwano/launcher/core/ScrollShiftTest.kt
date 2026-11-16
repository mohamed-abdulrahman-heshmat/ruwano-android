package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Measuring a scroll so CLIP's answers can move with the page (owner's phone: faces re-covered after each scroll). */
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

    @Test
    fun answersMoveWithThePage() {
        val memory = JudgeMemory()
        val face = CoverArea(0.4f, 0.5f, 0.6f, 0.6f, 0.9f, CoverKind.Face)
        memory.store(face, female = 0.9f, child = 0.0f, now = 0)
        // Scrolled down by a tenth of the screen: the same face is now 0.1 higher.
        memory.shift(0.1f)
        val moved = face.copy(top = 0.4f, bottom = 0.5f)
        val annotated = memory.annotate(listOf(moved), now = 100).single()
        assertNotNull(annotated.female)
        assertEquals(0.9f, annotated.female!!, 0.0001f)
        // An answer that scrolled off the screen is dropped.
        memory.shift(0.6f)
        assertNull(memory.annotate(listOf(moved), now = 200).single().female)
    }
}
