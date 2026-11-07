package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class FakeClock(var elapsed: Long = 0, var boot: String = "boot-1") : Clock {
    override fun elapsedMs() = elapsed
    override fun bootId() = boot
    fun advance(ms: Long) { elapsed += ms }
}

class MemoryStore(var text: String? = null, var saves: Int = 0) : LockStore {
    override fun load(): LockState = LockStateCodec.decode(text)
    override fun save(state: LockState) {
        text = LockStateCodec.encode(state) // a real round trip, like the Android store
        saves++
    }
}

class LockEngineTest {
    private val clock = FakeClock()
    private val hasher = PinHasher(iterations = 1) // fast in tests; production uses the default
    private val hour = 3_600_000L

    private fun engine(pin: String? = "1234", store: LockStore? = null): LockEngine {
        val e = LockEngine(clock, hasher, store)
        if (pin != null) assertTrue(e.setPin(null, pin))
        return e
    }

    // ---- PIN ----
    @Test fun correctPinOk() = assertEquals(PinResult.Ok, engine().verifyPin("1234"))

    @Test fun pinIsStoredOnlyAsHash() {
        val e = engine()
        assertNotEquals("1234", e.state.pinHash)
        assertFalse(e.state.pinHash!!.contains("1234"))
    }

    @Test fun arabicIndicDigitsMatchLatinDigits() {
        val e = engine(pin = "١٢٣٤")
        assertEquals(PinResult.Ok, e.verifyPin("1234"))
        assertEquals(PinResult.Ok, e.verifyPin("١٢٣٤"))
    }

    @Test fun emptyPinNeverMatches() {
        assertEquals(PinResult.Wrong, engine(pin = null).verifyPin(""))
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
        clock.boot = "boot-2"
        clock.elapsed = 1000
        assertEquals(RemovalStatus.Counting(38 * hour), e.removalStatus())
        clock.advance(1 * hour)
        assertEquals(RemovalStatus.Counting(37 * hour), e.removalStatus())
    }

    @Test fun checkpointBeforeRebootKeepsTheTimeAlreadyServed() {
        val store = MemoryStore()
        val e = engine(store = store)
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(40 * hour)
        e.checkpoint() // what the periodic worker does
        clock.boot = "boot-2"
        clock.elapsed = 10
        val restored = LockEngine(clock, hasher, store)
        assertEquals(RemovalStatus.Counting(8 * hour), restored.removalStatus())
    }

    @Test fun withoutCheckpointRebootLosesTimeSinceLastSave() {
        val store = MemoryStore()
        val e = engine(store = store)
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(40 * hour) // nothing called the engine, so nothing was saved
        clock.boot = "boot-2"
        clock.elapsed = 10
        val restored = LockEngine(clock, hasher, store)
        assertEquals(RemovalStatus.Counting(48 * hour), restored.removalStatus())
    }

    // ---- persistence ----
    @Test fun stateSurvivesProcessDeathThroughTheStore() {
        val store = MemoryStore()
        val e = engine(store = store)
        repeat(5) { e.verifyPin("0000") }
        e.startRemoval(Mode.SelfLock, null)
        clock.advance(5 * hour)
        e.checkpoint()
        val restored = LockEngine(clock, hasher, store) // fresh object, same store
        assertEquals(PinResult.Ok, restored.verifyPin("1234")) // the 30 s lockout had run out during the 5 h
        assertEquals(RemovalStatus.Counting(43 * hour), restored.removalStatus())
        assertTrue(restored.pinSet)
    }

    // ---- asymmetric locking ----
    @Test fun addingProtectionIsFreeReducingNeedsPin() {
        val e = engine()
        assertTrue(e.authorizeModeSwitch(Mode.SelfLock, Mode.Guardian, null))
        assertFalse(e.authorizeModeSwitch(Mode.Guardian, Mode.SelfLock, null))
        assertFalse(e.authorizeModeSwitch(Mode.Guardian, Mode.SelfLock, "0000"))
        assertTrue(e.authorizeModeSwitch(Mode.Guardian, Mode.SelfLock, "1234"))
    }

    @Test fun askingWhetherAPinIsNeededSpendsNoAttempt() {
        val e = engine()
        repeat(20) { assertTrue(e.requiresPinToSwitch(Mode.Guardian, Mode.SelfLock)) }
        assertEquals(PinResult.Wrong, e.verifyPin("0000")) // first wrong attempt, not the 21st
        assertEquals(1, e.state.fails) // exactly one failed attempt recorded
    }

    @Test fun noPinMeansNoPinIsRequiredToSwitch() {
        val e = engine(pin = null)
        assertFalse(e.requiresPinToSwitch(Mode.Guardian, Mode.SelfLock))
        assertTrue(e.authorizeModeSwitch(Mode.Guardian, Mode.SelfLock, null))
    }

    // ---- concurrency ----
    @Test fun concurrentStartsYieldExactlyOneStart() {
        val e = engine()
        val started = AtomicInteger()
        val pool = Executors.newFixedThreadPool(8)
        val ready = CountDownLatch(1)
        val done = CountDownLatch(8)
        repeat(8) {
            pool.execute {
                ready.await()
                if (e.startRemoval(Mode.SelfLock, null) == RemovalResult.Started) started.incrementAndGet()
                done.countDown()
            }
        }
        ready.countDown()
        done.await()
        pool.shutdown()
        assertEquals(1, started.get())
    }
}
