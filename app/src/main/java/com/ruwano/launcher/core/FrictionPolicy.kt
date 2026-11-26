package com.ruwano.launcher.core

/** What a change does to protection (UX plan, matrix 3.3). */
enum class Change {
    /** Adds protection: a higher sensitivity, an app added, a switch turned on. */
    Tighten,

    /** Looks only: style, colors, language, app icons, daily line. */
    Cosmetic,

    /** Calls off a pending loosening. It keeps protection on, so it is always instant. */
    CancelPending,

    /** Lowers protection: a feature off, a weaker setting, an app off a list, a shorter wait. */
    Loosen,

    /** Opens Android's own Settings for a short time. */
    OpenSystemSettings,

    /** Shows a hidden app again. */
    ShowHidden,

    /** Removes Ruwano. */
    Uninstall,
}

/** What a change costs before it takes effect. */
sealed interface Friction {
    data object Instant : Friction

    data class Wait(val ms: Long) : Friction

    data object Pin : Friction
}

/**
 * The one place that decides how hard a change is (X-01, MD-03). Screens ask it; none decides on its own.
 * Stricter is always instant. Looser costs nothing in the trial, a wait in Self-lock and the PIN in Guardian mode.
 */
object FrictionPolicy {
    /**
     * A feature turned off, an entry taken off the list: the Self-lock wait. 90 minutes outlasts an urge (they
     * usually peak and fade within about half an hour); when it ends the person must confirm, or protection stays
     * ([com.ruwano.launcher.data.LooseningConfirm]). Turning protection off for good has its own, longer wait.
     */
    const val LOOSEN_WAIT_MS = 90L * 60 * 1000

    /** Android's Settings opened from Ruwano stay open this long (HS-03). */
    const val SETTINGS_WINDOW_MS = 10L * 60 * 1000

    fun of(change: Change, mode: Mode?): Friction {
        if (mode == null) return Friction.Instant // first run: nothing to protect yet
        return when (change) {
            Change.Tighten, Change.Cosmetic, Change.CancelPending -> Friction.Instant
            Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden, Change.Uninstall -> loosen(mode)
        }
    }

    private fun loosen(mode: Mode): Friction = when (mode) {
        // The trial (Test) has no lock. Self-lock has no PIN: loosening waits. Guardian mode asks for the guardian's PIN.
        Mode.Test -> Friction.Instant
        Mode.SelfLock -> Friction.Wait(LOOSEN_WAIT_MS)
        Mode.Guardian -> Friction.Pin
    }

    /** The wait a loosening takes in [mode], or 0 when it is instant or needs the PIN instead. */
    fun waitMs(change: Change, mode: Mode?): Long = (of(change, mode) as? Friction.Wait)?.ms ?: 0L
}
