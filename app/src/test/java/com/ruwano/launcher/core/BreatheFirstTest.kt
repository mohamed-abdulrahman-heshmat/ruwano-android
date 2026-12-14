package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BreatheFirstTest {
    @Test
    fun theBreathIsLongerLateAtNight() {
        assertEquals(BreatheFirst.DAY_SECONDS, BreatheFirst.seconds(20 * 60))
        assertEquals(BreatheFirst.NIGHT_SECONDS, BreatheFirst.seconds(23 * 60 + 30))
        assertEquals(BreatheFirst.NIGHT_SECONDS, BreatheFirst.seconds(30))
        assertEquals(BreatheFirst.DAY_SECONDS, BreatheFirst.seconds(60))
    }

    @Test
    fun choiceIsSavedAndReadBack() {
        val p = AppPrefs().setBreatheFirst("com.instagram.android", true).setBreatheFirst("com.zhiliaoapp.musically", true)
        val back = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertTrue(BreatheFirst.asks(back, "com.instagram.android"))
        assertFalse(BreatheFirst.asks(back.setBreatheFirst("com.instagram.android", false), "com.instagram.android"))
    }

    @Test
    fun anOlderSaveWithoutTheKeyAsksForNothing() {
        val old = AppPrefsCodec.encode(AppPrefs()).lines().filterNot { it.startsWith("breathe=") }.joinToString("\n")
        assertTrue(AppPrefsCodec.decode(old).breatheFirst.isEmpty())
    }

    @Test
    fun aRemovedAppIsDropped() {
        val p = AppPrefs().setBreatheFirst("a", true).setBreatheFirst("b", true).prune(setOf("a"), 0)
        assertEquals(setOf("a"), p.breatheFirst)
    }
}
