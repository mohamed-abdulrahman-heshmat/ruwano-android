package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsOffWaitTest {
    @Test fun turnOffWaitsAndCanBeCancelled() {
        val on = AppPrefs(dnsEnabled = true)
        val waiting = on.requestDnsOff(1000)
        assertTrue(waiting.dnsEnabled)
        assertFalse(waiting.dnsOffDue(999))
        assertTrue(waiting.dnsOffDue(1000))
        // A second request does not move the time.
        assertEquals(waiting, waiting.requestDnsOff(5000))
        assertNull(waiting.cancelDnsOff().dnsOffAtMs)
    }

    @Test fun nothingToWaitForWhenTheFilterIsOff() {
        assertNull(AppPrefs().requestDnsOff(1000).dnsOffAtMs)
        assertFalse(AppPrefs(dnsOffAtMs = 1).dnsOffDue(10))
    }

    @Test fun switchingTheFilterClearsTheWait() {
        val waiting = AppPrefs(dnsEnabled = true).requestDnsOff(1000)
        assertNull(waiting.setDnsEnabled(false).dnsOffAtMs)
        assertNull(waiting.setDnsEnabled(true).dnsOffAtMs)
    }

    @Test fun codecKeepsTheWait() {
        val waiting = AppPrefs(dnsEnabled = true).requestDnsOff(1234)
        assertEquals(waiting, AppPrefsCodec.decode(AppPrefsCodec.encode(waiting)))
        assertNull(AppPrefsCodec.decode("dns=true\ndnsoff=junk").dnsOffAtMs)
    }
}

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
