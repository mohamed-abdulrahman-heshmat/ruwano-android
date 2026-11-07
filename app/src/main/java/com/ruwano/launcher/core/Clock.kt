package com.ruwano.launcher.core

/**
 * Monotonic time source. [bootId] changes on every reboot. The wall clock is deliberately not part of
 * this interface, so changing the phone's date cannot shorten a countdown.
 */
interface Clock {
    fun elapsedMs(): Long
    fun bootId(): String
}
