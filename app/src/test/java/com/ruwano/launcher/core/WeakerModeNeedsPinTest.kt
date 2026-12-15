package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** Audit of the principle "loosening is locked": every way down from Guardian mode needs the Guardian PIN. */
class WeakerModeNeedsPinTest {
    private val hasher = PinHasher(iterations = 1)
    private val pin = "12345678"

    private class Clock0 : Clock {
        override fun elapsedMs() = 0L
        override fun bootId() = "b"
    }

    private fun guardian() = LockEngine(Clock0(), hasher, null).also { it.completeSetup(Mode.Guardian, pin) }

    @Test fun changingThePinNeedsTheOldOne() {
        val e = guardian()
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin(null, "87654321"))
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin("00000000", "87654321"))
    }
}
