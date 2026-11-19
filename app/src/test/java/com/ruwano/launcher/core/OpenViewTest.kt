package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The look at the pixels between covers (owner's phone: covers stayed over a feed that had scrolled away). */
class OpenViewTest {
    private val w = 360
    private val h = 800

    /** A page whose rows have colors that depend on where the page is scrolled to. */
    private fun page(scroll: Int) = IntArray(w * h) { i ->
        val y = i / w + scroll
        val v = (y * 37) and 0xFF
        (0xFF shl 24) or (v shl 16) or ((255 - v) shl 8) or (y and 0xFF)
    }

    private fun area(top: Float, bottom: Float) = CoverArea(0f, top, 1f, bottom, 0.9f, CoverKind.Person)

    /** Two full-width covers with a thin gap between them, as on the owner's phone (gap of 12 frame pixels). */
    private val twoCovers = listOf(area(0.033f, 0.48f), area(0.495f, 1f))

    @Test
    fun aScrollIsSeenThroughAThinGapBetweenCoversThatFillTheScreen() {
        val c = OpenView.compare(page(0), page(120), w, h, twoCovers)
        assertTrue("some pixels are open", c.open > 0)
        assertTrue(OpenView.mostlyCovered(c, w, h))
        assertTrue(OpenView.moved(c))
        assertFalse(OpenView.blind(c, w, h))
    }

    @Test
    fun aStillScreenUnderCoversDidNotMove() {
        val c = OpenView.compare(page(0), page(0), w, h, twoCovers)
        assertEquals(0, c.changed)
        assertFalse(OpenView.moved(c))
    }

    @Test
    fun aBlinkingCursorInTheGapIsNotThePageMoving() {
        val a = page(0)
        val b = a.copyOf()
        val y = (0.488f * h).toInt()
        for (x in 100..103) b[y * w + x] = 0xFF000000.toInt()
        assertFalse(OpenView.moved(OpenView.compare(a, b, w, h, twoCovers)))
    }

    @Test
    fun whatChangesUnderACoverDoesNotCount() {
        val a = page(0)
        val b = a.copyOf()
        // Everything inside the top cover changes (Ruwano redrew it); the gap stays.
        for (y in (0.05f * h).toInt() until (0.46f * h).toInt()) for (x in 0 until w) b[y * w + x] = 0xFF123456.toInt()
        assertFalse(OpenView.moved(OpenView.compare(a, b, w, h, twoCovers)))
    }

    @Test
    fun coversThatTouchLeaveNothingOpen() {
        val c = OpenView.compare(page(0), page(120), w, h, listOf(area(0f, 0.5f), area(0.5f, 1f)))
        assertTrue(OpenView.blind(c, w, h))
    }

    @Test
    fun theStatusAndNavigationBarsNeverCount() {
        val a = page(0)
        val b = a.copyOf()
        for (y in 0 until (0.03f * h).toInt()) for (x in 0 until w) b[y * w + x] = 0xFF000000.toInt()
        val c = OpenView.compare(a, b, w, h, listOf(area(0.04f, 0.94f)))
        assertEquals(0, c.changed)
    }

    @Test
    fun aMostlyOpenScreenIsNotMostlyCovered() {
        val c = OpenView.compare(page(0), page(0), w, h, listOf(CoverArea(0.4f, 0.4f, 0.6f, 0.5f, 0.9f, CoverKind.Face)))
        assertFalse(OpenView.mostlyCovered(c, w, h))
    }
}
