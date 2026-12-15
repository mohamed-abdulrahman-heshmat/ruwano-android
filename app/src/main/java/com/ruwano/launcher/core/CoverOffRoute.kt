package com.ruwano.launcher.core

/**
 * What turning the screen cover off does when asked from outside Ruwano's settings: the cover button, the Quick
 * Settings tile, the notice. The same price as the switch in settings ([FrictionPolicy]): right away in the trial,
 * the Self-lock wait, the guardian's PIN in Guardian mode. A button over the screen must never be a way around them.
 */
enum class CoverOffRoute {
    /** Nothing to turn off. */
    AlreadyOff,

    /** Off now (the trial, or the first run). */
    Now,

    /** The Self-lock wait starts; the cover stays on until it is over and confirmed. */
    Wait,

    /** Ruwano's Protection page, which asks for the guardian's PIN. */
    Guardian,
    ;

    companion object {
        fun of(running: Boolean, mode: Mode?): CoverOffRoute {
            if (!running) return AlreadyOff
            return when (FrictionPolicy.of(Change.Loosen, mode)) {
                Friction.Instant -> Now
                is Friction.Wait -> Wait
                Friction.Pin -> Guardian
            }
        }
    }
}
