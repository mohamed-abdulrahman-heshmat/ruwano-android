package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
        assertEquals(hasher.normalize("١٢٣٤"), hasher.normalize("1234"))
    }

    @Test fun validityNeedsEightToSixteenDigits() {
        assertFalse(hasher.isValid("1234567")) // 7
        assertTrue(hasher.isValid("12345678")) // 8
        assertTrue(hasher.isValid("1234567890123456")) // 16
        assertFalse(hasher.isValid("12345678901234567")) // 17
        assertTrue(hasher.isValid("١٢٣٤٥٦٧٨")) // 8 Arabic-Indic digits count like Latin ones
        assertFalse(hasher.isValid("١٢٣٤٥٦٧")) // 7
        assertFalse(hasher.isValid("١٢٣٤٥٦٧٨٩٠١٢٣٤٥٦٧")) // 17: the limit applies after normalising
        assertFalse(hasher.isValid("1234"))
        assertFalse(hasher.isValid("1234567a"))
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
            mode = Mode.Guardian,
        )
        assertEquals(s, LockStateCodec.decode(LockStateCodec.encode(s)))
    }

    @Test fun codecRoundTripsEachMode() {
        for (mode in listOf(Mode.Guardian, Mode.SelfLock)) {
            val s = LockState(pinHash = if (mode == Mode.Guardian) hasher.hash("1234") else null, mode = mode)
            assertEquals(s, LockStateCodec.decode(LockStateCodec.encode(s)))
        }
        val firstRun = LockState(bootId = "bc1", lastElapsedMs = 7)
        assertEquals(firstRun, LockStateCodec.decode(LockStateCodec.encode(firstRun)))
    }

    @Test fun encodeAlwaysWritesAModeLine() {
        assertTrue(LockStateCodec.encode(LockState()).contains("mode=unset\n"))
        assertTrue(LockStateCodec.encode(LockState(mode = Mode.Guardian)).contains("mode=guardian\n"))
        assertTrue(LockStateCodec.encode(LockState(mode = Mode.SelfLock)).contains("mode=selflock\n"))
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

    // ---- the load table ----
    @Test fun blankOrMissingTextIsFirstRun() {
        assertNull(LockStateCodec.decode(null).mode)
        assertNull(LockStateCodec.decode("   \n").mode)
    }

    @Test fun modeUnsetIsFirstRun() {
        assertNull(LockStateCodec.decode("mode=unset\nbootId=bc1\n").mode)
    }

    @Test fun modeUnsetWithAPinHashIsGuardian() {
        assertEquals(Mode.Guardian, LockStateCodec.decode("mode=unset\npinHash=1:a:b\n").mode)
    }

    @Test fun namedModesLoadAsThatMode() {
        assertEquals(Mode.Guardian, LockStateCodec.decode("mode=guardian\n").mode)
        assertEquals(Mode.SelfLock, LockStateCodec.decode("mode=selflock\n").mode)
    }

    @Test fun noModeLineWithAPinHashIsGuardian() {
        assertEquals(Mode.Guardian, LockStateCodec.decode("pinHash=1:a:b\nfails=1\n").mode)
    }

    @Test fun noModeLineWithoutAPinHashIsGuardian() {
        // Every build writes the mode line: text without it is damaged, and damaged is never a first run.
        assertEquals(Mode.Guardian, LockStateCodec.decode("fails=1\nbootId=bc1\n").mode)
    }

    @Test fun textWithNoReadableLineIsGuardian() {
        assertEquals(Mode.Guardian, LockStateCodec.decode("garbage without equals").mode)
        assertEquals(Mode.Guardian, LockStateCodec.decode("=x\n").mode)
    }

    @Test fun everySavedStateLoadsBackAsItsMode() {
        for (mode in listOf(null, Mode.Guardian, Mode.SelfLock, Mode.Test)) {
            assertEquals(mode, LockStateCodec.decode(LockStateCodec.encode(LockState(mode = mode))).mode)
        }
    }

    @Test fun unreadableModeValueIsGuardian() {
        assertEquals(Mode.Guardian, LockStateCodec.decode("mode=banana\n").mode)
        assertEquals(Mode.Guardian, LockStateCodec.decode("mode=\n").mode)
        assertEquals(Mode.Guardian, LockStateCodec.decode("mode=GUARDIAN\n").mode) // exact match only
    }

    @Test fun theTurnOffConfirmationNamesTheWaitThisPhoneHas() {
        assertEquals(RemovalWait.Day, RemovalWait.of(24L * 3600 * 1000))
        assertEquals(RemovalWait.TwoDays, RemovalWait.of(LockEngine.REMOVAL_MS))
        assertEquals(RemovalWait.Week, RemovalWait.of(7L * 24 * 3600 * 1000))
        // Every wait a Self-lock setup can choose has its own wording.
        assertEquals(3, LockEngine.ALLOWED_DELAYS_MS.map { RemovalWait.of(it) }.toSet().size)
    }

    @Test fun unreadableModeNeverLooksLikeFirstRun() {
        // First run (setup) is shown only when no mode is saved; an unreadable one is not "none".
        assertNotNull(LockStateCodec.decode("mode=banana\n").mode)
    }
}
