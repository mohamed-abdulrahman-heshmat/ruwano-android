package com.ruwano.launcher.core

import java.util.WeakHashMap

/**
 * Counts how many screens currently ask for the same window to be kept out of screenshots. The window flag is set when
 * the first one asks and cleared only when the last one lets go, so closing one PIN screen never uncovers another that
 * is still showing on the same window. Keys are held weakly, so a destroyed window is not kept alive.
 */
class WindowHolds<K : Any> {
    private val counts = WeakHashMap<K, Int>()

    /** Adds a hold on [key]. True when this is the first one, so the caller should set the flag. */
    @Synchronized
    fun take(key: K): Boolean {
        val now = (counts[key] ?: 0) + 1
        counts[key] = now
        return now == 1
    }

    /** Lets go of a hold on [key]. True when it was the last one, so the caller should clear the flag. */
    @Synchronized
    fun give(key: K): Boolean {
        val now = (counts[key] ?: return false) - 1
        if (now <= 0) counts.remove(key) else counts[key] = now
        return now <= 0
    }

    @Synchronized
    fun count(key: K): Int = counts[key] ?: 0
}
