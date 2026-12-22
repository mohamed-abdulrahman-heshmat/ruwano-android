package com.ruwano.launcher.core

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class CoverSlotsTest {
    private fun at(left: Float, top: Float) = CoverArea(left, top, left + 0.4f, top + 0.12f, 0.9f, CoverKind.Face)

    @Test fun `covers keep their windows when a new face comes first in the list`() {
        val old = listOf(at(0.06f, 0.64f), at(0.54f, 0.64f))
        val now = listOf(at(0.54f, 0.36f), at(0.06f, 0.36f), at(0.06f, 0.63f), at(0.54f, 0.63f))
        assertArrayEquals(intArrayOf(-1, -1, 0, 1), CoverSlots.match(old, now))
    }

    @Test fun `each window is used once, and one that is left over goes to a new cover`() {
        assertArrayEquals(intArrayOf(1, 0), CoverSlots.match(listOf(at(0.06f, 0.2f), at(0.06f, 0.6f)), listOf(at(0.06f, 0.6f), at(0.54f, 0.8f))))
        assertArrayEquals(intArrayOf(1), CoverSlots.match(listOf(at(0.06f, 0.2f), at(0.06f, 0.6f)), listOf(at(0.06f, 0.55f))))
        assertArrayEquals(intArrayOf(-1), CoverSlots.match(emptyList(), listOf(at(0.06f, 0.6f))))
        assertArrayEquals(intArrayOf(0), CoverSlots.match(listOf(null), listOf(at(0.06f, 0.6f))))
    }
}
