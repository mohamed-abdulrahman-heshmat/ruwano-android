package com.ruwano.launcher.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Try it first" is the Test mode on the first-run screen: no PIN, no wait, and it stops at once. */
class TryItFirstTest {
    private val hasher = PinHasher(iterations = 1)
    private val valid: (String) -> Boolean = hasher::isValid
    private val norm: (String) -> String = hasher::normalize

    private class Clock0 : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun bootId() = "b"
    }

    private fun reduce(s: SetupState, e: SetupEvent) = SetupFlow.reduce(s, e, valid, norm)

    // ---- the first-run path ----
    @Test fun theThirdCardGoesStraightToTheRecapWithNoPin() {
        var s = SetupFlow.initial()
        s = reduce(s, SetupEvent.Choose(Mode.Test)).first
        assertEquals(Mode.Test, s.mode)
        s = reduce(s, SetupEvent.Next).first
        assertEquals(SetupStep.Recap, s.step)
        val (after, effect) = reduce(s, SetupEvent.Next)
        // One more tap and it is done: no PIN pad, no wait to choose.
        assertEquals(SetupEffect.Commit(Mode.Test, null), effect)
        assertEquals(SetupStep.Recap, after.step)
    }

    @Test fun theWaitChoiceDoesNotApplyToIt() {
        var s = reduce(SetupFlow.initial(), SetupEvent.Choose(Mode.Test)).first
        s = reduce(s, SetupEvent.Next).first
        assertEquals(48, reduce(s, SetupEvent.ChooseDelay(168)).first.delayHours)
    }

    @Test fun choosingAnotherCardChangesTheMode() {
        var s = reduce(SetupFlow.initial(), SetupEvent.Choose(Mode.Test)).first
        s = reduce(s, SetupEvent.Choose(Mode.SelfLock)).first
        assertEquals(Mode.SelfLock, s.mode)
    }

    // ---- what the engine does with it ----
    @Test fun itIsSetUpWithoutAPinAndRefusesOne() {
        val e = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.InvalidPin, e.completeSetup(Mode.Test, "12345678"))
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(Mode.Test, e.mode)
        assertNull(e.state.pinHash)
    }

    @Test fun turningProtectionOffIsAtOnce() {
        val clock = Clock0()
        val e = LockEngine(clock, hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(RemovalResult.Started, e.startRemoval())
        clock.now = 10
        e.checkpoint()
        assertEquals(RemovalStatus.Eligible, e.removalStatus())
    }

    @Test fun everyChangeIsInstant() {
        for (c in Change.entries) assertEquals("$c", Friction.Instant, FrictionPolicy.of(c, Mode.Test))
    }

    @Test fun itCanBecomeARealMode() {
        val e = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, e.completeSetup(Mode.Test, null))
        assertEquals(SwitchResult.Ok, e.switchMode(Mode.SelfLock))
        assertEquals(Mode.SelfLock, e.mode)
        val g = LockEngine(Clock0(), hasher, null)
        assertEquals(SetupResult.Ok, g.completeSetup(Mode.Test, null))
        assertEquals(SwitchResult.Ok, g.switchMode(Mode.Guardian, newPin = "12345678"))
        assertEquals(Mode.Guardian, g.mode)
    }

    @Test fun itSurvivesSaveAndLoad() {
        val store = MemoryStore()
        LockEngine(Clock0(), hasher, store).completeSetup(Mode.Test, null)
        assertEquals(Mode.Test, LockEngine(Clock0(), hasher, store).mode)
    }

    // ---- the words ----
    private fun strings(dir: String): String {
        val relative = "src/main/res/$dir/strings.xml"
        val file = listOf(File(relative), File("app/$relative")).first { it.exists() }
        return file.readText()
    }

    @Test fun theOldNamesAreGoneFromBothLanguages() {
        val en = strings("values")
        val ar = strings("values-ar")
        for (old in listOf("Test mode", "You are still in Test", "Test, on my own")) assertFalse(old, en.contains(old))
        for (old in listOf("وضع التجربة", "تجربة أم", "ما زلت في وضع التجربة", "تذكيرات وضع التجربة")) assertFalse(old, ar.contains(old))
    }

    @Test fun theNewNameIsInBothLanguages() {
        assertTrue(strings("values").contains(">Try it first<"))
        assertTrue(strings("values-ar").contains(">جرّبه أولًا<"))
    }

    @Test fun theHelpAnswerStillCoversAllThreeModes() {
        val en = strings("values")
        assertTrue(en.contains("name=\"help_q_modes\">Try it first, on my own, or with a Guardian?"))
        assertTrue(strings("values-ar").contains("name=\"help_q_modes\">جرّبه أولًا أم بمفردي أم مع مشرف؟"))
    }
}
