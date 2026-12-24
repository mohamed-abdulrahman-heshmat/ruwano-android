package com.ruwano.launcher.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A secure window reaches the cover black; such a screen is covered whole (owner's phone, WhatsApp, 2026-12-19). */
class SecureScreenTest {
    private val w = 90
    private val h = 200
    private val black = 0xff000000.toInt()
    private val night = 0xff0b141a.toInt()

    private fun frame(fill: Int) = IntArray(w * h) { fill }

    /** Paints rows [from] until [to] fully white. */
    private fun IntArray.band(from: Int, to: Int) = apply { for (y in from until to) for (x in 0 until w) this[y * w + x] = -1 }

    @Test
    fun aBlackFrameIsBlank() {
        assertTrue(SecureScreen.blank(frame(black), w, h, skipTop = 10))
    }

    @Test
    fun aDarkThemePageIsNotBlank() {
        assertFalse(SecureScreen.blank(frame(night), w, h, skipTop = 10))
    }

    @Test
    fun aBlackThemePageWithTextIsNotBlank() {
        // Text lines: 10 white rows in 200 is a twentieth of the frame.
        val f = frame(black).band(40, 45).band(100, 105)
        assertFalse(SecureScreen.blank(f, w, h, skipTop = 10))
    }

    @Test
    fun anAppsBlackPageWithABackArrowAndANameIsNotBlank() {
        // A photo that is still loading in a black viewer: about one pixel in a hundred is not black.
        val f = frame(black)
        for (y in 16 until 24) for (x in 4 until 26) f[y * w + x] = -1
        assertFalse(SecureScreen.blank(f, w, h, skipTop = 10))
    }

    /** Paints the columns [xs] of the rows [ys] white. */
    private fun IntArray.box(xs: IntRange, ys: IntRange) = apply { for (y in ys) for (x in xs) this[y * w + x] = -1 }

    @Test
    fun aSideHandleOrAFloatingButtonOverASecureWindowIsStillBlank() {
        // One pixel in a hundred: a phone maker's handle on the right, then another app's floating button on the left.
        assertTrue(SecureScreen.blank(frame(black).box(86..89, 60..99), w, h, skipTop = 10))
        assertTrue(SecureScreen.blank(frame(black).box(0..12, 100..112), w, h, skipTop = 10))
    }

    @Test
    fun theSameInTheMiddleOrMuchAtTheSideIsNotBlank() {
        assertFalse(SecureScreen.blank(frame(black).box(40..52, 100..112), w, h, skipTop = 10))
        assertFalse(SecureScreen.blank(frame(black).box(0..12, 40..180), w, h, skipTop = 10))
    }

    @Test
    fun theCoverButtonIsLeftOutByItsPlace() {
        val f = frame(black)
        // Dragged to the middle, where nothing else is let through.
        for (y in 100 until 113) for (x in 40 until 53) f[y * w + x] = -1
        assertFalse(SecureScreen.blank(f, w, h, skipTop = 10))
        val button = CoverArea(39f / w, 99f / h, 54f / w, 114f / h, 1f, CoverKind.Person)
        assertTrue(SecureScreen.blank(f, w, h, skipTop = 10, covered = listOf(button)))
    }

    @Test
    fun theStatusBarAndNavigationBarDoNotCount() {
        val f = frame(black).band(0, 10).band(h - 12, h)
        assertTrue(SecureScreen.blank(f, w, h, skipTop = 10))
    }

    @Test
    fun aCoverInTheFrameIsLeftOut() {
        val f = frame(black).band(60, 90)
        assertFalse(SecureScreen.blank(f, w, h, skipTop = 10))
        val cover = CoverArea(0f, 0.29f, 1f, 0.46f, 1f, CoverKind.Face)
        assertTrue(SecureScreen.blank(f, w, h, skipTop = 10, covered = listOf(cover)))
    }

    @Test
    fun coversOverMostOfTheFrameTellNothing() {
        val cover = CoverArea(0f, 0f, 1f, 0.8f, 1f, CoverKind.Person)
        assertFalse(SecureScreen.blank(frame(black), w, h, skipTop = 10, covered = listOf(cover)))
    }

    @Test
    fun aShortFrameIsNotLookedAt() {
        assertFalse(SecureScreen.blank(IntArray(10), w, h, skipTop = 0))
    }

    @Test
    fun theCoverGoesUpOnlyAfterTheScreenStaysBlack() {
        val s = SecureCover(holdMs = 150, peekMs = 10_000, knownPeekMs = 30_000)
        assertFalse(s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 0))
        assertFalse(s.next(blank = true, settled = true, now = 1_100, wall = 50_100, screenWall = 0))
        assertTrue(s.next(blank = true, settled = true, now = 1_150, wall = 50_150, screenWall = 0))
    }

    @Test
    fun aMomentOfBlackIsNotCovered() {
        val s = SecureCover(holdMs = 150, peekMs = 10_000, knownPeekMs = 30_000)
        s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 0)
        s.next(blank = false, settled = true, now = 1_100, wall = 50_100, screenWall = 0)
        assertFalse(s.next(blank = true, settled = true, now = 1_200, wall = 50_200, screenWall = 0))
    }

    @Test
    fun aFrameThatStillShowsACoverIsNotJudged() {
        val s = SecureCover(holdMs = 0, peekMs = 10_000, knownPeekMs = 30_000)
        assertFalse(s.next(blank = true, settled = false, now = 1_000, wall = 50_000, screenWall = 0))
    }

    @Test
    fun anotherScreenTakesTheCoverDown() {
        val s = SecureCover(holdMs = 0, peekMs = 10_000, knownPeekMs = 30_000)
        assertTrue(s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 49_900))
        // The screen that opened before the cover went up is the secure one: it keeps the cover.
        assertTrue(s.next(blank = true, settled = true, now = 1_500, wall = 50_500, screenWall = 49_900))
        assertFalse(s.next(blank = true, settled = true, now = 2_000, wall = 51_000, screenWall = 50_800))
    }

    @Test
    fun theCoverComesDownToLookAgain() {
        val s = SecureCover(holdMs = 0, peekMs = 10_000, knownPeekMs = 30_000)
        assertTrue(s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 0))
        assertTrue(s.next(blank = false, settled = true, now = 10_999, wall = 59_999, screenWall = 0))
        assertFalse(s.next(blank = false, settled = true, now = 11_000, wall = 60_000, screenWall = 0))
        // Still black once the frame no longer shows it: up again.
        assertTrue(s.next(blank = true, settled = true, now = 11_200, wall = 60_200, screenWall = 0))
    }

    @Test
    fun withScreensHeardItLooksAgainLater() {
        val s = SecureCover(holdMs = 0, peekMs = 10_000, knownPeekMs = 30_000)
        assertTrue(s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 49_900))
        assertTrue(s.next(blank = false, settled = true, now = 30_999, wall = 79_999, screenWall = 49_900))
        assertFalse(s.next(blank = false, settled = true, now = 31_000, wall = 80_000, screenWall = 49_900))
    }

    @Test
    fun aScrollTakesTheCoverDown() {
        val s = SecureCover(holdMs = 0, peekMs = 10_000, knownPeekMs = 30_000)
        assertTrue(s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 0, scrolledAt = 900))
        assertFalse(s.next(blank = true, settled = true, now = 1_500, wall = 50_500, screenWall = 0, scrolledAt = 1_400))
    }

    @Test
    fun resetTakesItDown() {
        val s = SecureCover(holdMs = 0, peekMs = 10_000, knownPeekMs = 30_000)
        s.next(blank = true, settled = true, now = 1_000, wall = 50_000, screenWall = 0)
        s.reset()
        assertFalse(s.up)
    }

    @Test
    fun aPictureOfTheWindowUnderItSparesThePeek() {
        val c = SecureCover()
        c.next(blank = true, settled = true, now = 0, wall = 0, screenWall = 0)
        assertTrue(c.next(blank = true, settled = true, now = 200, wall = 200, screenWall = 0))
        // Still secure: the cover stays past the time it came down before to look again.
        assertTrue(c.next(blank = false, settled = true, now = 60_000, wall = 60_000, screenWall = 0, unseen = true))
        // It can be seen now: down at once.
        assertFalse(c.next(blank = false, settled = true, now = 60_100, wall = 60_100, screenWall = 0, unseen = false))
    }

    @Test
    fun anotherScreenTakesItDownWhateverThePictureSaid() {
        val c = SecureCover()
        c.next(blank = true, settled = true, now = 0, wall = 1_000, screenWall = 500)
        c.next(blank = true, settled = true, now = 200, wall = 1_200, screenWall = 500)
        assertTrue(c.up)
        assertFalse(c.next(blank = false, settled = true, now = 400, wall = 1_400, screenWall = 1_300, unseen = true))
    }
}
