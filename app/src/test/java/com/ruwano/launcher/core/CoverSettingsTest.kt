package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverSettingsTest {
    @Test fun codecRoundTrip() {
        val s = CoverSettings(CoverStyle.Blur, 9, CoverSensitivity.Low, CoverWho.Faces, gray = true)
        assertEquals(s, CoverSettings.decode(s.encode()))
    }

    @Test fun damagedPartsFallBackOneByOne() {
        assertEquals(CoverSettings(), CoverSettings.decode(null))
        assertEquals(CoverSettings(), CoverSettings.decode("Nope,99,?,x,maybe"))
        assertEquals(CoverSettings(style = CoverStyle.Black), CoverSettings.decode("Black"))
    }

    @Test fun strengthFiveKeepsTheOldBlockSize() {
        // Before the setting existed a block was 12% of the longer side.
        assertEquals(12, CoverSettings().block(100, 60))
        assertTrue(CoverSettings(strength = 10).block(100, 60) > CoverSettings(strength = 1).block(100, 60))
        assertEquals(2, CoverSettings(strength = 1).block(4, 4))
    }

    @Test fun higherSensitivityCoversMore() {
        val weak = listOf(CoverArea(0.1f, 0.1f, 0.4f, 0.4f, 0.35f, CoverKind.Face))
        assertEquals(1, CoverRules.keep(weak, CoverSensitivity.Highest.strictness).size)
        assertEquals(0, CoverRules.keep(weak, CoverSensitivity.High.strictness).size)
    }
}
