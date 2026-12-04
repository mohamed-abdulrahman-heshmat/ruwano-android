package com.ruwano.launcher.core

/**
 * Self-lock: whether a loosening whose wait ends at `dueAtMs` was confirmed. A yes counts only for a wait that had
 * ended and was still inside its window when the yes came. A later yes, given for another wait, never turns a missed
 * one into a confirmed one, and neither does an older yes after the date was set back. Pure, so it is unit-tested.
 */
object ConfirmWindow {
    enum class State { Waiting, NeedsConfirm, Confirmed, Missed }

    fun state(nowMs: Long, dueAtMs: Long, confirmedAtMs: Long, windowMs: Long): State = when {
        nowMs < dueAtMs -> State.Waiting
        // A yes from the future (given before the date was set back) never confirms a wait in advance.
        confirmedAtMs in dueAtMs..minOf(dueAtMs + windowMs, nowMs) -> State.Confirmed
        nowMs > dueAtMs + windowMs -> State.Missed
        else -> State.NeedsConfirm
    }
}
