package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinAndCodecTest {
    private val hasher = PinHasher(iterations = 1)

    @Test fun hashIsSaltedSoTwoHashesDiffer() {
        assertNotEquals(hasher.hash("1234"), hasher.hash("1234"))
    }

    @Test fun verifyAcceptsRightPinOnly() {
        val h = hasher.hash("1234")
        assertTrue(hasher.verify("1234", h))
        assertFalse(hasher.verify("1235", h))
    }

    @Test fun arabicIndicAndExtendedDigitsNormalise() {
        assertEquals("0123456789", hasher.normalize("٠١٢٣٤٥٦٧٨٩"))
        assertEquals("0123456789", hasher.normalize("۰۱۲۳۴۵۶۷۸۹"))
    }

    @Test fun validityNeedsFourOrMoreDigits() {
        assertTrue(hasher.isValid("1234"))
        assertTrue(hasher.isValid("١٢٣٤"))
        assertFalse(hasher.isValid("123"))
        assertFalse(hasher.isValid("12a4"))
        assertFalse(hasher.isValid(""))
    }

    @Test fun malformedStoredHashIsRejectedNotThrown() {
        assertFalse(hasher.verify("1234", "garbage"))
        assertFalse(hasher.verify("1234", "x:y:z"))
        assertFalse(hasher.verify("1234", "1:%%%:%%%"))
    }

    @Test fun codecRoundTripsEveryField() {
        val s = LockState(
            pinHash = hasher.hash("1234"),
            fails = 3,
            lockRemainingMs = 45_000,
            removal = RemovalState(1_000, 172_800_000),
            lastElapsedMs = 99_999,
            bootId = "bc7",
        )
        assertEquals(s, LockStateCodec.decode(LockStateCodec.encode(s)))
    }

    @Test fun codecHandlesEmptyAndGarbage() {
        assertEquals(LockState(), LockStateCodec.decode(null))
        assertEquals(LockState(), LockStateCodec.decode(""))
        val d = LockStateCodec.decode("fails=notanumber\nlockRemainingMs=-5\nremovalCredited=1\n")
        assertEquals(0, d.fails)
        assertEquals(0L, d.lockRemainingMs)
        assertNull(d.removal) // removalTotal is missing
    }

    @Test fun codecClampsCreditedToTotal() {
        val d = LockStateCodec.decode("removalCredited=500\nremovalTotal=100\n")
        assertEquals(RemovalState(100, 100), d.removal)
    }
}
