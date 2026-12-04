package com.ruwano.launcher.core

/**
 * Short windows the guardian opens from the PIN-protected Protection screen, during which the Settings
 * guard lets one kind of screen through. Kept in memory only: a restart of the app closes every window,
 * which is the safe direction.
 *
 * @param nowMs a monotonic clock (not wall time, so changing the phone's date cannot extend a window).
 */
class GuardPass(private val nowMs: () -> Long) {
    enum class Kind {
        /** Android's usage-access screen, needed once to turn on the app watcher. */
        UsageAccess,

        /** Installing an app from outside Play Store (for example an update of Ruwano itself). */
        Install,

        /** Android's Accessibility screen, to turn on the cover's scroll service (see CoverScrollService). */
        Accessibility,

        /** Android's "Display over other apps" screen, needed by the app watcher and the screen cover. */
        Overlay,
    }

    private val until = java.util.concurrent.ConcurrentHashMap<Kind, Long>()

    fun grant(kind: Kind, durationMs: Long) {
        until[kind] = nowMs() + durationMs.coerceIn(0, MAX_MS)
    }

    fun revoke(kind: Kind) {
        until.remove(kind)
    }

    fun revokeAll() = until.clear()

    fun active(kind: Kind): Boolean = remainingMs(kind) > 0

    fun remainingMs(kind: Kind): Long {
        val end = until[kind] ?: return 0
        return (end - nowMs()).coerceAtLeast(0)
    }

    companion object {
        const val USAGE_MS = 2 * 60_000L
        const val INSTALL_MS = 10 * 60_000L
        const val ACCESSIBILITY_MS = 3 * 60_000L
        const val OVERLAY_MS = 2 * 60_000L
        const val MAX_MS = 15 * 60_000L
    }
}
