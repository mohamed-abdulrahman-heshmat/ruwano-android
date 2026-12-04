package com.ruwano.launcher.core

data class RemovalState(val creditedMs: Long, val totalMs: Long)

/** How long turning protection off waits, as the screens name it. Self-lock chose one at setup; Guardian is 48 hours. */
enum class RemovalWait {
    Day,
    TwoDays,
    Week,
    ;

    companion object {
        fun of(delayMs: Long): RemovalWait = when (delayMs) {
            24L * 3600 * 1000 -> Day
            7L * 24 * 3600 * 1000 -> Week
            else -> TwoDays
        }
    }
}

/** [mode] is null on a fresh install (first run); a non-null mode means setup is done. */
data class LockState(
    val pinHash: String? = null,
    val fails: Int = 0,
    val lockRemainingMs: Long = 0,
    val removal: RemovalState? = null,
    val lastElapsedMs: Long = 0,
    val bootId: String = "",
    val mode: Mode? = null,
    /** How long a removal wait lasts. Chosen at Self-lock setup (24 hours, 48 hours or 7 days); Guardian mode uses 48 hours. */
    val delayMs: Long = 48L * 3600 * 1000,
)

/**
 * Seam 2 of the brief: PIN checks with attempt limits, delayed removal, asymmetric locking.
 *
 * - The engine owns the [Mode]. Callers no longer pass it; `null` means first run.
 * - Time advances from the monotonic [Clock]; a reboot credits nothing for the time the phone was off
 *   (research: no verified API measures that gap, so the conservative policy is zero).
 * - Time only advances when something calls a mutating method or [checkpoint], so a periodic [checkpoint]
 *   must run; otherwise a reboot discards everything since the last call.
 * - A state change is published (to memory and to readers) only after [store] confirms the write.
 *   The one exception is a wrong or locked PIN try, which counts in memory even when its save fails,
 *   so guesses never become free while the disk fails.
 * - The PIN is kept only as a salted hash.
 * - Mutating methods are serialised by one lock and may hold it during PBKDF2. Readers ([state], [mode],
 *   [pinSet], [lockSecondsLeft], [removalStatus]) never take the lock: they use the last published state.
 */
