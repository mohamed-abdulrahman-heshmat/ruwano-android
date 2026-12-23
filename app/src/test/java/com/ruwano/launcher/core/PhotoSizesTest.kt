package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PhotoSizesTest {
    /** A face in the middle of a photo of the left ([x] 0.06) or the right column (0.54), 0.4 wide. */
    private fun card(x: Float, top: Float, bottom: Float, above: Int = 255, below: Int = 255): CoverArea {
        val face = CoverArea(x + 0.15f, bottom - 0.10f, x + 0.27f, bottom - 0.04f, 0.9f, CoverKind.Face)
        return face.copy(photo = Extent(x, top, x + 0.4f, bottom, above, below))
    }

    private val seen = listOf(card(0.06f, 0.35f, 0.47f), card(0.54f, 0.35f, 0.47f), card(0.06f, 0.63f, 0.75f))

    private fun sizes(found: List<CoverArea> = seen) = PhotoSizes().apply { learn(found) }

    @Test fun `an edge that was under a cover is put where the other photos have it`() {
        // The owner's phone, 2026-12-22: the photo ended at an old cover, 52 pixels up over the button of the card above.
        val tall = sizes().fit(card(0.54f, 0.486f, 0.669f, above = PhotoBounds.UNDER), moving = false).photo!!
        assertEquals(0.549f, tall.top, 0.002f)
        assertEquals(listOf(255, 255), listOf(tall.above, tall.below))
        assertEquals(0.669f, tall.bottom, 0f)
        // And one whose lower part lay under an old cover: its photo is as long as the others.
        val head = card(0.06f, 0.313f, 0.385f, below = PhotoBounds.UNDER).copy(top = 0.32f, bottom = 0.38f)
        val short = sizes().fit(head, moving = false).photo!!
        assertEquals(0.313f, short.top, 0f)
        assertEquals(0.433f, short.bottom, 0.002f)
    }

    @Test fun `an edge that was seen, or has nothing to go by, stays`() {
        for (a in listOf(card(0.06f, 0.40f, 0.525f), card(0.06f, 0.40f, 0.50f), card(0.06f, 0.40f, 0.51f, -2, -2))) assertSame(a, sizes().fit(a, moving = true))
        val under = card(0.06f, 0.40f, 0.60f, above = PhotoBounds.UNDER)
        assertSame(under, sizes(emptyList()).fit(under, moving = true))
        // One photo seen is no rule, and the same one counts once.
        assertSame(under, sizes(listOf(seen[0], seen[0])).fit(under, moving = true))
        // A feed: its photos have different heights.
        val feed = listOf(0.12f, 0.12f, 0.20f, 0.30f).mapIndexed { i, high -> card(0.06f, i * 0.2f, i * 0.2f + high) }
        assertSame(under, sizes(feed).fit(under, moving = true))
        // Photos of another width.
        val wide = under.copy(photo = under.photo!!.copy(left = 0f, right = 1f))
        assertSame(wide, sizes().fit(wide, moving = true))
        assertSame(under, sizes().apply { reset() }.fit(under, moving = true))
    }

    @Test fun `an edge against another grey than the page is not the photo's`() {
        // The owner's phone, 2026-12-23: a pale block of an old cover ended the photo 24 pixels short.
        val short = card(0.06f, 0.380f, 0.463f, below = 250).copy(top = 0.385f, bottom = 0.44f)
        assertEquals(0.50f, sizes(seen + short).fit(short, moving = true).photo!!.bottom, 0.002f)
        // On a still page it can end at the app's tabs, which are not covered.
        assertSame(short, sizes().fit(short, moving = false))
        // Too long is too long on any page.
        assertEquals(0.52f, sizes().fit(card(0.06f, 0.40f, 0.60f, above = 200).copy(top = 0.53f), moving = false).photo!!.top + 0.04f, 0.002f)
    }

    @Test fun `a photo that seems whole and is longer than the others ends where the others do`() {
        // The owner's phone, 2026-12-23: an old cover hid the gap to the card above, and the photo took in its button.
        val long = card(0.06f, 0.580f, 0.767f, above = 200).copy(top = 0.66f, bottom = 0.74f)
        assertEquals(0.647f, sizes().fit(long, moving = true).photo!!.top, 0.002f)
        // Neither edge was seen: the end the face is in.
        val unseen = long.copy(photo = long.photo!!.copy(above = 251, below = -1), top = 0.60f, bottom = 0.68f)
        assertEquals(0.70f, sizes().fit(unseen, moving = true).photo!!.bottom, 0.002f)
        // The face can be in either end of it: nobody knows.
        val middle = card(0.06f, 0.580f, 0.767f, above = 200, below = 200).copy(top = 0.66f, bottom = 0.69f)
        assertSame(middle, sizes().fit(middle, moving = true))
    }

    @Test fun `a photo whose two edges were seen is as high as it is`() {
        // The first picture of an article above a row of small ones: cut to their height, its cover left the face later.
        val tall = card(0.06f, 0.40f, 0.75f).copy(top = 0.42f, bottom = 0.50f)
        for (moving in listOf(true, false)) assertSame(tall, sizes().fit(tall, moving))
    }

    @Test fun `photos of one column are as high as they are`() {
        // A feed: two of one height by chance, then a higher one that goes on under the tabs.
        fun post(top: Float, bottom: Float, below: Int = 255) =
            card(0f, top, bottom, below = below).let { it.copy(photo = it.photo!!.copy(right = 1f)) }
        val next = post(0.40f, 0.87f, below = PhotoBounds.UNDER).copy(top = 0.42f, bottom = 0.50f)
        for (moving in listOf(true, false)) assertSame(next, sizes(listOf(post(0f, 0.34f), post(0.4f, 0.74f))).fit(next, moving))
        // A wall of pictures: two of three alike is chance.
        val wall = listOf(card(0.06f, 0f, 0.2f), card(0.54f, 0f, 0.2f), card(0.06f, 0.25f, 0.6f))
        val under = card(0.54f, 0.40f, 0.87f, below = PhotoBounds.UNDER).copy(top = 0.42f, bottom = 0.50f)
        assertSame(under, sizes(wall).fit(under, moving = false))
    }

    @Test fun `an edge that was not seen is known on a black page too`() {
        val dark = seen.map { a -> a.copy(photo = a.photo!!.copy(above = 0, below = 0)) }
        val under = card(0.54f, 0.486f, 0.669f, above = PhotoBounds.UNDER, below = 0)
        assertEquals(0.549f, sizes(dark).fit(under, moving = false).photo!!.top, 0.002f)
    }

    @Test fun `one photo seen again after a scroll is still one photo`() {
        val under = card(0.06f, 0.40f, 0.60f, above = PhotoBounds.UNDER)
        val sizes = PhotoSizes()
        sizes.learn(listOf(card(0.06f, 0.35f, 0.47f)), scrolled = 0f)
        sizes.learn(listOf(card(0.06f, 0.30f, 0.42f)), scrolled = 0.05f)
        assertSame(under, sizes.fit(under, moving = true))
        // The next one of the page, where the first one was.
        sizes.learn(listOf(card(0.06f, 0.35f, 0.47f)), scrolled = 0.28f)
        assertEquals(0.48f, sizes.fit(under, moving = true).photo!!.top, 0.002f)
    }

    @Test fun `a small picture at the side of the column keeps its own width`() {
        val wide = listOf(0.1f, 0.5f).map { y -> card(0.06f, y, y + 0.3f).let { it.copy(photo = it.photo!!.copy(right = 0.94f)) } }
        val small = CoverArea(0.08f, 0.82f, 0.16f, 0.87f, 0.9f, CoverKind.Face, photo = Extent(0.06f, 0.81f, 0.18f, 0.88f, 255, 255))
        assertSame(small, sizes(wide).fit(small, moving = true))
    }

    @Test fun `a side that an old cover hid is where the photos above and below have it`() {
        val narrow = card(0.54f, 0.35f, 0.47f).let { it.copy(photo = it.photo!!.copy(right = 0.84f)) }
        val known = seen + card(0.54f, 0.63f, 0.75f)
        assertEquals(0.94f, sizes(known + narrow).fit(narrow, moving = true).photo!!.right, 1e-6f)
        assertSame(narrow, sizes(known).fit(narrow, moving = false))
        assertSame(narrow, sizes().fit(narrow, moving = true))
    }

    @Test fun `a face the photo would not hold keeps what was found`() {
        val a = card(0.06f, 0.40f, 0.60f, above = PhotoBounds.UNDER)
        val whole = a.copy(top = 0.41f, bottom = 0.59f)
        assertSame(whole, sizes().fit(whole, moving = true))
    }
}
