package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test fun everyWeakerModeIsRefusedWithoutThePin() {
        val e = guardian()
        assertEquals(SwitchResult.PinRejected(PinResult.Wrong), e.switchMode(Mode.SelfLock))
        assertEquals(Mode.Guardian, e.mode)
        assertNotNull(e.state.pinHash)
    }

    @Test fun theTrialCannotBeEnteredFromARealModeEvenWithThePin() {
        val e = guardian()
        assertEquals(SwitchResult.NotAllowed, e.switchMode(Mode.Test, pin = pin))
        assertEquals(Mode.Guardian, e.mode)
        val own = LockEngine(Clock0(), hasher, null).also { it.completeSetup(Mode.SelfLock) }
        assertEquals(SwitchResult.NotAllowed, own.switchMode(Mode.Test))
        assertEquals(Mode.SelfLock, own.mode)
    }

    @Test fun changingThePinNeedsTheOldOne() {
        val e = guardian()
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin(null, "87654321"))
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin("00000000", "87654321"))
    }

    @Test fun startingTheTurnOffWaitNeedsThePinUnlessForgotten() {
        val e = guardian()
        assertEquals(RemovalResult.PinRejected(PinResult.Wrong), e.startRemoval())
        // Forgot PIN starts the same 48-hour wait and nothing else: the mode and the PIN stay.
        assertEquals(RemovalResult.Started, e.startRemoval(forgotPin = true))
        assertEquals(Mode.Guardian, e.mode)
        assertEquals(SwitchResult.RemovalPending, e.switchMode(Mode.SelfLock, pin = pin))
    }

    @Test fun strongerSwitchesNeedNoPin() {
        val self = LockEngine(Clock0(), hasher, null).also { it.completeSetup(Mode.SelfLock) }
        assertEquals(SwitchResult.Ok, self.switchMode(Mode.Guardian, newPin = pin))
    }
}
