package com.ruwano.launcher.core

enum class SetupStep { Picker, Recap, CreatePin, ConfirmPin }

enum class SetupError { TooShort, Mismatch }

/**
 * [origin] is the step the flow started at and cannot go back from: [SetupStep.Picker] for first-run setup,
 * [SetupStep.CreatePin] for a later switch to Guardian mode.
 * [first] and [second] are the two PIN entries (ASCII digits only, at most [SetupFlow.MAX_DIGITS]).
 */
data class SetupState(
    val step: SetupStep = SetupStep.Picker,
    val mode: Mode? = null,
    val first: String = "",
    val second: String = "",
    val error: SetupError? = null,
    val origin: SetupStep = SetupStep.Picker,
    /** Self-lock only: how long a removal wait lasts (24, 48 or 168 hours). */
    val delayHours: Int = 48,
)

sealed interface SetupEvent {
    /** Pick a mode on the picker. It does not advance; [Next] does. */
    data class Choose(val mode: Mode) : SetupEvent
    data object Next : SetupEvent

    /** Self-lock recap: pick the removal wait. */
    data class ChooseDelay(val hours: Int) : SetupEvent
    data object Back : SetupEvent
    data class Press(val digit: Char) : SetupEvent
    data object Delete : SetupEvent

    /** Forget everything (Home pressed, flow finished). Returns to [SetupState.origin]. */
    data object Clear : SetupEvent
}

/** The caller saves this with the engine: `completeSetup(mode, pin)` or `switchMode`. */
sealed interface SetupEffect {
    data class Commit(val mode: Mode, val pin: String?, val delayHours: Int = 48) : SetupEffect
}

/** Pure reducer for the first-run setup (and the later switch to Guardian). No Android imports. */
object SetupFlow {
    const val MAX_DIGITS = PinHasher.MAX_PIN_LENGTH
    val DELAY_HOURS = listOf(24, 48, 168)

    fun initial(origin: SetupStep = SetupStep.Picker, mode: Mode? = null) =
        SetupState(step = origin, mode = mode, origin = origin)

    fun reduce(
        state: SetupState,
        event: SetupEvent,
        isValid: (String) -> Boolean,
        normalize: (String) -> String,
    ): Pair<SetupState, SetupEffect?> = when (event) {
        is SetupEvent.Choose ->
            if (state.step == SetupStep.Picker) state.copy(mode = event.mode, error = null) to null else state to null

        SetupEvent.Next -> next(state, isValid, normalize)

        is SetupEvent.ChooseDelay ->
            if (state.step == SetupStep.Recap && state.mode == Mode.SelfLock && event.hours in DELAY_HOURS) {
                state.copy(delayHours = event.hours) to null
            } else {
                state to null
            }

        SetupEvent.Back -> back(state) to null

        is SetupEvent.Press -> press(state, event.digit) to null

        SetupEvent.Delete -> delete(state) to null

        SetupEvent.Clear -> initial(state.origin, if (state.origin == SetupStep.Picker) null else state.mode) to null
    }

    private fun next(
        s: SetupState,
        isValid: (String) -> Boolean,
        normalize: (String) -> String,
    ): Pair<SetupState, SetupEffect?> = when (s.step) {
        SetupStep.Picker -> (if (s.mode == null) s else s.copy(step = SetupStep.Recap, error = null)) to null

        SetupStep.Recap -> when (s.mode) {
            null -> s to null
            Mode.SelfLock -> s to SetupEffect.Commit(Mode.SelfLock, null, s.delayHours)
            Mode.Test -> s to SetupEffect.Commit(Mode.Test, null)
            Mode.Guardian -> s.copy(step = SetupStep.CreatePin, first = "", second = "", error = null) to null
        }

        SetupStep.CreatePin ->
            if (!isValid(s.first)) {
                s.copy(error = SetupError.TooShort) to null
            } else {
                s.copy(step = SetupStep.ConfirmPin, second = "", error = null) to null
            }

        SetupStep.ConfirmPin ->
            if (normalize(s.first) != normalize(s.second)) {
                // Start the PIN over: both entries cleared, back on the first entry.
                s.copy(step = SetupStep.CreatePin, first = "", second = "", error = SetupError.Mismatch) to null
            } else {
                s to SetupEffect.Commit(Mode.Guardian, s.first)
            }
    }

    private fun back(s: SetupState): SetupState = when {
        s.step == s.origin -> s
        s.step == SetupStep.ConfirmPin -> s.copy(step = SetupStep.CreatePin, second = "", error = null)
        s.step == SetupStep.CreatePin -> s.copy(step = SetupStep.Recap, first = "", second = "", error = null)
        s.step == SetupStep.Recap -> s.copy(step = SetupStep.Picker, first = "", second = "", error = null)
        else -> s
    }

    private fun press(s: SetupState, digit: Char): SetupState {
        if (digit !in '0'..'9') return s
        return when (s.step) {
            SetupStep.CreatePin ->
                if (s.first.length >= SetupFlow.MAX_DIGITS) s else s.copy(first = s.first + digit, error = null)
            SetupStep.ConfirmPin ->
                if (s.second.length >= SetupFlow.MAX_DIGITS) s else s.copy(second = s.second + digit, error = null)
            else -> s
        }
    }

    private fun delete(s: SetupState): SetupState = when (s.step) {
        SetupStep.CreatePin -> s.copy(first = s.first.dropLast(1), error = null)
        SetupStep.ConfirmPin -> s.copy(second = s.second.dropLast(1), error = null)
        else -> s
    }
}
