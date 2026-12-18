package com.ruwano.launcher.core

/** Persistence seam for [LockEngine]; the Android implementation lives outside `core`. */
interface LockStore {
    fun load(): LockState

    /**
     * Returns false when the write failed. [durable] asks for a write that is on disk before returning;
     * a non-durable save (periodic checkpoint) may be deferred and still reports true.
     */
    fun save(state: LockState, durable: Boolean): Boolean
}

/**
 * Plain-text encoding of [LockState] (one `key=value` per line). Unknown keys are ignored.
 *
 * How a saved string loads (the mode line decides first run versus set up):
 * - blank or missing text: first run
 * - `mode=unset`: first run, unless a PIN hash is present (then Guardian)
 * - `mode=guardian` or `mode=selflock`: that mode
 * - no `mode` line, or no readable line at all: Guardian (every build writes the mode line, so this text is
 *   damaged or changed by hand; unreadable means protective)
 * - any other `mode` value: Guardian (unreadable means protective)
 */
object LockStateCodec {
    fun encode(s: LockState): String = buildString {
        line(
            "mode",
            when (s.mode) {
                null -> "unset"
                Mode.Guardian -> "guardian"
                Mode.Test -> "test"
            },
        )
        s.pinHash?.let { line("pinHash", it) }
        line("fails", s.fails.toString())
        line("lockRemainingMs", s.lockRemainingMs.toString())
        line("lastElapsedMs", s.lastElapsedMs.toString())
        line("bootId", s.bootId)
        line("delayMs", s.delayMs.toString())
        s.removal?.let {
            line("removalCredited", it.creditedMs.toString())
            line("removalTotal", it.totalMs.toString())
        }
    }

    private fun StringBuilder.line(k: String, v: String) {
        append(k).append('=').append(v.replace('\n', ' ')).append('\n')
    }

    fun decode(text: String?): LockState {
        if (text.isNullOrBlank()) return LockState()
        val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
        if (m.isEmpty()) return LockState(mode = Mode.Guardian)
        val credited = m["removalCredited"]?.toLongOrNull()
        val total = m["removalTotal"]?.toLongOrNull()
        val pinHash = m["pinHash"]?.takeIf { it.isNotEmpty() }
        val mode: Mode? = when (m["mode"]) {
            "unset" -> if (pinHash != null) Mode.Guardian else null
            null -> Mode.Guardian
            "guardian" -> Mode.Guardian
            // Self-lock was removed (owner, 2026-12-16). It had no PIN, so the trial is the only mode it can become.
            "selflock", "self", "me" -> Mode.Test
            "test" -> Mode.Test
            "child", "supervised" -> Mode.Guardian
            else -> Mode.Guardian
        }
        return LockState(
            pinHash = pinHash,
            fails = m["fails"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
            // Never longer than the longest lock LockEngine sets: a damaged line must not shut the PIN out for years.
            lockRemainingMs = m["lockRemainingMs"]?.toLongOrNull()?.coerceIn(0, LockEngine.LOCK_BASE_MS shl 10) ?: 0,
            removal = if (credited != null && total != null && total > 0) {
                // Guardian never waits less than 48 hours: a damaged length cannot end a running wait early.
                val length = if (mode == Mode.Guardian) total.coerceAtLeast(LockEngine.REMOVAL_MS) else total
                RemovalState(credited.coerceIn(0, length), length)
            } else {
                null
            },
            lastElapsedMs = m["lastElapsedMs"]?.toLongOrNull() ?: 0,
            bootId = m["bootId"] ?: "",
            mode = mode,
            // Guardian keeps at least 48 hours (LockEngine never sets less there), so a damaged line that reads as the
            // one-day wait of the old Self-lock cannot halve it.
            delayMs = (m["delayMs"]?.toLongOrNull()?.takeIf { it in LockEngine.ALLOWED_DELAYS_MS } ?: LockEngine.REMOVAL_MS)
                .let { if (mode == Mode.Guardian) it.coerceAtLeast(LockEngine.REMOVAL_MS) else it },
        )
    }
}
