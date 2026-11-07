package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeClock(var elapsed: Long = 0, var boot: String = "boot-1") : Clock {
    override fun elapsedMs() = elapsed
    override fun bootId() = boot
    fun advance(ms: Long) { elapsed += ms }
}

class LockEngineTest {
    private val clock = FakeClock()
    private fun engine(pin: String? = "1234") = LockEngine(clock, LockState(pin = pin))
    private val hour = 3_600_000L

    // ---- PIN ----
    @Test fun correctPinOk() = assertEquals(PinResult.Ok, engine().verifyPin("1234"))

    @Test fun emptyPinNeverMatches() {
        assertEquals(PinResult.Wrong, engine(pin = null).verifyPin(""))
        assertEquals(PinResult.Wrong, engine(pin = "").verifyPin(""))
    }

    @Test fun fiveWrongLocksThirtySecondsThenDoubles() {
        val e = engine()
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
        assertEquals(PinResult.Locked(30), e.verifyPin("0000"))
        assertEquals(PinResult.Locked(30), e.verifyPin("1234")) // even the right PIN is refused while locked
        clock.advance(30_000)
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
        assertEquals(PinResult.Locked(60), e.verifyPin("0000"))
    }

    @Test fun correctPinResetsFailCount() {
        val e = engine()
        repeat(4) { e.verifyPin("0000") }
        assertEquals(PinResult.Ok, e.verifyPin("1234"))
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
    }

    @Test fun lockoutDoesNotShrinkOnReboot() {
        val e = engine()
        repeat(5) { e.verifyPin("0000") }
        clock.boot = "boot-2"
        clock.elapsed = 5
        assertEquals(PinResult.Locked(30), e.verifyPin("1234"))
    }

    @Test fun changingPinNeedsCurrentPin() {
        val e = engine()
        assertFalse(e.setPin(null, "5678"))
        assertFalse(e.setPin("9999", "5678"))
        assertTrue(e.setPin("1234", "5678"))
        assertEquals(PinResult.Ok, e.verifyPin("5678"))
    }

    @Test fun firstPinNeedsNoOldOneButMustBeFourDigits() {
        val e = engine(pin = null)
        assertFalse(e.setPin(null, "123"))
        assertFalse(e.setPin(null, "12ab"))
        assertTrue(e.setPin(null, "1234"))
    }

    // ---- removal ----
    @Test fun guardianNeedsPinToStartRemoval() {
        val e = engine()
        assertEquals(RemovalResult.PinRejected(PinResult.Wrong), e.startRemoval(Mode.Guardian, "0000"))
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
        assertEquals(RemovalResult.Started, e.startRemoval(Mode.Guardian, "1234"))
    }

    @Test fun forgotPinStartsWithoutPin() {
        assertEquals(RemovalResult.Started, engine().startRemoval(Mode.Guardian, null, forgotPin = true))
    }

    @Test fun selfLockNeedsNoPermission() {
        assertEquals(RemovalResult.Started, engine(pin = null).startRemoval(Mode.SelfLock, null))
    }

    @Test fun cannotStartTwice() {
        val e = engine()
        e.startRemoval(Mode.SelfLock, null)
        assertEquals(RemovalResult.AlreadyRunning, e.startRemoval(Mode.SelfLock, null))
    }

    @Test fun becomesEligibleAfter48Hours() {
        val e = engine()
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(47 * hour)
        assertEquals(RemovalStatus.Counting(1 * hour), e.removalStatus())
        clock.advance(1 * hour)
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun cancelIsImmediateAndResets() {
        val e = engine()
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(10 * hour)
        e.cancelRemoval()
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
    }

    @Test fun rebootCreditsNothingForPowerOffGap() {
        val e = engine()
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(10 * hour)
        e.removalStatus()
        // reboot: monotonic clock restarts, new boot id; whatever the gap was, it is not credited
        clock.boot = "boot-2"
        clock.elapsed = 1000
        assertEquals(RemovalStatus.Counting(38 * hour), e.removalStatus())
        clock.advance(1 * hour)
        assertEquals(RemovalStatus.Counting(37 * hour), e.removalStatus())
    }

    @Test fun countdownSurvivesSavedAndRestoredState() {
        val e = engine()
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(5 * hour)
        e.removalStatus()
        val restored = LockEngine(clock, e.state) // same boot, same clock
        clock.advance(1 * hour)
        assertEquals(RemovalStatus.Counting(42 * hour), restored.removalStatus())
    }

    // ---- asymmetric locking ----
    @Test fun addingProtectionIsFreeReducingNeedsPin() {
        val e = engine()
        assertTrue(e.canSwitchMode(Mode.SelfLock, Mode.Guardian, null))
        assertFalse(e.canSwitchMode(Mode.Guardian, Mode.SelfLock, null))
        assertFalse(e.canSwitchMode(Mode.Guardian, Mode.SelfLock, "0000"))
        assertTrue(e.canSwitchMode(Mode.Guardian, Mode.SelfLock, "1234"))
    }
}
