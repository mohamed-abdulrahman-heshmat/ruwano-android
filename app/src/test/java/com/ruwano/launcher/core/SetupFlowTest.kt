package com.ruwano.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SetupFlowTest {
    private val hasher = PinHasher(iterations = 1)

    private fun step(state: SetupState, event: SetupEvent) =
        SetupFlow.reduce(state, event, hasher::isValid, hasher::normalize)

    /** Apply [events] in order and return the last state and the last effect that was not null. */
    private fun run(start: SetupState, vararg events: SetupEvent): Pair<SetupState, SetupEffect?> {
        var s = start
        var effect: SetupEffect? = null
        for (e in events) {
            val (next, eff) = step(s, e)
            s = next
            if (eff != null) effect = eff
        }
        return s to effect
    }

    private fun digits(text: String): Array<SetupEvent> = text.map { SetupEvent.Press(it) }.toTypedArray()

    // ---- picker ----
    @Test fun startsOnThePickerWithNothingChosen() {
        val s = SetupFlow.initial()
        assertEquals(SetupStep.Picker, s.step)
        assertNull(s.mode)
    }

    @Test fun nextOnThePickerNeedsAChoice() {
        val (s, effect) = step(SetupFlow.initial(), SetupEvent.Next)
        assertEquals(SetupStep.Picker, s.step)
        assertNull(effect)
    }

    @Test fun choosingDoesNotAdvance() {
        val (s, _) = step(SetupFlow.initial(), SetupEvent.Choose(Mode.Guardian))
        assertEquals(SetupStep.Picker, s.step)
        assertEquals(Mode.Guardian, s.mode)
    }

    @Test fun choiceCanBeChangedBeforeNext() {
        val (s, _) = run(SetupFlow.initial(), SetupEvent.Choose(Mode.Guardian), SetupEvent.Choose(Mode.SelfLock))
        assertEquals(Mode.SelfLock, s.mode)
    }

    @Test fun chooseIsIgnoredAfterThePicker() {
        val (s, _) = run(SetupFlow.initial(), SetupEvent.Choose(Mode.SelfLock), SetupEvent.Next, SetupEvent.Choose(Mode.Guardian))
        assertEquals(Mode.SelfLock, s.mode)
    }

    // ---- self-lock ----
    @Test fun selfLockSkipsThePinStepsAndCommitsWithoutAPin() {
        val (s, effect) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.SelfLock),
            SetupEvent.Next,
            SetupEvent.Next,
        )
        assertEquals(SetupStep.Recap, s.step)
        assertEquals(SetupEffect.Commit(Mode.SelfLock, null), effect)
    }

    // ---- guardian ----
    @Test fun guardianCommitsOnlyAfterTwoMatchingEntries() {
        val (s, effect) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next, // recap
            SetupEvent.Next, // create pin
            *digits("12341234"),
            SetupEvent.Next, // confirm pin
            *digits("12341234"),
            SetupEvent.Next,
        )
        assertEquals(SetupStep.ConfirmPin, s.step)
        assertEquals(SetupEffect.Commit(Mode.Guardian, "12341234"), effect)
    }

    @Test fun noCommitBeforeTheSecondEntry() {
        val (_, effect) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("12341234"),
            SetupEvent.Next,
        )
        assertNull(effect)
    }

    @Test fun shortPinSetsTooShortAndStaysOnTheFirstEntry() {
        val (s, effect) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("123"),
            SetupEvent.Next,
        )
        assertEquals(SetupStep.CreatePin, s.step)
        assertEquals(SetupError.TooShort, s.error)
        assertNull(effect)
    }

    @Test fun mismatchClearsBothEntriesAndReturnsToTheFirstEntry() {
        val (s, effect) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("12341234"),
            SetupEvent.Next,
            *digits("12351235"),
            SetupEvent.Next,
        )
        assertEquals(SetupStep.CreatePin, s.step)
        assertEquals(SetupError.Mismatch, s.error)
        assertEquals("", s.first)
        assertEquals("", s.second)
        assertNull(effect)
    }

    @Test fun pressingADigitClearsTheError() {
        val (s, _) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("12"),
            SetupEvent.Next, // TooShort
            SetupEvent.Press('3'),
        )
        assertNull(s.error)
    }

    @Test fun pinStopsAtSixteenDigits() {
        val (s, _) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("123456789012345678"),
        )
        assertEquals("1234567890123456", s.first)
    }

    @Test fun nonDigitKeysAreIgnored() {
        val (s, _) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            SetupEvent.Press('a'),
            SetupEvent.Press('٣'), // Arabic-Indic digits are normalised by the hasher, but the pad only sends ASCII
            SetupEvent.Press('7'),
        )
        assertEquals("7", s.first)
    }

    @Test fun pressAndDeleteDoNothingOutsideThePinSteps() {
        val start = SetupFlow.initial()
        assertEquals(start, step(start, SetupEvent.Press('1')).first)
        assertEquals(start, step(start, SetupEvent.Delete).first)
    }

    @Test fun deleteRemovesTheLastDigitOfTheActiveEntry() {
        val (s, _) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("123"),
            SetupEvent.Delete,
        )
        assertEquals("12", s.first)
        val (empty, _) = run(s, SetupEvent.Delete, SetupEvent.Delete, SetupEvent.Delete)
        assertEquals("", empty.first)
    }

    @Test fun matchingIsDoneOnNormalisedDigits() {
        // A state whose entries differ only in script (for example from a future hardware keyboard path).
        val state = SetupState(step = SetupStep.ConfirmPin, mode = Mode.Guardian, first = "12341234", second = "١٢٣٤١٢٣٤")
        assertEquals(SetupEffect.Commit(Mode.Guardian, "12341234"), step(state, SetupEvent.Next).second)
    }

    // ---- back and clear ----
    @Test fun backStepsOneAtATimeAndNeverLeavesTheFlow() {
        var s = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("12341234"),
            SetupEvent.Next,
            *digits("12"),
        ).first
        assertEquals(SetupStep.ConfirmPin, s.step)
        s = step(s, SetupEvent.Back).first
        assertEquals(SetupStep.CreatePin, s.step)
        assertEquals("", s.second)
        s = step(s, SetupEvent.Back).first
        assertEquals(SetupStep.Recap, s.step)
        assertEquals("", s.first)
        s = step(s, SetupEvent.Back).first
        assertEquals(SetupStep.Picker, s.step)
        val atFloor = step(s, SetupEvent.Back).first
        assertEquals(SetupStep.Picker, atFloor.step)
        assertEquals(Mode.Guardian, atFloor.mode) // the choice survives going back
    }

    @Test fun clearForgetsEverything() {
        val (s, _) = run(
            SetupFlow.initial(),
            SetupEvent.Choose(Mode.Guardian),
            SetupEvent.Next,
            SetupEvent.Next,
            *digits("12341234"),
            SetupEvent.Clear,
        )
        assertEquals(SetupFlow.initial(), s)
    }

    // ---- a flow that starts at CreatePin (switch to Guardian) ----
    @Test fun switchFlowStartsAtCreatePinAndCannotGoBack() {
        val start = SetupFlow.initial(SetupStep.CreatePin, Mode.Guardian)
        assertEquals(SetupStep.CreatePin, start.step)
        assertEquals(start, step(start, SetupEvent.Back).first)
    }

    @Test fun switchFlowCommitsAsGuardian() {
        val (_, effect) = run(
            SetupFlow.initial(SetupStep.CreatePin, Mode.Guardian),
            *digits("43214321"),
            SetupEvent.Next,
            *digits("43214321"),
            SetupEvent.Next,
        )
        assertEquals(SetupEffect.Commit(Mode.Guardian, "43214321"), effect)
    }

    @Test fun clearInASwitchFlowKeepsTheTargetModeAndStep() {
        val (s, _) = run(
            SetupFlow.initial(SetupStep.CreatePin, Mode.Guardian),
            *digits("43"),
            SetupEvent.Clear,
        )
        assertEquals(SetupFlow.initial(SetupStep.CreatePin, Mode.Guardian), s)
    }
}
