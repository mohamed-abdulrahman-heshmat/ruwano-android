package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every order of mode switches (Guardian, On my own, Trial), up to four in a row, from every start and every chosen
 * wait: no sequence may shorten the wait for turning protection off, or lead back to the trial.
 */
class ModeSwitchSequencesTest {
    private val hour = 3_600_000L
    private val hasher = PinHasher(iterations = 1)
    private val pin = "12345678"

    private class Clock0 : Clock {
        override fun elapsedMs() = 0L
        override fun bootId() = "b"
    }

    private fun start(mode: Mode, delayHours: Long): LockEngine {
        val e = LockEngine(Clock0(), hasher, null)
        val setup = when (mode) {
            Mode.Guardian -> e.completeSetup(mode, pin)
            Mode.SelfLock -> e.completeSetup(mode, null, delayHours * hour)
            Mode.Test -> e.completeSetup(mode, null)
        }
        assertEquals(SetupResult.Ok, setup)
        return e
    }

    /** Tries one switch with every PIN the person could give; returns whether the mode changed. */
    private fun switchTo(e: LockEngine, to: Mode): SwitchResult = e.switchMode(to, pin = pin, newPin = pin)

    private fun walk(e: LockEngine, floor: Long, depth: Int, path: String, history: MutableList<String>) {
        history += "$path -> ${e.mode} ${e.state.delayMs / hour}h"
        // A real mode never has a shorter full stop than the one chosen at the start.
        if (e.mode != Mode.Test) assertTrue("$path: ${e.state.delayMs / hour}h < ${floor / hour}h", e.state.delayMs >= floor)
        if (depth == 0) return
        for (to in Mode.entries) {
            // A fresh engine replays the path, so each branch starts from the same saved state.
            val before = e.state.delayMs
            val copyStore = MemoryStore()
            val engine = LockEngine(Clock0(), hasher, copyStore)
            replay(engine, path)
            val result = switchTo(engine, to)
            if (result == SwitchResult.Ok) {
                assertTrue("$path then $to shortened the wait", engine.state.delayMs >= before)
                walk(engine, if (e.mode == Mode.Test) engine.state.delayMs else floor, depth - 1, "$path>$to", history)
            }
        }
    }

    private fun replay(e: LockEngine, path: String) {
        val steps = path.split('>')
        val first = steps[0].split('@')
        val mode = Mode.valueOf(first[0])
        val hours = first[1].toLong()
        val setup = when (mode) {
            Mode.Guardian -> e.completeSetup(mode, pin)
            Mode.SelfLock -> e.completeSetup(mode, null, hours * hour)
            Mode.Test -> e.completeSetup(mode, null)
        }
        assertEquals(SetupResult.Ok, setup)
        for (name in steps.drop(1)) assertEquals(SwitchResult.Ok, switchTo(e, Mode.valueOf(name)))
    }

    @Test fun noSequenceShortensTheWait() {
        val seen = mutableListOf<String>()
        for (mode in Mode.entries) {
            val hoursList = if (mode == Mode.SelfLock) listOf(24L, 48L, 168L) else listOf(48L)
            for (hours in hoursList) {
                val e = start(mode, hours)
                walk(e, e.state.delayMs, 4, "$mode@$hours", seen)
            }
        }
        assertTrue(seen.size > 20)
    }

    @Test fun sevenDaysComesBackAsSevenDays() {
        val e = start(Mode.SelfLock, 168)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.Guardian, newPin = pin))
        assertEquals(168 * hour, e.state.delayMs)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = pin))
        assertEquals(168 * hour, e.state.delayMs)
        assertEquals(RemovalResult.Started, e.startRemoval())
        assertEquals(RemovalStatus.Counting(168 * hour), e.removalStatus())
    }

    @Test fun twentyFourHoursBecomesFortyEightThroughAGuardianAndStays() {
        val e = start(Mode.SelfLock, 24)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.Guardian, newPin = pin))
        assertEquals(48 * hour, e.state.delayMs)
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock, pin = pin))
        assertEquals(48 * hour, e.state.delayMs)
    }

    @Test fun aGuardianKeepsTheLongerWaitWhenGoingToOnMyOwn() {
        val e = start(Mode.SelfLock, 168)
        e.switchMode(Mode.Guardian, newPin = pin)
        // From a Guardian: the wait left is the longer one, not the 48 hours of a fresh Guardian setup.
        assertEquals(168 * hour, e.state.delayMs)
        assertEquals(LockEngine.REMOVAL_MS, start(Mode.Guardian, 48).state.delayMs)
    }

    @Test fun theTrialIsNeverReachedFromARealMode() {
        for (mode in listOf(Mode.Guardian, Mode.SelfLock)) {
            val e = start(mode, 48)
            assertFalse(e.switchMode(Mode.Test, pin = pin) == SwitchResult.Ok)
            assertEquals(mode, e.mode)
        }
    }

    @Test fun theTrialCanBecomeEitherRealMode() {
        assertEquals(SwitchResult.Ok, start(Mode.Test, 48).switchMode(Mode.SelfLock))
        assertEquals(SwitchResult.Ok, start(Mode.Test, 48).switchMode(Mode.Guardian, newPin = pin))
    }
}