class LockEngine(
    private val clock: Clock,
    private val hasher: PinHasher = PinHasher(),
    private val store: LockStore? = null,
    initial: LockState = store?.load() ?: LockState(),
) {
    private val lock = Any()
    private var current: LockState = initial

    @Volatile private var published: LockState = initial

    /** The last published state. Does not advance time. */
    val state: LockState get() = published

    val mode: Mode? get() = published.mode

    val pinSet: Boolean get() = !published.pinHash.isNullOrEmpty()

    companion object {
        const val MAX_FAILS = 5
        const val LOCK_BASE_MS = 30_000L
        const val REMOVAL_MS = 48L * 3600 * 1000
        const val MIN_PIN_LENGTH = 8
        val ALLOWED_DELAYS_MS = listOf(24L * 3600 * 1000, REMOVAL_MS, 7L * 24 * 3600 * 1000)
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

    /** Save, then publish. Returns false (and changes nothing visible) when the write failed. Call with [lock] held. */
    private fun commit(next: LockState): Boolean {
        val ok = store?.save(next, durable = true) ?: true
        if (ok) {
            current = next
            published = next
        }
        return ok
    }

    /** A PIN try is published even when the save fails (the safe direction). Call with [lock] held. */
    private fun commitAttempt(next: LockState) {
        store?.save(next, durable = true)
        current = next
        published = next
    }

    /** Record elapsed time and persist it. Run this periodically and when the app goes to the background. */
    fun checkpoint() {
        synchronized(lock) {
            tick()
            store?.save(current, durable = false)
            published = current
        }
    }

    fun verifyPin(pin: String): PinResult = synchronized(lock) {
        tick()
        verifyLocked(pin)
    }

    /** Call with [lock] held and after [tick]. With no stored hash this returns Wrong and counts nothing. */
    private fun verifyLocked(pin: String): PinResult {
        if (current.lockRemainingMs > 0) {
            commitAttempt(current)
            return PinResult.Locked(secondsLeft())
        }
        val stored = current.pinHash
        if (stored.isNullOrEmpty()) return PinResult.Wrong
        if (hasher.verify(pin, stored)) {
            commitAttempt(current.copy(fails = 0))
            return PinResult.Ok
        }
        val fails = current.fails + 1
        if (fails % MAX_FAILS == 0) {
            val step = (fails / MAX_FAILS - 1).coerceAtMost(10)
            commitAttempt(current.copy(fails = fails, lockRemainingMs = LOCK_BASE_MS shl step))
            return PinResult.Locked(secondsLeft())
        }
        commitAttempt(current.copy(fails = fails))
        return PinResult.Wrong
    }

    private fun secondsLeft() = (current.lockRemainingMs + 999) / 1000

    /** Verify a PIN that a caller may have left out. A missing PIN is Wrong and spends no attempt. */
    private fun verifyOptional(pin: String?): PinResult = if (pin == null) PinResult.Wrong else verifyLocked(pin)

    /**
     * Finish first-run setup in one save. Guardian needs a valid [pin]; SelfLock needs none.
     * Only valid while the mode is unset.
     */
    fun completeSetup(mode: Mode, pin: String? = null, delayMs: Long = REMOVAL_MS): SetupResult = synchronized(lock) {
        tick()
        if (current.mode != null) return@synchronized SetupResult.AlreadySetUp
        val hash: String? = when (mode) {
            Mode.Guardian -> {
                if (pin == null || !hasher.isValid(pin)) return@synchronized SetupResult.InvalidPin
                hasher.hash(pin)
            }
            Mode.SelfLock, Mode.Test -> {
                if (pin != null) return@synchronized SetupResult.InvalidPin
                null
            }
        }
        if (mode == Mode.SelfLock && delayMs !in ALLOWED_DELAYS_MS) return@synchronized SetupResult.InvalidDelay
        val chosen = if (mode == Mode.SelfLock) delayMs else REMOVAL_MS
        val next = current.copy(mode = mode, pinHash = hash, fails = 0, lockRemainingMs = 0, delayMs = chosen)
        if (commit(next)) SetupResult.Ok else SetupResult.StoreFailed
    }

    /**
     * Switch mode in one save. To Guardian: [newPin] is the new Guardian PIN ([pin] is unused).
     * To SelfLock: [pin] is the current Guardian PIN ([newPin] is unused) and the PIN hash is cleared.
     * Refused while a removal is pending, and always refused back to Test. The wait for the full stop only ever gets
     * longer across switches: To Guardian keeps the longer of the chosen wait and 48 hours; To SelfLock keeps the wait as it is.
     * From the trial to SelfLock the person picks the wait ([delayMs], one of setup's choices), as setup asks (audit U5).
     */
    fun switchMode(to: Mode, pin: String? = null, newPin: String? = null, delayMs: Long? = null): SwitchResult = synchronized(lock) {
        tick()
        val from = current.mode ?: return@synchronized SwitchResult.NeedsSetup
        if (from == to) return@synchronized SwitchResult.Same
        // The trial is only a first-run choice. Going back to it from a real mode would open an instant way to
        // turn protection off (its stop takes 1 ms), whatever wait or PIN the real mode had.
        if (to == Mode.Test) return@synchronized SwitchResult.NotAllowed
        if (current.removal != null) return@synchronized SwitchResult.RemovalPending
        val next = when (to) {
            Mode.Guardian -> {
                if (newPin == null || !hasher.isValid(newPin)) return@synchronized SwitchResult.InvalidNewPin
                // A switch never shortens the wait for turning protection off: the longer of the one chosen and 48 hours stays.
                val delay = maxOf(current.delayMs, REMOVAL_MS)
                current.copy(mode = to, pinHash = hasher.hash(newPin), fails = 0, lockRemainingMs = 0, delayMs = delay)
            }
            Mode.SelfLock, Mode.Test -> {
                // Leaving child mode needs the PIN. Between the modes without a PIN there is nothing to ask.
                if (from == Mode.Guardian) {
                    val r = verifyOptional(pin)
                    if (r != PinResult.Ok) return@synchronized SwitchResult.PinRejected(r)
                }
                // The trial's wait was never chosen by the person; a real one is chosen here, from setup's choices.
                val chosen = delayMs?.takeIf { from == Mode.Test && to == Mode.SelfLock && it in ALLOWED_DELAYS_MS }
                val delay = chosen ?: current.delayMs
                current.copy(mode = to, pinHash = null, fails = 0, lockRemainingMs = 0, delayMs = delay)
            }
        }
        if (commit(next)) SwitchResult.Ok else SwitchResult.StoreFailed
    }

    /** Change the Guardian PIN. The current PIN is always required. */
    fun setPin(old: String?, new: String): SetPinResult = synchronized(lock) {
        tick()
        if (current.mode != Mode.Guardian) return@synchronized SetPinResult.NotGuardian
        if (!hasher.isValid(new)) return@synchronized SetPinResult.InvalidFormat
        val r = verifyOptional(old)
        if (r != PinResult.Ok) return@synchronized SetPinResult.PinRejected(r)
        if (commit(current.copy(pinHash = hasher.hash(new), fails = 0))) SetPinResult.Ok else SetPinResult.StoreFailed
    }

    /**
     * Guardian mode: starting needs [pin], unless [forgotPin] (same countdown, no PIN; an honest limit).
     * Self-lock mode: needs no one's permission; [forgotPin] has no effect.
     */
    fun startRemoval(pin: String? = null, forgotPin: Boolean = false): RemovalResult = synchronized(lock) {
        tick()
        val mode = current.mode ?: return@synchronized RemovalResult.NeedsSetup
        if (current.removal != null) return@synchronized RemovalResult.AlreadyRunning
        if (mode == Mode.Guardian && !forgotPin) {
            val r = verifyOptional(pin)
            if (r != PinResult.Ok) return@synchronized RemovalResult.PinRejected(r)
        }
        // Only the trial comes off at once (a 1 ms wait, so the saved state still reads back). Self-lock waits for the
        // time its owner chose. Guardian mode waits too: the PIN alone does not shorten it (product decision). This is
        // the only place that sets the length of the full stop; FrictionPolicy covers the smaller loosenings.
        val total = if (mode == Mode.Test) 1L else current.delayMs
        if (commit(current.copy(removal = RemovalState(0, total)))) RemovalResult.Started else RemovalResult.StoreFailed
    }

    /**
     * Stops a removal wait. Needs no PIN in either mode: it only keeps protection on. A child who chose "Forgot
     * PIN" in a weak moment can take it back at once (owner decision, 0.6.6).
     * No removal returns NothingToCancel. In child mode an Eligible removal needs the Guardian [pin] to be called off:
     * without it, it could only be finished. With the PIN, the guardian keeps protection on (before, nothing could, and
     * anyone could finish it later through Forgot PIN).
     */
    fun cancelRemoval(pin: String? = null): CancelResult = synchronized(lock) {
        tick()
        if (current.mode == null) return@synchronized CancelResult.NothingToCancel
        val removal = current.removal ?: return@synchronized CancelResult.NothingToCancel
        if (removal.creditedMs >= removal.totalMs && current.mode == Mode.Guardian) {
            if (pin == null) return@synchronized CancelResult.NothingToCancel
            // A wrong PIN spent an attempt: said as such, never as "nothing to cancel".
            if (verifyOptional(pin) != PinResult.Ok) return@synchronized CancelResult.PinRejected
        }
        if (commit(current.copy(removal = null))) CancelResult.Ok else CancelResult.StoreFailed
    }

    /** Ends protection after an Eligible removal: back to first run, keeping only the clock fields. */
    fun confirmRemoval(): ConfirmResult = synchronized(lock) {
        tick()
        val removal = current.removal
        if (removal == null || removal.creditedMs < removal.totalMs) return@synchronized ConfirmResult.NotEligible
        val next = LockState(lastElapsedMs = current.lastElapsedMs, bootId = current.bootId)
        if (commit(next)) ConfirmResult.Ok else ConfirmResult.StoreFailed
    }

    /** Elapsed time since the published state was captured; zero credit across a reboot or a backwards clock. */
    private fun elapsedSince(s: LockState): Long {
        val now = clock.elapsedMs()
        return if (clock.bootId() == s.bootId && now >= s.lastElapsedMs) now - s.lastElapsedMs else 0L
    }

    /** Seconds left in a PIN wait, 0 when none. Spends no attempt and never takes the engine lock. */
    fun lockSecondsLeft(): Long {
        val s = published
        val remaining = (s.lockRemainingMs - elapsedSince(s)).coerceAtLeast(0)
        return (remaining + 999) / 1000
    }

    /** Never takes the engine lock and does not publish; [checkpoint] and the mutating calls do. */
    fun removalStatus(): RemovalStatus {
        val s = published
        val r = s.removal ?: return RemovalStatus.NotStarted
        val credited = (r.creditedMs + elapsedSince(s)).coerceAtMost(r.totalMs)
        return if (credited >= r.totalMs) RemovalStatus.Eligible else RemovalStatus.Counting(r.totalMs - credited)
    }
}
