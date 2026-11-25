package com.ruwano.launcher.core

/**
 * Self-lock to Guardian takes the person's own wait (decided for the owner after the council review of 0.6.12).
 * Guardian mode loosens at once behind a PIN, and the person sets that PIN: an instant switch let them turn off
 * the filter, the watcher and their list in a weak moment, skipping the wait they chose. Nothing changes while
 * the wait runs, and it can be called off. Times are guarded time ([com.ruwano.launcher.data.WaitClock]).
 */
object GuardianSwitchWait {
    /** When the switch may be made: [nowMs] plus [delayMs], unless a wait already runs. Never restarted or shortened. */
    fun start(existingAt: Long?, nowMs: Long, delayMs: Long): Long =
        // A wait that ended and was not used in its hour starts again in full.
        if (existingAt != null && nowMs - existingAt < READY_FOR_MS) existingAt else nowMs + delayMs

    /**
     * Ready only for [READY_FOR_MS] after the wait ends. A wait kept ready for good let one tap skip every wait
     * weeks later, in a weak moment (code review); after the window it must be started again.
     */
    fun ready(at: Long?, nowMs: Long): Boolean = at != null && nowMs >= at && nowMs - at < READY_FOR_MS

    /** The wait ended more than [READY_FOR_MS] ago and was not used: it counts as never asked. */
    fun lapsed(at: Long, nowMs: Long): Boolean = nowMs - at >= READY_FOR_MS

    /** One hour to use a finished wait. */
    const val READY_FOR_MS = 60L * 60 * 1000
}
