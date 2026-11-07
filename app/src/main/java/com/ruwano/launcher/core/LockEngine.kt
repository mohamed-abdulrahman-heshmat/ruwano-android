package com.ruwano.launcher.core

data class RemovalState(val creditedMs: Long, val totalMs: Long)

data class LockState(
    val pinHash: String? = null,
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
 *
 * - Time advances from the monotonic [Clock]; a reboot credits nothing for the time the phone was off
 *   (research: no verified API measures that gap, so the conservative policy is zero).
 * - Time only advances when something calls the engine, so a periodic [checkpoint] must run; otherwise a
 *   reboot discards everything since the last call.
 * - Every state change is saved through [store]; the PIN is kept only as a salted hash.
 * - All public methods are safe to call from several threads (launcher UI, background worker, VPN service).
 */
class LockEngine(
    private val clock: Clock,
    private val hasher: PinHasher = PinHasher(),
    private val store: LockStore? = null,
    initial: LockState = store?.load() ?: LockState(),
) {
    private val lock = Any()
    private var current: LockState = initial

    val state: LockState get() = synchronized(lock) { current }

    val pinSet: Boolean get() = synchronized(lock) { !current.pinHash.isNullOrEmpty() }

    companion object {
        const val MAX_FAILS = 5
        const val LOCK_BASE_MS = 30_000L
        const val REMOVAL_MS = 48L * 3600 * 1000
        const val MIN_PIN_LENGTH = 4
    }

    /** Advance timers from the clock without changing anything else. Call with [lock] held. */
    private fun tick() {
        val now = clock.elapsedMs()
        val boot = clock.bootId()
        val sameBoot = boot == current.bootId && now >= current.lastElapsedMs
        val delta = if (sameBoot) now - current.lastElapsedMs else 0L
        current = current.copy(
            lastElapsedMs = now,
            bootId = boot,
            lockRemainingMs = (current.lockRemainingMs - delta).coerceAtLeast(0),
            removal = current.removal?.let { it.copy(creditedMs = (it.creditedMs + delta).coerceAtMost(it.totalMs)) },
        )
    }

    private fun commit(next: LockState) {
        current = next
        store?.save(next)
    }

    /** Record elapsed time and persist it. Run this periodically and when the app goes to the background. */
    fun checkpoint() {
        synchronized(lock) {
            tick()
            store?.save(current)
        }
    }

    fun verifyPin(pin: String): PinResult = synchronized(lock) {
        tick()
        if (current.lockRemainingMs > 0) {
            commit(current)
            return@synchronized PinResult.Locked(secondsLeft())
        }
        val stored = current.pinHash
        if (!stored.isNullOrEmpty() && hasher.verify(pin, stored)) {
            commit(current.copy(fails = 0))
            return@synchronized PinResult.Ok
        }
        val fails = current.fails + 1
        if (fails % MAX_FAILS == 0) {
            val step = (fails / MAX_FAILS - 1).coerceAtMost(10)
            commit(current.copy(fails = fails, lockRemainingMs = LOCK_BASE_MS shl step))
            return@synchronized PinResult.Locked(secondsLeft())
        }
        commit(current.copy(fails = fails))
        PinResult.Wrong
    }

    private fun secondsLeft() = (current.lockRemainingMs + 999) / 1000

    /** First PIN needs no old one; changing it needs the current one. */
    fun setPin(old: String?, new: String): Boolean = synchronized(lock) {
        if (!hasher.isValid(new)) return@synchronized false
        if (!current.pinHash.isNullOrEmpty() && (old == null || verifyPin(old) != PinResult.Ok)) return@synchronized false
        commit(current.copy(pinHash = hasher.hash(new), fails = 0))
        true
    }

    /**
     * Guardian mode: starting needs the PIN, unless [forgotPin] (same countdown, no PIN; an honest limit).
     * Self-lock mode: needs no one's permission.
     */
    fun startRemoval(mode: Mode, pin: String?, forgotPin: Boolean = false): RemovalResult = synchronized(lock) {
        tick()
        if (current.removal != null) return@synchronized RemovalResult.AlreadyRunning
        if (mode == Mode.Guardian && !forgotPin) {
            val r = verifyPin(pin ?: "")
            if (r != PinResult.Ok) return@synchronized RemovalResult.PinRejected(r)
        }
        commit(current.copy(removal = RemovalState(0, REMOVAL_MS)))
        RemovalResult.Started
    }

    /** Cancelling adds protection back, so it is immediate (asymmetric locking). */
    fun cancelRemoval() {
        synchronized(lock) {
            tick()
            commit(current.copy(removal = null))
        }
    }

    fun removalStatus(): RemovalStatus = synchronized(lock) {
        tick()
        val r = current.removal ?: return@synchronized RemovalStatus.NotStarted
        if (r.creditedMs >= r.totalMs) RemovalStatus.Eligible else RemovalStatus.Counting(r.totalMs - r.creditedMs)
    }

    /**
     * Pure question, consumes no attempt: does this switch reduce protection and so need the PIN?
     * Self-lock to Guardian adds protection; Guardian to Self-lock reduces it. With no PIN set there is
     * nothing to check against, so no PIN is required.
     */
    fun requiresPinToSwitch(from: Mode, to: Mode): Boolean = from == Mode.Guardian && to == Mode.SelfLock && pinSet

    /** Authorise a switch, spending a PIN attempt only when one is really required. */
    fun authorizeModeSwitch(from: Mode, to: Mode, pin: String?): Boolean = synchronized(lock) {
        if (from == to || !requiresPinToSwitch(from, to)) return@synchronized true
        verifyPin(pin ?: "") == PinResult.Ok
    }
}
