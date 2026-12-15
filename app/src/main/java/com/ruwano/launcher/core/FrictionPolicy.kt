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
}

/** What a change costs before it takes effect. */
sealed interface Friction {
    data object Instant : Friction

    data object Pin : Friction
}

/**
 * The one place that decides how hard a change is (X-01, MD-03). Screens ask it; none decides on its own.
 * Stricter is always instant. Looser costs nothing in the trial and the PIN in Guardian mode.
 */
object FrictionPolicy {
    fun of(change: Change, mode: Mode?): Friction {
        if (mode == null) return Friction.Instant // first run: nothing to protect yet
        return when (change) {
            Change.Tighten, Change.Cosmetic, Change.CancelPending -> Friction.Instant
            Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden -> loosen(mode)
        }
    }

    private fun loosen(mode: Mode): Friction = when (mode) {
        // The trial (Test) has no lock. Guardian mode asks for the guardian's PIN.
        Mode.Test -> Friction.Instant
        Mode.Guardian -> Friction.Pin
    }
}
