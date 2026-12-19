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
}
