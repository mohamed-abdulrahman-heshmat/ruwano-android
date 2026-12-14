package com.ruwano.launcher.core

/**
 * A short breath before an app the person chose opens from Ruwano (benchmark, 2026-12-14: one sec reports that a short
 * pause before an app cuts its use, and the UX board says help in the hard moment has seconds). Longer in the late-night
 * hours ([NightWindow]), when urges are most common. The app always opens after it: this asks for a moment, it closes
 * nothing.
 */
object BreatheFirst {
    const val DAY_SECONDS = 5
    const val NIGHT_SECONDS = 15

    fun seconds(minuteOfDay: Int): Int = if (NightWindow.contains(minuteOfDay)) NIGHT_SECONDS else DAY_SECONDS

    /** True when [pkg] asks for a breath first. */
    fun asks(prefs: AppPrefs, pkg: String): Boolean = pkg in prefs.breatheFirst
}
