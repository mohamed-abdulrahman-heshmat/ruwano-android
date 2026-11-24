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
 * Stricter is always instant. Looser costs nothing in Test, a wait in Delay lock and the PIN in Supervised.
 */
object FrictionPolicy {
    /** A feature turned off, an entry taken off the list: the Delay lock wait. */
    const val LOOSEN_WAIT_MS = 24L * 3600 * 1000

    /** Delay lock back to Test. */
    const val TO_TEST_WAIT_MS = 24L * 3600 * 1000

    /** Android's Settings opened from Ruwano stay open this long (HS-03). */
    const val SETTINGS_WINDOW_MS = 10L * 60 * 1000

    fun of(change: Change, mode: Mode?, delayMs: Long = LockEngine.REMOVAL_MS): Friction {
        if (mode == null) return Friction.Instant // first run: nothing to protect yet
        return when (change) {
            Change.Tighten, Change.Cosmetic, Change.CancelPending -> Friction.Instant
            Change.Loosen, Change.OpenSystemSettings, Change.ShowHidden -> loosen(mode, LOOSEN_WAIT_MS)
            Change.Uninstall -> loosen(mode, delayMs)
        }
    }

    private fun loosen(mode: Mode, waitMs: Long): Friction = when (mode) {
        Mode.Test -> Friction.Instant
        Mode.SelfLock -> Friction.Wait(waitMs)
        Mode.Guardian -> Friction.Pin
    }

    /**
     * Switching mode (section 3.4). To a stricter mode: instant. Delay lock to Test: 24 hours. Delay lock to
     * Supervised: the person's own chosen wait, so a PIN they know cannot skip it. Supervised to anything: PIN.
     */
    fun switch(from: Mode, to: Mode, delayMs: Long): Friction = when {
        from == to -> Friction.Instant
        from == Mode.Guardian -> Friction.Pin
        from == Mode.Test -> Friction.Instant
        to == Mode.Test -> Friction.Wait(TO_TEST_WAIT_MS)
        else -> Friction.Wait(delayMs) // Delay lock to Supervised
    }

    /** The wait a loosening takes in [mode], or 0 when it is instant or needs the PIN instead. */
    fun waitMs(change: Change, mode: Mode?, delayMs: Long = LockEngine.REMOVAL_MS): Long =
        (of(change, mode, delayMs) as? Friction.Wait)?.ms ?: 0L
}
