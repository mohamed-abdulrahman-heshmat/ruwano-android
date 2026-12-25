package com.ruwano.launcher.core

/**
 * When to ask the filter's service again while it does not answer. A lookup of a browser asks it too, but without one the
 * warning stayed after the service was back. Only asked for while someone can see the answer (a page of Ruwano, the Quick
 * Settings button) or by the check every 15 minutes, so it needs no timer of its own.
 */
class ResolverRetry(private val elapsedMs: () -> Long) {
    private var tries = 0
    private var lastMs = 0L

    /** True when it is time for another try, which is then counted. The first one is due at once. */
    @Synchronized
    fun due(): Boolean {
        val now = elapsedMs()
        if (tries > 0 && now - lastMs < WAITS_MS[minOf(tries, WAITS_MS.size) - 1]) return false
        tries++
        lastMs = now
        return true
    }

    /** The service answered, or the network is a new one: the next try waits for nothing. */
    @Synchronized
    fun reset() {
        tries = 0
    }

    private companion object {
        val WAITS_MS = longArrayOf(10_000, 20_000, 40_000, 60_000)
    }
}
