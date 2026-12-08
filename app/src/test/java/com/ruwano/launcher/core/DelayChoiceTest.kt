package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test

class DelayChoiceTest {
    private class Clock0 : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun bootId() = "b"
    }

    private val day = 24L * 3600 * 1000

    @Test fun selfLockWaitsForTheChosenTime() {
        val clock = Clock0()
        val e = LockEngine(clock, store = null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.SelfLock, null, 7 * day))
        assertEquals(RemovalResult.Started, e.startRemoval())
        clock.now = 1
        e.checkpoint()
        assertEquals(RemovalStatus.Counting(7 * day - 1), e.removalStatus())
        clock.now = 7 * day
        e.checkpoint()
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun unknownWaitIsRefused() {
        val e = LockEngine(Clock0(), store = null)
        assertEquals(SetupResult.InvalidDelay, e.completeSetup(Mode.SelfLock, null, 5 * day))
        assertEquals(null, e.mode)
    }

    @Test fun guardianAlwaysUsesFortyEightHours() {
        val e = LockEngine(Clock0(), store = null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Guardian, "12341234", 7 * day))
        assertEquals(LockEngine.REMOVAL_MS, e.state.delayMs)
    }

    @Test fun waitSurvivesSaveAndLoad() {
        val state = LockState(mode = Mode.SelfLock, delayMs = day)
        assertEquals(day, LockStateCodec.decode(LockStateCodec.encode(state)).delayMs)
    }

    @Test fun aDamagedLockIsNeverLongerThanTheLongestOne() {
        val text = "mode=guardian\nlockRemainingMs=9999999999999\n"
        assertEquals(LockEngine.LOCK_BASE_MS shl 10, LockStateCodec.decode(text).lockRemainingMs)
    }

    @Test fun badSavedWaitFallsBackToDefault() {
        val text = "mode=selflock\ndelayMs=12345\n"
        assertEquals(LockEngine.REMOVAL_MS, LockStateCodec.decode(text).delayMs)
    }

    @Test fun reducerCarriesTheChoiceIntoTheCommit() {
        val valid: (String) -> Boolean = { it.length >= 4 }
        val norm: (String) -> String = { it }
        var s = SetupFlow.initial()
        s = SetupFlow.reduce(s, SetupEvent.Choose(Mode.SelfLock), valid, norm).first
        s = SetupFlow.reduce(s, SetupEvent.Next, valid, norm).first
        s = SetupFlow.reduce(s, SetupEvent.ChooseDelay(168), valid, norm).first
        val (_, effect) = SetupFlow.reduce(s, SetupEvent.Next, valid, norm)
        assertEquals(SetupEffect.Commit(Mode.SelfLock, null, 168), effect)
    }

    @Test fun reducerIgnoresDelayChoiceOutsideSelfLockRecap() {
        val valid: (String) -> Boolean = { true }
        val norm: (String) -> String = { it }
        val picker = SetupFlow.initial()
        assertEquals(picker, SetupFlow.reduce(picker, SetupEvent.ChooseDelay(24), valid, norm).first)
        val child = SetupFlow.reduce(
            SetupFlow.reduce(picker, SetupEvent.Choose(Mode.Guardian), valid, norm).first,
            SetupEvent.Next, valid, norm,
        ).first
        assertEquals(48, SetupFlow.reduce(child, SetupEvent.ChooseDelay(24), valid, norm).first.delayHours)
    }
}
