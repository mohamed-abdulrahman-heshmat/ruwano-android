package com.ruwano.launcher.core

sealed interface PinResult {
    data object Ok : PinResult
    data object Wrong : PinResult
    data class Locked(val secondsLeft: Long) : PinResult
}

sealed interface SetupResult {
    data object Ok : SetupResult
    data object InvalidPin : SetupResult
    data object InvalidDelay : SetupResult
    data object AlreadySetUp : SetupResult
    data object StoreFailed : SetupResult
}

sealed interface SwitchResult {
    data object Ok : SwitchResult
    data object Same : SwitchResult
    data object NeedsSetup : SwitchResult
    data object RemovalPending : SwitchResult

    /** A move the rules never allow (back to the trial from a real mode). */
    data object NotAllowed : SwitchResult
    data object InvalidNewPin : SwitchResult
    data class PinRejected(val result: PinResult) : SwitchResult
    data object StoreFailed : SwitchResult
}

sealed interface RemovalResult {
    data object Started : RemovalResult
    data object AlreadyRunning : RemovalResult
    data object NeedsSetup : RemovalResult
    data class PinRejected(val result: PinResult) : RemovalResult
    data object StoreFailed : RemovalResult
}

sealed interface CancelResult {
    data object Ok : CancelResult
    data object NothingToCancel : CancelResult

    /** The guardian's PIN was given and is wrong: an attempt was spent, nothing was called off. */
    data object PinRejected : CancelResult
    data object StoreFailed : CancelResult
}

sealed interface ConfirmResult {
    data object Ok : ConfirmResult
    data object NotEligible : ConfirmResult
    data object StoreFailed : ConfirmResult
}

sealed interface SetPinResult {
    data object Ok : SetPinResult
    data object InvalidFormat : SetPinResult
    data object NotGuardian : SetPinResult
    data class PinRejected(val result: PinResult) : SetPinResult
    data object StoreFailed : SetPinResult
}

sealed interface RemovalStatus {
    data object NotStarted : RemovalStatus
    data class Counting(val remainingMs: Long) : RemovalStatus

    /** Completion only makes removal possible; it never disables protection by itself. */
    data object Eligible : RemovalStatus
}
