package com.ruwano.launcher.core

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeClock(var elapsed: Long = 0, var boot: String = "boot-1") : Clock {
    override fun elapsedMs() = elapsed
    override fun bootId() = boot
    fun advance(ms: Long) { elapsed += ms }
}

class MemoryStore(var text: String? = null, var saves: Int = 0) : LockStore {
    /** While true every save fails and writes nothing. */
    var failing = false

    override fun load(): LockState = LockStateCodec.decode(text)

    override fun save(state: LockState, durable: Boolean): Boolean {
        if (failing) return false
        text = LockStateCodec.encode(state) // a real round trip, like the Android store
        saves++
        return true
    }
}

class LockEngineTest {
    private val clock = FakeClock()
    private val hasher = PinHasher(iterations = 1) // fast in tests; production uses the default
    private val hour = 3_600_000L

    /** A fresh install: mode unset. */
    private fun unset(store: LockStore? = null) = LockEngine(clock, hasher, store)

    /** A set-up Guardian engine whose PIN is [pin]. */
    private fun guardian(pin: String = "12341234", store: LockStore? = null): LockEngine {
        val e = unset(store)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Guardian, pin))
        return e
    }

    /** A set-up Self-lock engine (no PIN). */
    private fun selfLock(store: LockStore? = null): LockEngine {
        val e = unset(store)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null))
        return e
    }

    // ---- PIN ----
    @Test fun correctPinOk() = assertEquals(PinResult.Ok, guardian().verifyPin("12341234"))

    @Test fun pinIsStoredOnlyAsHash() {
        val e = guardian()
        assertNotEquals("12341234", e.state.pinHash)
        assertFalse(e.state.pinHash!!.contains("12341234"))
    }

    @Test fun arabicIndicDigitsMatchLatinDigits() {
        val e = guardian(pin = "١٢٣٤١٢٣٤")
        assertEquals(PinResult.Ok, e.verifyPin("12341234"))
        assertEquals(PinResult.Ok, e.verifyPin("١٢٣٤١٢٣٤"))
    }

    @Test fun emptyPinNeverMatches() {
        assertEquals(PinResult.Wrong, guardian().verifyPin(""))
        assertEquals(PinResult.Wrong, selfLock().verifyPin(""))
    }

    @Test fun verifyWithNoStoredHashCountsNothing() {
        val e = selfLock()
        repeat(10) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
        assertEquals(0, e.state.fails)
    }

    @Test fun fiveWrongLocksThirtySecondsThenDoubles() {
        val e = guardian()
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
        assertEquals(PinResult.Locked(30), e.verifyPin("0000"))
        assertEquals(PinResult.Locked(30), e.verifyPin("12341234")) // even the right PIN is refused while locked
        clock.advance(30_000)
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
        assertEquals(PinResult.Locked(60), e.verifyPin("0000"))
    }

    @Test fun correctPinResetsFailCount() {
        val e = guardian()
        repeat(4) { e.verifyPin("0000") }
        assertEquals(PinResult.Ok, e.verifyPin("12341234"))
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
    }

    @Test fun lockoutDoesNotShrinkOnReboot() {
        val e = guardian()
        repeat(5) { e.verifyPin("0000") }
        clock.boot = "boot-2"
        clock.elapsed = 5
        assertEquals(PinResult.Locked(30), e.verifyPin("12341234"))
    }

    @Test fun failedSaveOfAWrongTryStillCounts() {
        val store = MemoryStore()
        val e = guardian(store = store)
        store.failing = true
        repeat(4) { assertEquals(PinResult.Wrong, e.verifyPin("0000")) }
        assertEquals(PinResult.Locked(30), e.verifyPin("0000"))
        store.failing = false
        assertEquals(PinResult.Locked(30), e.verifyPin("12341234"))
    }

    // ---- lock-free reads ----
    @Test fun lockSecondsLeftSpendsNoAttemptAndFollowsTheClock() {
        val e = guardian()
        repeat(5) { e.verifyPin("0000") }
        assertEquals(5, e.state.fails)
        assertEquals(30L, e.lockSecondsLeft())
        clock.advance(10_000)
        assertEquals(20L, e.lockSecondsLeft())
        assertEquals(5, e.state.fails)
        clock.advance(60_000)
        assertEquals(0L, e.lockSecondsLeft())
    }

    @Test fun lockSecondsLeftCreditsNothingAcrossAReboot() {
        val e = guardian()
        repeat(5) { e.verifyPin("0000") }
        clock.advance(10_000)
        clock.boot = "boot-2"
        clock.elapsed = 5
        assertEquals(30L, e.lockSecondsLeft()) // the stored value, unchanged
    }

    @Test fun lockSecondsLeftIsZeroWithNoWait() {
        assertEquals(0L, guardian().lockSecondsLeft())
        assertEquals(0L, unset().lockSecondsLeft())
    }

    // ---- setup ----
    @Test fun freshInstallHasNoMode() {
        val e = unset()
        assertNull(e.mode)
        assertFalse(e.pinSet)
    }

    @Test fun completeSetupGuardianSavesModeAndPin() {
        val e = guardian()
        assertEquals(Mode.Guardian, e.mode)
        assertTrue(e.pinSet)
    }

    @Test fun completeSetupSelfLockHasNoPin() {
        val e = selfLock()
        assertEquals(Mode.SelfLock, e.mode)
        assertFalse(e.pinSet)
    }

    @Test fun completeSetupRejectsBadPins() {
        val e = unset()
        assertEquals(SetupResult.InvalidPin, e.completeSetup(Mode.Guardian, null))
        assertEquals(SetupResult.InvalidPin, e.completeSetup(Mode.Guardian, "123"))
        assertEquals(SetupResult.InvalidPin, e.completeSetup(Mode.Guardian, "12ab"))
        assertEquals(SetupResult.InvalidPin, e.completeSetup(Mode.SelfLock, "12341234"))
        assertNull(e.mode)
    }

    @Test fun completeSetupOnlyOnce() {
        val e = guardian()
        assertEquals(SetupResult.AlreadySetUp, e.completeSetup(Mode.SelfLock, null))
        assertEquals(Mode.Guardian, e.mode)
    }

    @Test fun failedSetupSaveLeavesFirstRun() {
        val store = MemoryStore()
        val e = unset(store)
        store.failing = true
        assertEquals(SetupResult.StoreFailed, e.completeSetup(Mode.Guardian, "12341234"))
        assertNull(e.mode)
        assertFalse(e.pinSet)
        assertNull(unset(store).mode) // nothing reached the store
    }

    @Test fun modeAndPinSurviveReload() {
        val store = MemoryStore()
        guardian(store = store)
        val restored = unset(store)
        assertEquals(Mode.Guardian, restored.mode)
        assertTrue(restored.pinSet)
        assertEquals(PinResult.Ok, restored.verifyPin("12341234"))
    }

    // ---- setPin ----
    @Test fun changingPinNeedsCurrentPin() {
        val e = guardian()
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin(null, "56785678"))
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin("9999", "56785678"))
        assertEquals(SetPinResult.Ok, e.setPin("12341234", "56785678"))
        assertEquals(PinResult.Ok, e.verifyPin("56785678"))
    }

    @Test fun missingOldPinSpendsNoAttempt() {
        val e = guardian()
        e.setPin(null, "56785678")
        assertEquals(0, e.state.fails)
    }

    @Test fun setPinRejectsBadFormatBeforeCheckingTheOldPin() {
        val e = guardian()
        assertEquals(SetPinResult.InvalidFormat, e.setPin("0000", "12"))
        assertEquals(SetPinResult.InvalidFormat, e.setPin("0000", "12345678901234567")) // 17 digits
        assertEquals(0, e.state.fails)
    }

    @Test fun setPinOnlyInGuardianMode() {
        assertEquals(SetPinResult.NotGuardian, selfLock().setPin(null, "12341234"))
        assertEquals(SetPinResult.NotGuardian, unset().setPin(null, "12341234"))
    }

    @Test fun guardianWithNoStoredHashCannotSetAPin() {
        val e = unset(MemoryStore("mode=guardian\n")) // for example after state loss
        assertEquals(Mode.Guardian, e.mode)
        assertFalse(e.pinSet)
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin(null, "12341234"))
        assertEquals(SetPinResult.PinRejected(PinResult.Wrong), e.setPin("12341234", "56785678"))
    }

    @Test fun failedSetPinSaveKeepsTheOldPin() {
        val store = MemoryStore()
        val e = guardian(store = store)
        store.failing = true
        assertEquals(SetPinResult.StoreFailed, e.setPin("12341234", "56785678"))
        store.failing = false
        assertEquals(PinResult.Ok, e.verifyPin("12341234"))
    }

    // ---- switching modes ----
    @Test fun switchNeedsSetupFirst() {
        assertEquals(SwitchResult.NeedsSetup, unset().switchMode(Mode.Guardian, newPin = "12341234"))
    }

    @Test fun switchToTheSameModeIsRefused() {
        assertEquals(SwitchResult.Same, guardian().switchMode(Mode.Guardian))
        assertEquals(SwitchResult.Same, selfLock().switchMode(Mode.SelfLock))
    }

    @Test fun switchToGuardianCreatesAPin() {
        val e = selfLock()
        assertEquals(SwitchResult.InvalidNewPin, e.switchMode(Mode.Guardian))
        assertEquals(SwitchResult.InvalidNewPin, e.switchMode(Mode.Guardian, newPin = "12"))
        assertEquals(Mode.SelfLock, e.mode)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.Guardian, newPin = "43214321"))
        assertEquals(Mode.Guardian, e.mode)
        assertEquals(PinResult.Ok, e.verifyPin("43214321"))
    }

    @Test fun switchToSelfLockNeedsThePinAndClearsIt() {
        val e = guardian()
        assertEquals(SwitchResult.PinRejected(PinResult.Wrong), e.switchMode(Mode.SelfLock))
        assertEquals(SwitchResult.PinRejected(PinResult.Wrong), e.switchMode(Mode.SelfLock, pin = "0000"))
        assertEquals(Mode.Guardian, e.mode)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = "12341234"))
        assertEquals(Mode.SelfLock, e.mode)
        assertFalse(e.pinSet)
    }

    @Test fun switchToSelfLockIsRefusedWhileLocked() {
        val e = guardian()
        repeat(5) { e.verifyPin("0000") }
        assertEquals(SwitchResult.PinRejected(PinResult.Locked(30)), e.switchMode(Mode.SelfLock, pin = "12341234"))
        assertEquals(Mode.Guardian, e.mode)
    }

    @Test fun successfulSwitchResetsTheFailureCounter() {
        val e = guardian()
        e.verifyPin("0000")
        assertEquals(1, e.state.fails)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = "12341234"))
        assertEquals(0, e.state.fails)
        assertEquals(0L, e.state.lockRemainingMs)
    }

    @Test fun switchIsRefusedWhileARemovalIsPendingAndSpendsNoAttempt() {
        val e = guardian()
        e.startRemoval(forgotPin = true)
        assertEquals(SwitchResult.RemovalPending, e.switchMode(Mode.SelfLock, pin = "0000"))
        assertEquals(0, e.state.fails)
        assertEquals(Mode.Guardian, e.mode)
    }

    @Test fun failedSwitchSaveKeepsTheOldMode() {
        val store = MemoryStore()
        val toGuardian = selfLock(store)
        store.failing = true
        assertEquals(SwitchResult.StoreFailed, toGuardian.switchMode(Mode.Guardian, newPin = "43214321"))
        assertEquals(Mode.SelfLock, toGuardian.mode)
        assertFalse(toGuardian.pinSet)

        val store2 = MemoryStore()
        val toSelfLock = guardian(store = store2)
        store2.failing = true
        assertEquals(SwitchResult.StoreFailed, toSelfLock.switchMode(Mode.SelfLock, pin = "12341234"))
        assertEquals(Mode.Guardian, toSelfLock.mode)
        assertTrue(toSelfLock.pinSet)
    }

    // ---- removal ----
    @Test fun startRemovalNeedsSetupFirst() {
        assertEquals(RemovalResult.NeedsSetup, unset().startRemoval(forgotPin = true))
    }

    @Test fun guardianNeedsPinToStartRemoval() {
        val e = guardian()
        assertEquals(RemovalResult.PinRejected(PinResult.Wrong), e.startRemoval("0000"))
        assertEquals(RemovalResult.PinRejected(PinResult.Wrong), e.startRemoval())
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
        assertEquals(RemovalResult.Started, e.startRemoval("12341234"))
    }

    @Test fun forgotPinStartsWithoutPin() {
        assertEquals(RemovalResult.Started, guardian().startRemoval(forgotPin = true))
    }

    @Test fun selfLockNeedsNoPermissionAndIgnoresForgotPin() {
        assertEquals(RemovalResult.Started, selfLock().startRemoval())
        assertEquals(RemovalResult.Started, selfLock().startRemoval(forgotPin = true))
    }

    @Test fun cannotStartTwiceAndTheCheckSpendsNoAttempt() {
        val e = guardian()
        e.startRemoval(forgotPin = true)
        assertEquals(RemovalResult.AlreadyRunning, e.startRemoval(forgotPin = true))
        assertEquals(RemovalResult.AlreadyRunning, e.startRemoval("0000"))
        assertEquals(0, e.state.fails)
    }

    @Test fun failedRemovalSaveStartsNothing() {
        val store = MemoryStore()
        val e = guardian(store = store)
        store.failing = true
        assertEquals(RemovalResult.StoreFailed, e.startRemoval(forgotPin = true))
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
    }

    @Test fun becomesEligibleAfter48Hours() {
        val e = guardian()
        e.startRemoval(forgotPin = true)
        clock.advance(47 * hour)
        assertEquals(RemovalStatus.Counting(1 * hour), e.removalStatus())
        clock.advance(1 * hour)
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun rebootCreditsNothingForPowerOffGap() {
        val e = guardian()
        e.startRemoval(forgotPin = true)
        clock.advance(10 * hour)
        e.checkpoint() // reads do not record time; a checkpoint does
        clock.boot = "boot-2"
        clock.elapsed = 1000
        assertEquals(RemovalStatus.Counting(38 * hour), e.removalStatus())
        e.checkpoint()
        clock.advance(1 * hour)
        assertEquals(RemovalStatus.Counting(37 * hour), e.removalStatus())
    }

    @Test fun checkpointBeforeRebootKeepsTheTimeAlreadyServed() {
        val store = MemoryStore()
        val e = guardian(store = store)
        e.startRemoval(forgotPin = true)
        clock.advance(40 * hour)
        e.checkpoint() // what the periodic worker does
        clock.boot = "boot-2"
        clock.elapsed = 10
        val restored = unset(store)
        assertEquals(RemovalStatus.Counting(8 * hour), restored.removalStatus())
    }

    @Test fun withoutCheckpointRebootLosesTimeSinceLastSave() {
        val store = MemoryStore()
        val e = guardian(store = store)
        e.startRemoval(forgotPin = true)
        clock.advance(40 * hour) // nothing called the engine, so nothing was saved
        clock.boot = "boot-2"
        clock.elapsed = 10
        val restored = unset(store)
        assertEquals(RemovalStatus.Counting(48 * hour), restored.removalStatus())
    }

    // ---- cancelling ----
    @Test fun guardianCancelNeedsNoPin() {
        // A child who chose "Forgot PIN" can take it back: cancelling only keeps protection on.
        val e = guardian()
        e.startRemoval(forgotPin = true)
        clock.advance(10 * hour)
        assertTrue(e.removalStatus() is RemovalStatus.Counting)
        assertEquals(CancelResult.Ok, e.cancelRemoval())
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
        // Protection itself is untouched: still Guardian, the PIN still works.
        assertEquals(Mode.Guardian, e.mode)
        assertEquals(PinResult.Ok, e.verifyPin("12341234"))
    }

    @Test fun selfLockRemovalWaitsThenIsEligible() {
        val e = selfLock() // the default chosen wait is 48 hours
        assertEquals(RemovalResult.Started, e.startRemoval())
        clock.advance(47 * hour)
        assertTrue(e.removalStatus() is RemovalStatus.Counting)
        clock.advance(hour)
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun testModeRemovalIsAtOnce() {
        val e = unset()
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(RemovalResult.Started, e.startRemoval())
        clock.advance(10)
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun fromTheTrialToSelfLockTakesTheChosenWait() {
        val e = unset()
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, delayMs = 168 * hour))
        assertEquals(168 * hour, e.state.delayMs)
    }

    @Test fun aWaitNotOfferedAtSetupIsIgnored() {
        val e = unset()
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, delayMs = 1L))
        assertEquals(48 * hour, e.state.delayMs)
    }

    @Test fun guardianToSelfLockKeepsItsWait() {
        val e = guardian()
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = "12341234", delayMs = 24 * hour))
        assertEquals(48 * hour, e.state.delayMs)
    }

    @Test fun nothingToCancelSpendsNoAttempt() {
        val e = guardian()
        assertEquals(CancelResult.NothingToCancel, e.cancelRemoval())
        assertEquals(CancelResult.NothingToCancel, unset().cancelRemoval())
        assertEquals(0, e.state.fails)
    }

    @Test fun eligibleRemovalCannotBeCancelled() {
        val e = guardian()
        e.startRemoval(forgotPin = true)
        clock.advance(48 * hour)
        assertEquals(CancelResult.NothingToCancel, e.cancelRemoval())
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun guardianPinCallsOffAnEligibleRemoval() {
        val e = guardian()
        e.startRemoval(forgotPin = true)
        clock.advance(48 * hour)
        assertEquals(CancelResult.NothingToCancel, e.cancelRemoval("99999999"))
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
        assertEquals(CancelResult.Ok, e.cancelRemoval("12341234"))
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
    }

    @Test fun failedCancelSaveKeepsTheRemoval() {
        val store = MemoryStore()
        val e = selfLock(store)
        e.startRemoval()
        store.failing = true
        assertEquals(CancelResult.StoreFailed, e.cancelRemoval())
        assertTrue(e.removalStatus() is RemovalStatus.Counting)
    }

    // ---- confirming removal ----
    @Test fun confirmNeedsAFinishedRemoval() {
        val e = guardian()
        assertEquals(ConfirmResult.NotEligible, e.confirmRemoval())
        e.startRemoval(forgotPin = true)
        clock.advance(47 * hour)
        assertEquals(ConfirmResult.NotEligible, e.confirmRemoval())
        assertEquals(Mode.Guardian, e.mode)
    }

    @Test fun confirmResetsToFirstRunAndKeepsOnlyTheClock() {
        val e = guardian()
        repeat(3) { e.verifyPin("0000") }
        e.startRemoval(forgotPin = true)
        clock.advance(48 * hour)
        assertEquals(ConfirmResult.Ok, e.confirmRemoval())
        assertNull(e.mode)
        assertFalse(e.pinSet)
        assertEquals(RemovalStatus.NotStarted, e.removalStatus())
        assertEquals(0, e.state.fails)
        assertEquals(0L, e.lockSecondsLeft())
        assertEquals(clock.elapsed, e.state.lastElapsedMs)
        assertEquals("boot-1", e.state.bootId)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null)) // the picker works again
    }

    @Test fun failedConfirmSaveKeepsTheEligibleRemoval() {
        val store = MemoryStore()
        val e = guardian(store = store)
        e.startRemoval(forgotPin = true)
        clock.advance(48 * hour)
        store.failing = true
        assertEquals(ConfirmResult.StoreFailed, e.confirmRemoval())
        assertEquals(Mode.Guardian, e.mode)
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    // ---- persistence ----
    @Test fun stateSurvivesProcessDeathThroughTheStore() {
        val store = MemoryStore()
        val e = guardian(store = store)
        repeat(5) { e.verifyPin("0000") }
        e.startRemoval(forgotPin = true)
        clock.advance(5 * hour)
        e.checkpoint()
        val restored = unset(store) // fresh object, same store
        assertEquals(PinResult.Ok, restored.verifyPin("12341234")) // the 30 s lockout had run out during the 5 h
        assertEquals(RemovalStatus.Counting(43 * hour), restored.removalStatus())
        assertTrue(restored.pinSet)
    }

    // ---- concurrency ----
    @Test fun concurrentStartsYieldExactlyOneStart() {
        val e = guardian()
        val started = AtomicInteger()
        val pool = Executors.newFixedThreadPool(8)
        val ready = CountDownLatch(1)
        val done = CountDownLatch(8)
        repeat(8) {
            pool.execute {
                ready.await()
                if (e.startRemoval(forgotPin = true) == RemovalResult.Started) started.incrementAndGet()
                done.countDown()
            }
        }
        ready.countDown()
        done.await()
        pool.shutdown()
        assertEquals(1, started.get())
    }
}
