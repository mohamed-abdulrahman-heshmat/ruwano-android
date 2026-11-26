package com.ruwano.launcher.core

import com.ruwano.launcher.data.LooseningConfirm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The role rules after the review patches: a PIN only in Guardian mode (8 to 16 digits), Self-lock with waits and no
 * PIN, the trial at once. Loosening waits 90 minutes and then asks once more within an hour; the full stop uses the
 * wait chosen at setup.
 */
class LooseningRulesTest {
    private val hasher = PinHasher(iterations = 1)
    private val minute = 60_000L
    private val hour = 60 * minute

    private class Clock0 : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun bootId() = "b"
    }

    private fun pin(length: Int) = "1234567890123456789".take(length)

    // ---- PIN length: 7 / 8 / 16 / 17 ----
    @Test fun guardianSetupAcceptsOnlyEightToSixteenDigits() {
        assertEquals(SetupResult.InvalidPin, LockEngine(Clock0(), hasher, null).completeSetup(Mode.Guardian, pin(7)))
        assertEquals(SetupResult.Ok, LockEngine(Clock0(), hasher, null).completeSetup(Mode.Guardian, pin(8)))
        assertEquals(SetupResult.Ok, LockEngine(Clock0(), hasher, null).completeSetup(Mode.Guardian, pin(16)))
        assertEquals(SetupResult.InvalidPin, LockEngine(Clock0(), hasher, null).completeSetup(Mode.Guardian, pin(17)))
    }

    @Test fun changingThePinKeepsTheSameLimits() {
        val e = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Guardian, pin(8)))
        assertEquals(SetPinResult.InvalidFormat, e.setPin(pin(8), pin(7)))
        assertEquals(SetPinResult.InvalidFormat, e.setPin(pin(8), pin(17)))
        assertEquals(SetPinResult.Ok, e.setPin(pin(8), pin(16)))
        assertEquals(PinResult.Ok, e.verifyPin(pin(16)))
        assertEquals(SetPinResult.Ok, e.setPin(pin(16), pin(8)))
    }

    @Test fun switchingToAGuardianNeedsAValidPin() {
        for ((length, ok) in listOf(7 to false, 8 to true)) {
            val e = LockEngine(Clock0(), hasher, null)
            assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null))
            val expected = if (ok) SwitchResult.Ok else SwitchResult.InvalidNewPin
            assertEquals("length $length", expected, e.switchMode(Mode.Guardian, newPin = pin(length)))
        }
        val e = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null))
        assertEquals(SwitchResult.InvalidNewPin, e.switchMode(Mode.Guardian, newPin = pin(17)))
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.Guardian, newPin = pin(16)))
    }

    @Test fun onlyGuardianModeHoldsAPin() {
        assertEquals(SetupResult.InvalidPin, LockEngine(Clock0(), hasher, null).completeSetup(Mode.SelfLock, pin(8)))
        assertEquals(SetupResult.InvalidPin, LockEngine(Clock0(), hasher, null).completeSetup(Mode.Test, pin(8)))
        val own = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, own.completeSetup(Mode.SelfLock, null))
        assertNull(own.state.pinHash)
        val guardian = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, guardian.completeSetup(Mode.Guardian, pin(8)))
        assertTrue(guardian.state.pinHash != null)
    }

    @Test fun setupFlowStopsTypingAtSixteenAndRefusesSevenOnNext() {
        fun commitWith(digits: String): SetupEffect? {
            var s = SetupFlow.initial()
            fun press(e: SetupEvent) { s = SetupFlow.reduce(s, e, hasher::isValid, hasher::normalize).first }
            press(SetupEvent.Choose(Mode.Guardian))
            press(SetupEvent.Next)
            press(SetupEvent.Next)
            digits.forEach { press(SetupEvent.Press(it)) }
            press(SetupEvent.Next)
            digits.forEach { press(SetupEvent.Press(it)) }
            return SetupFlow.reduce(s, SetupEvent.Next, hasher::isValid, hasher::normalize).second
        }
        assertNull(commitWith(pin(7)))
        assertEquals(SetupEffect.Commit(Mode.Guardian, pin(8)), commitWith(pin(8)))
        assertEquals(SetupEffect.Commit(Mode.Guardian, pin(16)), commitWith(pin(16)))
        // a seventeenth key is ignored, so the PIN stays at 16
        assertEquals(SetupEffect.Commit(Mode.Guardian, pin(16)), commitWith(pin(17)))
    }

    // ---- FrictionPolicy per mode ----
    @Test fun everyLooseningChangeFollowsTheModeExactly() {
        val loosening = listOf(Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden)
        for (c in loosening) {
            assertEquals("$c in Test", Friction.Instant, FrictionPolicy.of(c, Mode.Test))
            assertEquals("$c in SelfLock", Friction.Wait(90 * minute), FrictionPolicy.of(c, Mode.SelfLock))
            assertEquals("$c in Guardian", Friction.Pin, FrictionPolicy.of(c, Mode.Guardian))
            assertEquals("$c before setup", Friction.Instant, FrictionPolicy.of(c, null))
        }
    }

    @Test fun waitsAreNinetyMinutesThenAnHourToConfirm() {
        assertEquals(90 * minute, FrictionPolicy.LOOSEN_WAIT_MS)
        assertEquals(60 * minute, LooseningConfirm.WINDOW_MS)
    }

    @Test fun onlySelfLockHasALooseningWaitInMilliseconds() {
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Test))
        assertEquals(0L, FrictionPolicy.waitMs(Change.Loosen, Mode.Guardian))
        assertEquals(90 * minute, FrictionPolicy.waitMs(Change.Loosen, Mode.SelfLock))
    }

    // ---- wait, then confirm: what the pure parts do ----
    @Test fun aLooseningRequestStartsOneWaitAndIsNotRestarted() {
        val p = AppPrefs().requestCloseSharingOff(1_000)
        assertEquals(1_000L, p.closeSharingOffAtMs)
        assertTrue(p.closeSharing) // still on while it waits
        assertEquals(1_000L, p.requestCloseSharingOff(9_000).closeSharingOffAtMs)
        assertNull(AppPrefs().requestCloseSharingOff(1_000).closeAiOffAtMs)
    }

    @Test fun aConfirmedWaitTurnsItOffAndAMissedOneKeepsProtection() {
        val waiting = AppPrefs().copy(closeAi = true).requestCloseSharingOff(1_000).requestCloseAiOff(2_000)
        val confirmed = waiting.resolveCloseOffs(applySharing = true, dropSharing = false, applyAi = false, dropAi = false)
        assertFalse(confirmed.closeSharing)
        assertNull(confirmed.closeSharingOffAtMs)
        assertEquals(2_000L, confirmed.closeAiOffAtMs) // the other wait goes on
        assertTrue(confirmed.closeAi)
        val missed = waiting.resolveCloseOffs(applySharing = false, dropSharing = true, applyAi = false, dropAi = true)
        assertTrue(missed.closeSharing)
        assertTrue(missed.closeAi)
        assertNull(missed.closeSharingOffAtMs)
        assertNull(missed.closeAiOffAtMs)
    }

    @Test fun turningItOnAgainCallsTheWaitOff() {
        val p = AppPrefs().copy(closeAi = true).requestCloseAiOff(5_000)
        assertEquals(5_000L, p.closeAiOffAtMs)
        assertNull(p.setCloseAi(true).closeAiOffAtMs)
        assertNull(AppPrefs().requestCloseSharingOff(5_000).cancelCloseOffs().closeSharingOffAtMs)
    }

    @Test fun pendingWaitsSurviveSaveAndLoad() {
        val p = AppPrefs().copy(closeAi = true).requestCloseSharingOff(123_456).requestCloseAiOff(654_321)
        val back = AppPrefsCodec.decode(AppPrefsCodec.encode(p))
        assertEquals(123_456L, back.closeSharingOffAtMs)
        assertEquals(654_321L, back.closeAiOffAtMs)
    }

    @Test fun theFullStopUsesTheChosenWaitAndGuardianKeepsFortyEight() {
        val day = 24 * hour
        for (chosen in listOf(day, 2 * day, 7 * day)) {
            val clock = Clock0()
            val e = LockEngine(clock, hasher, null)
            assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null, chosen))
            assertEquals(RemovalResult.Started, e.startRemoval())
            clock.now = chosen - 1
            e.checkpoint()
            assertEquals(RemovalStatus.Counting(1), e.removalStatus())
            clock.now = chosen
            e.checkpoint()
            assertEquals(RemovalStatus.Eligible, e.removalStatus())
        }
        val g = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, g.completeSetup(Mode.Guardian, pin(8), 7 * day))
        assertEquals(LockEngine.REMOVAL_MS, g.state.delayMs)
    }

    @Test fun aGuardianWithTheCorrectPinStillWaitsFortyEightHours() {
        val clock = Clock0()
        val e = LockEngine(clock, hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Guardian, pin(8)))
        assertEquals(RemovalResult.Started, e.startRemoval(pin(8)))
        clock.now = 48 * hour - 1
        e.checkpoint()
        assertEquals(RemovalStatus.Counting(1), e.removalStatus())
        clock.now = 48 * hour
        e.checkpoint()
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }
}
