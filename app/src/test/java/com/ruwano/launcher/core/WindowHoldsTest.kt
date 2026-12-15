package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowHoldsTest {
    @Test fun oneScreenSetsAndClears() {
        val holds = WindowHolds<Any>()
        val window = Any()
        assertTrue(holds.take(window))
        assertTrue(holds.give(window))
        assertEquals(0, holds.count(window))
    }

    @Test fun closingOneOfTwoKeepsTheFlag() {
        val holds = WindowHolds<Any>()
        val window = Any()
        assertTrue(holds.take(window))
        assertFalse(holds.take(window))
        assertFalse(holds.give(window))
        assertEquals(1, holds.count(window))
        assertTrue(holds.give(window))
    }

    @Test fun windowsAreCountedApart() {
        val holds = WindowHolds<Any>()
        val a = Any()
        val b = Any()
        assertTrue(holds.take(a))
        assertTrue(holds.take(b))
        assertTrue(holds.give(a))
        assertEquals(1, holds.count(b))
    }

    @Test fun anExtraReleaseDoesNothing() {
        val holds = WindowHolds<Any>()
        val window = Any()
        assertFalse(holds.give(window))
        assertTrue(holds.take(window))
    }
}
