package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StaticBandsTest {
    private val w = 40
    private val h = 200

    /** A screen: a toolbar of [top] rows and a nav bar of [bottom] rows that stay, and a page between that moves by [shift]. */
    private fun screen(top: Int, bottom: Int, shift: Int): IntArray {
        val g = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            g[y * w + x] = when {
                y < top -> 0x112233 + x
                y >= h - bottom -> 0x445566 + x
                else -> 0x10000 * ((y + shift) * 7 % 255) + (x * 13 + (y + shift) * 29) % 251
            }
        }
        return g
    }

    @Test fun theBarsAboveAndBelowAreFound() {
        val bars = StaticBands.of(screen(30, 20, 0), screen(30, 20, 11), w, h)
        assertEquals(2, bars.size)
        assertEquals(30f / h, bars[0].bottom, 1e-4f)
        assertEquals((h - 20f) / h, bars[1].top, 1e-4f)
    }

    @Test fun aPageThatFillsTheScreenHasNoBars() {
        assertTrue(StaticBands.of(screen(0, 0, 0), screen(0, 0, 9), w, h).isEmpty())
    }

    @Test fun aScreenThatDidNotMoveHasNoBars() {
        assertTrue(StaticBands.of(screen(30, 20, 0), screen(30, 20, 0), w, h).isEmpty())
    }

    @Test fun aThinBarIsNotWorthLeavingOut() {
        val bars = StaticBands.of(screen(4, 0, 0), screen(4, 0, 5), w, h)
        assertTrue(bars.isEmpty())
    }
}
