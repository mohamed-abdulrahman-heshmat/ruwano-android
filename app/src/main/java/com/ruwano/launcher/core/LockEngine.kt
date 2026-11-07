package com.ruwano.launcher.core

/**
 * Monotonic time source. [bootId] changes on every reboot. The wall clock is deliberately not part of
 * this interface, so changing the phone's date cannot shorten a countdown.
 */
interface Clock {
    fun elapsedMs(): Long
    fun bootId(): String
}

data class RemovalState(val creditedMs: Long, val totalMs: Long)

data class LockState(
    val pin: String? = null,
    val fails: Int = 0,
    val lockRemainingMs: Long = 0,
    val removal: RemovalState? = null,
    val lastElapsedMs: Long = 0,
    val bootId: String = "",
)

sealed interface PinResult {
    data object Ok : PinResult
    data object Wrong : PinResult
    data class Locked(val secondsLeft: Long) : PinResult
}

sealed interface RemovalResult {
    data object Started : RemovalResult
    data object AlreadyRunning : RemovalResult
    data class PinRejected(val result: PinResult) : RemovalResult
}

sealed interface RemovalStatus {
    data object NotStarted : RemovalStatus
    data class Counting(val remainingMs: Long) : RemovalStatus

    /** Completion only makes removal possible; it never disables protection by itself. */
    data object Eligible : RemovalStatus
}

/**
 * Seam 2 of the brief: PIN checks with attempt limits, delayed removal, asymmetric locking.
 * Time advances from the monotonic clock; a reboot credits nothing for the time the phone was off
 * (research: no verified API measures that gap, so the conservative policy is zero).
 */
class LockEngine(private val clock: Clock, initial: LockState = LockState()) {
    var state: LockState = initial
        private set

    companion object {
        const val MAX_FAILS = 5
        const val LOCK_BASE_MS = 30_000L
        const val REMOVAL_MS = 48L * 3600 * 1000
        const val MIN_PIN_LENGTH = 4
    }

    private fun tick() {
        val now = clock.elapsedMs()
        val boot = clock.bootId()
        val sameBoot = boot == state.bootId && now >= state.lastElapsedMs
        val delta = if (sameBoot) now - state.lastElapsedMs else 0L
        state = state.copy(
            lastElapsedMs = now,
            bootId = boot,
            lockRemainingMs = (state.lockRemainingMs - delta).coerceAtLeast(0),
            removal = state.removal?.let { it.copy(creditedMs = (it.creditedMs + delta).coerceAtMost(it.totalMs)) },
        )
    }

    val pinSet: Boolean get() = !state.pin.isNullOrEmpty()

    fun verifyPin(pin: String): PinResult {
        tick()
        if (state.lockRemainingMs > 0) return PinResult.Locked(secondsLeft())
        val stored = state.pin
        if (!stored.isNullOrEmpty() && pin == stored) {
            state = state.copy(fails = 0)
            return PinResult.Ok
        }
        val fails = state.fails + 1
        state = state.copy(fails = fails)
        if (fails % MAX_FAILS == 0) {
            val step = (fails / MAX_FAILS - 1).coerceAtMost(10)
            state = state.copy(lockRemainingMs = LOCK_BASE_MS shl step)
            return PinResult.Locked(secondsLeft())
        }
        return PinResult.Wrong
    }

    private fun secondsLeft() = (state.lockRemainingMs + 999) / 1000

    /** First PIN needs no old one; changing it needs the current one. */
    fun setPin(old: String?, new: String): Boolean {
        if (new.length < MIN_PIN_LENGTH || !new.all { it.isDigit() }) return false
        if (pinSet && (old == null || verifyPin(old) != PinResult.Ok)) return false
        state = state.copy(pin = new)
        return true
    }

    /**
     * Guardian mode: starting needs the PIN, unless [forgotPin] (same countdown, no PIN; an honest limit).
     * Self-lock mode: needs no one's permission.
     */
    fun startRemoval(mode: Mode, pin: String?, forgotPin: Boolean = false): RemovalResult {
        tick()
        if (state.removal != null) return RemovalResult.AlreadyRunning
        if (mode == Mode.Guardian && !forgotPin) {
            val r = verifyPin(pin ?: "")
            if (r != PinResult.Ok) return RemovalResult.PinRejected(r)
        }
        state = state.copy(removal = RemovalState(0, REMOVAL_MS))
        return RemovalResult.Started
    }

    /** Cancelling adds protection back, so it is immediate (asymmetric locking). */
    fun cancelRemoval() {
        tick()
        state = state.copy(removal = null)
    }

    fun removalStatus(): RemovalStatus {
        tick()
        val r = state.removal ?: return RemovalStatus.NotStarted
        return if (r.creditedMs >= r.totalMs) RemovalStatus.Eligible else RemovalStatus.Counting(r.totalMs - r.creditedMs)
    }

    /** Self-lock to Guardian adds protection (free); Guardian to Self-lock reduces it (needs the PIN). */
    fun canSwitchMode(from: Mode, to: Mode, pin: String?): Boolean = when {
        from == to -> true
        from == Mode.SelfLock && to == Mode.Guardian -> true
        else -> verifyPin(pin ?: "") == PinResult.Ok
    }
}
