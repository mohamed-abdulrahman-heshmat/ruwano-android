package com.ruwano.launcher.core

/**
 * Self-lock to Guardian takes the person's own wait (decided for the owner after the council review of 0.6.12).
 * Guardian mode loosens at once behind a PIN, and the person sets that PIN: an instant switch let them turn off
 * the filter, the watcher and their list in a weak moment, skipping the wait they chose. Nothing changes while
 * the wait runs, and it can be called off. Times are guarded time ([com.ruwano.launcher.data.WaitClock]).
 */
object GuardianSwitchWait {
    /** When the switch may be made: [nowMs] plus [delayMs], unless a wait already runs. Never restarted or shortened. */
    fun start(existingAt: Long?, nowMs: Long, delayMs: Long): Long = existingAt ?: (nowMs + delayMs)

    /** The wait asked for has ended. */
    fun ready(at: Long?, nowMs: Long): Boolean = at != null && nowMs >= at
}
