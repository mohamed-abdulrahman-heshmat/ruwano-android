package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** On my own: the person picks how long turning protection off completely waits; it is fixed once it starts. */
class SelfLockDelayTest {
    private val hour = 3_600_000L
    private val hasher = PinHasher(iterations = 1)
    private val valid: (String) -> Boolean = hasher::isValid
    private val norm: (String) -> String = hasher::normalize

    private class Clock0 : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun bootId() = "b"
    }

    private fun reduce(s: SetupState, e: SetupEvent) = SetupFlow.reduce(s, e, valid, norm)

    private fun selfLockRecap(): SetupState {
        var s = SetupFlow.initial()
        s = reduce(s, SetupEvent.Choose(Mode.SelfLock)).first
        return reduce(s, SetupEvent.Next).first
    }

    // ---- the choice in the setup flow ----
    @Test fun theChoiceStartsAtFortyEightHours() {
        val s = selfLockRecap()
        assertEquals(SetupStep.Recap, s.step)
        assertEquals(48, s.delayHours)
        assertEquals(SetupEffect.Commit(Mode.SelfLock, null, 48), reduce(s, SetupEvent.Next).second)
    }

    @Test fun twentyFourHoursAndSevenDaysCanBeChosen() {
        for (hours in listOf(24, 168)) {
            val s = reduce(selfLockRecap(), SetupEvent.ChooseDelay(hours)).first
            assertEquals(hours, s.delayHours)
            assertEquals(SetupEffect.Commit(Mode.SelfLock, null, hours), reduce(s, SetupEvent.Next).second)
        }
    }

    @Test fun otherLengthsAreIgnored() {
        for (hours in listOf(0, 1, 12, 47, 72, 169, -24)) {
            assertEquals("$hours", 48, reduce(selfLockRecap(), SetupEvent.ChooseDelay(hours)).first.delayHours)
        }
    }

    @Test fun theChoiceCanBeChangedBeforeFinishing() {
        var s = selfLockRecap()
        s = reduce(s, SetupEvent.ChooseDelay(168)).first
        s = reduce(s, SetupEvent.ChooseDelay(24)).first
        assertEquals(24, s.delayHours)
    }

    // ---- the engine keeps it ----
    @Test fun theEngineKeepsTheChosenWait() {
        for (hours in listOf(24L, 48L, 168L)) {
            val e = LockEngine(Clock0(), hasher, null)
            assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null, hours * hour))
            assertEquals(hours * hour, e.state.delayMs)
        }
    }

    @Test fun anUnofferedWaitIsRefused() {
        val e = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.InvalidDelay, e.completeSetup(Mode.SelfLock, null, 72 * hour))
        assertEquals(SetupResult.InvalidDelay, e.completeSetup(Mode.SelfLock, null, 1))
        assertEquals(null, e.mode)
    }

    @Test fun aGuardianAlwaysWaitsFortyEightHours() {
        for (asked in listOf(24L, 168L)) {
            val e = LockEngine(Clock0(), hasher, null)
            assertEquals(SetupResult.Ok, e.completeSetup(Mode.Guardian, "12345678", asked * hour))
            assertEquals(48 * hour, e.state.delayMs)
        }
    }

    @Test fun theWaitIsFixedWhenTurningOffStarts() {
        val clock = Clock0()
        val e = LockEngine(clock, hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null, 168 * hour))
        assertEquals(RemovalResult.Started, e.startRemoval())
        clock.now = 24 * hour
        e.checkpoint()
        // A second start does not begin again or shorten what runs.
        assertEquals(RemovalResult.AlreadyRunning, e.startRemoval())
        assertEquals(RemovalStatus.Counting(144 * hour), e.removalStatus())
        // The mode cannot be switched to get a different wait while it counts.
        assertEquals(SwitchResult.RemovalPending, e.switchMode(Mode.Guardian, newPin = "12345678"))
        assertEquals(168 * hour, e.state.delayMs)
        clock.now = 168 * hour - 1
        e.checkpoint()
        assertEquals(RemovalStatus.Counting(1), e.removalStatus())
        clock.now = 168 * hour
        e.checkpoint()
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun theChosenWaitSurvivesSaveAndLoad() {
        for (hours in listOf(24L, 48L, 168L)) {
            val store = MemoryStore()
            val first = LockEngine(Clock0(), hasher, store)
            assertEquals(SetupResult.Ok, first.completeSetup(Mode.SelfLock, null, hours * hour))
            val again = LockEngine(Clock0(), hasher, store)
            assertEquals(hours * hour, again.state.delayMs)
            assertNotEquals(null, again.mode)
        }
    }
}
