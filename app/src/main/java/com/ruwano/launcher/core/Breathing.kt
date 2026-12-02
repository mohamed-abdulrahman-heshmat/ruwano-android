package com.ruwano.launcher.core

/** A one-minute breathing pattern: in 4 s, hold 2 s, out 6 s, five times. Pure, so it is unit-tested. */
object Breathing {
    enum class Phase(val seconds: Int) { In(4), Hold(2), Out(6) }

    data class Step(val phase: Phase, val secondsLeft: Int)

    private val cycle = Phase.entries.sumOf { it.seconds }
    const val ROUNDS = 5
    val TOTAL_SECONDS = ROUNDS * Phase.entries.sumOf { it.seconds }

    /** What to do at [second] since the start; null once the minute is over. */
    fun at(second: Int): Step? {
        if (second < 0 || second >= TOTAL_SECONDS) return null
        var t = second % cycle
        for (p in Phase.entries) {
            if (t < p.seconds) return Step(p, p.seconds - t)
            t -= p.seconds
        }
        return null
    }
}
