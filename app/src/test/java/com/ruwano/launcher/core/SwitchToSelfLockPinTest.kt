package com.ruwano.launcher.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A Guardian cannot become "On my own" without the Guardian PIN: no PIN or a wrong one changes nothing. */
class SwitchToSelfLockPinTest {
    private val hasher = PinHasher(iterations = 1)
    private val pin = "12345678"

    private class Clock0 : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun bootId() = "b"
    }

    private fun guardian(clock: Clock = Clock0()) = LockEngine(clock, hasher, null).also {
        assertEquals(SetupResult.Ok, it.completeSetup(Mode.Guardian, pin))
    }

    @Test fun noPinChangesNothing() {
        val e = guardian()
        assertEquals(SwitchResult.PinRejected(PinResult.Wrong), e.switchMode(Mode.SelfLock))
        assertEquals(Mode.Guardian, e.mode)
        assertNotNull(e.state.pinHash)
    }

    @Test fun aWrongPinChangesNothingAndCounts() {
        val e = guardian()
        assertEquals(SwitchResult.PinRejected(PinResult.Wrong), e.switchMode(Mode.SelfLock, pin = "87654321"))
        assertEquals(Mode.Guardian, e.mode)
        assertEquals(1, e.state.fails)
    }

    @Test fun wrongTriesStartTheSameWaitAsEveryOtherPinScreen() {
        val clock = Clock0()
        val e = guardian(clock)
        repeat(LockEngine.MAX_FAILS - 1) { e.switchMode(Mode.SelfLock, pin = "87654321") }
        val locked = e.switchMode(Mode.SelfLock, pin = "87654321")
        assertTrue(locked is SwitchResult.PinRejected && locked.result is PinResult.Locked)
        // While it waits, even the right PIN is refused, here and on the plain PIN check.
        assertTrue(e.switchMode(Mode.SelfLock, pin = pin) is SwitchResult.PinRejected)
        assertTrue(e.verifyPin(pin) is PinResult.Locked)
        assertEquals(Mode.Guardian, e.mode)
        clock.now = 31_000
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = pin))
    }

    @Test fun theRightPinSwitchesAndClearsThePin() {
        val e = guardian()
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = pin))
        assertEquals(Mode.SelfLock, e.mode)
        assertNull(e.state.pinHash)
    }

    @Test fun aRunningTurnOffWaitBlocksTheSwitchEvenWithThePin() {
        val e = guardian()
        assertEquals(RemovalResult.Started, e.startRemoval(pin))
        assertEquals(SwitchResult.RemovalPending, e.switchMode(Mode.SelfLock, pin = pin))
        assertEquals(Mode.Guardian, e.mode)
    }

    @Test fun theTrialHasNoPinToAsk() {
        val e = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock))
    }

    // ---- the words the prompt shows ----
    private fun strings(dir: String): String {
        val relative = "src/main/res/$dir/strings.xml"
        return listOf(File(relative), File("app/$relative")).first { it.exists() }.readText()
    }

    @Test fun thePromptExplainsItselfInBothLanguages() {
        assertTrue(strings("values").contains("name=\"prompt_switch_hint\">Enter the Guardian PIN"))
        assertTrue(strings("values-ar").contains("name=\"prompt_switch_hint\">أدخل رمز PIN"))
    }

    @Test fun theSwitchToAGuardianSaysTheWaitsEndAndAPinIsChosenNext() {
        val en = strings("values")
        assertTrue(en.contains("name=\"confirm_to_guardian\">A Guardian will hold a PIN, chosen on the next screen. Any wait you started"))
        assertTrue(en.contains("is cancelled"))
        val ar = strings("values-ar")
        assertTrue(ar.contains("name=\"confirm_to_guardian\">سيحمل المشرف رمز PIN"))
        assertTrue(ar.contains("يُلغى"))
    }
}
