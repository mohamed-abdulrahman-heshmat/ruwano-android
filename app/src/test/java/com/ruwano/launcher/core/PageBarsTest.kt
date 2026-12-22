package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PageBarsTest {
    private val w = 90
    private val h = 200
    private val bars = PageBars()

    /** A page scrolled to [at] between a bar of 20 rows above and one of 24 below; the clock in the first 8 rows runs. */
    private fun frame(at: Int, clock: Int = at): IntArray = IntArray(w * h) { i ->
        val y = i / w
        val x = i % w
        when {
            y < 8 -> if (x < 20) clock * 7 + x else 0
            y < 20 -> 1000 + x
            y >= h - 24 -> 2000 + x
            else -> 5000 + (y + at) * 31 + x
        }
    }

    private fun scroll(from: Int, to: Int, covered: List<CoverArea> = emptyList()) =
        bars.moved(frame(from), frame(to), w, h, covered, to - from, skipTop = 8)

    private fun cover(top: Float, bottom: Float, carried: Boolean = true) =
        CoverArea(0.1f, top, 0.5f, bottom, 0.9f, CoverKind.Face, carried = carried)

    @Test fun `a cover carried under a bar is cut at the page, and goes when all of it is there`() {
        scroll(0, 20)
        scroll(20, 40)
        assertEquals(0.10f, bars.top, 1e-6f)
        assertEquals(0.88f, bars.bottom, 1e-6f)
        val c = cover(0.8f, 1f)
        assertEquals(0.88f, bars.clip(c, c)!!.bottom, 1e-6f)
        assertNull(bars.clip(cover(0.9f, 1f), c))
        val inside = cover(0.3f, 0.5f)
        assertSame(inside, bars.clip(inside, inside))
    }

    @Test fun `a face that a look found in a bar keeps its cover`() {
        scroll(0, 20)
        scroll(20, 40)
        val avatar = cover(0.05f, 0.09f, carried = false)
        assertSame(avatar, bars.clip(avatar, avatar))
    }

    @Test fun `one move does not make a bar, and another page starts anew`() {
        scroll(0, 40)
        assertEquals(1f, bars.bottom, 0f)
        scroll(40, 60)
        assertEquals(0.88f, bars.bottom, 1e-6f)
        bars.reset()
        assertEquals(0f, bars.top, 0f)
        assertEquals(1f, bars.bottom, 0f)
    }

    @Test fun `the bars are known again after a swipe that changes most of the screen, not on another page`() {
        fun stay(a: IntArray, b: IntArray, covered: List<CoverArea> = emptyList()) = bars.inBoth(a, b, w, h, covered, skipTop = 8)
        // Nothing learnt yet.
        assertFalse(stay(frame(0), frame(170)))
        scroll(0, 20)
        scroll(20, 40)
        assertTrue(stay(frame(40), frame(210)))
        // A cover over one of them hides it: the other one tells.
        assertTrue(stay(frame(40), frame(210), listOf(cover(0.05f, 0.09f))))
        assertFalse(stay(frame(40), frame(210), listOf(cover(0f, 1f))))
        // Another page with the same tabs below and its own title above, and another app.
        val title = frame(210).also { for (i in 8 * w until 20 * w) it[i] = 7 }
        assertFalse(stay(frame(40), title))
        assertFalse(stay(frame(40), IntArray(w * h) { 3 }))
        // Hardly a title at all beside high tabs: it is asked on its own.
        val low = PageBars()
        fun thin(at: Int) = frame(at).also { for (y in 16 until 20) for (x in 0 until w) it[y * w + x] = 5000 + (y + at) * 31 + x }
        low.moved(thin(0), thin(20), w, h, emptyList(), 20, skipTop = 8)
        low.moved(thin(20), thin(40), w, h, emptyList(), 20, skipTop = 8)
        assertEquals(0.08f, low.top, 1e-6f)
        val gone = thin(210).also { for (i in 8 * w until 16 * w) it[i] = 7 }
        assertFalse(low.inBoth(thin(40), gone, w, h, emptyList(), skipTop = 8))
        assertTrue(low.inBoth(thin(40), thin(210), w, h, emptyList(), skipTop = 8))
    }

    @Test fun `a photo that ends at a bar goes on under it`() {
        val a = cover(0.8f, 0.87f).copy(photo = Extent(0.1f, 0.78f, 0.5f, 0.88f, 255, 255))
        assertSame(a, bars.seen(a))
        scroll(0, 20)
        scroll(20, 40)
        assertEquals(listOf(255, PhotoBounds.UNDER), bars.seen(a).photo!!.let { listOf(it.above, it.below) })
        val high = a.copy(photo = a.photo!!.copy(top = 0.105f, bottom = 0.3f))
        assertEquals(listOf(PhotoBounds.UNDER, 255), bars.seen(high).photo!!.let { listOf(it.above, it.below) })
        for (p in listOf(a.photo!!.copy(top = 0.4f, bottom = 0.5f), a.photo!!.copy(top = 0.02f, bottom = 0.08f))) {
            val b = a.copy(photo = p)
            assertSame(b, bars.seen(b))
        }
    }

    @Test fun `rows under a cover are never taken for a bar`() {
        val low = listOf(cover(0.7f, 0.95f))
        scroll(0, 20, low)
        scroll(20, 40, low)
        // Only the 9 rows below the cover are known not to move.
        assertEquals(0.955f, bars.bottom, 1e-6f)
    }

    @Test fun `a cover that lay on a bar for a while does not keep the bar from being learnt`() {
        val low = listOf(cover(0.7f, 0.95f))
        scroll(0, 20, low)
        scroll(20, 40, low)
        scroll(40, 60)
        scroll(60, 80)
        assertEquals(0.88f, bars.bottom, 1e-6f)
    }

    @Test fun `a cover left on a bar does not hide it once it was seen, and one late frame does not undo it`() {
        scroll(0, 20)
        // From here on a cover lies on the bar above and on the one below.
        val on = listOf(cover(0.06f, 0.2f), cover(0.8f, 0.95f))
        scroll(20, 40, on)
        scroll(40, 60, on)
        assertEquals(0.10f, bars.top, 1e-6f)
        assertEquals(0.88f, bars.bottom, 1e-6f)
        scroll(60, 80)
        scroll(80, 100)
        // A frame that still shows a cover on the bar, which nobody says is there.
        val late = frame(120).also { for (i in 15 * w until 18 * w) it[i] = 7 }
        bars.moved(frame(100), late, w, h, emptyList(), 20, skipTop = 8)
        assertEquals(0.10f, bars.top, 1e-6f)
        // Nor do two, once it stayed for longer.
        for (at in 100..240 step 20) scroll(at, at + 20)
        for (i in 0..1) bars.moved(frame(260), late, w, h, emptyList(), 20, skipTop = 8)
        assertEquals(0.10f, bars.top, 1e-6f)
    }

    @Test fun `a bar that goes away is let go after three moves`() {
        for (at in 0..200 step 20) scroll(at, at + 20)
        assertEquals(0.10f, bars.top, 1e-6f)
        // The page fills its place, as under the address bar of a browser.
        fun full(at: Int) = frame(at).also { for (i in 8 * w until 20 * w) it[i] = 5000 + (i / w + at) * 31 + i % w }
        for (at in 220..260 step 20) bars.moved(full(at), full(at + 20), w, h, emptyList(), 20, skipTop = 8)
        assertEquals(0f, bars.top, 0f)
        assertEquals(0.88f, bars.bottom, 1e-6f)
    }

    @Test fun `all of a face that a look found stays covered, its photo ends at the bar`() {
        // A bar that hid on a scroll is still known, and the face that came in its place was cut open.
        scroll(0, 20)
        scroll(20, 40)
        val face = cover(0.07f, 0.2f, carried = false)
        assertEquals(0.07f, bars.clip(cover(0.02f, 0.3f), face)!!.top, 1e-6f)
        // Carried by a scroll it goes under the bar with the page.
        assertEquals(0.10f, bars.clip(cover(0.02f, 0.3f), face.copy(carried = true))!!.top, 1e-6f)
        val low = cover(0.8f, 0.9f, carried = false)
        assertEquals(0.9f, bars.clip(cover(0.7f, 0.95f), low)!!.bottom, 1e-6f)
        assertEquals(0.88f, bars.clip(cover(0.7f, 0.95f), cover(0.75f, 0.85f, carried = false))!!.bottom, 1e-6f)
    }

    @Test fun `a scroll marks what it moved`() {
        val found = cover(0.3f, 0.5f, carried = false)
        assertEquals(true, CoverRules.shift(found, 0.1f)!!.carried)
        assertEquals(false, CoverRules.shift(found, 0f)!!.carried)
    }
}
