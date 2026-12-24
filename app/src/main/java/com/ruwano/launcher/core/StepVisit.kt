package com.ruwano.launcher.core

/** A visit to an Android settings screen that Ruwano opened for a permission step. */
object StepVisit {
    /**
     * Ruwano left the screen: until when the page it was left from stays open behind the step, or 0 when it closes now.
     * Closing it takes back every pass it gave, so a button that did not announce its step had Android's page closed the
     * moment it opened (quiet notifications on Protection). The pass itself is therefore enough: it is given only when an
     * Android step really opens, and in Guardian mode only behind the PIN ([SystemPass.grants]).
     *
     * All times are on the monotonic clock.
     * @param armedAt when a button last said that a step is about to open, [armedUntil] how long that counts.
     * @param openedAt when an Android screen last opened: a step that was announced and never opened keeps nothing open.
     * @param passUntil the end of the Settings pass, 0 when there is none.
     */
    fun keptUntil(nowMs: Long, armedAt: Long, armedUntil: Long, openedAt: Long, passUntil: Long): Long {
        val announced = if (openedAt >= armedAt) armedUntil else 0L
        return maxOf(announced, passUntil).takeIf { it > nowMs } ?: 0L
    }
}
