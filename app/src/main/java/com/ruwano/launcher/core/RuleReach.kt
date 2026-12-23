package com.ruwano.launcher.core

/**
 * How far a rule that closes apps (a pause, hiding, a daily limit, a break, bedtime) reaches right now. Ruwano's own Home
 * always keeps it. An app opened another way (Recents, a notification, a link) is covered only while the Settings guard or
 * the app watcher runs, and a daily limit counts nothing without Android's usage access. The pages that set such a rule say
 * so; before, a break on a phone with neither said "every app closes" and an app opened from Recents (council, 2026-12-23).
 */
enum class RuleReach {
    Everywhere,

    /** Only apps opened from Ruwano. */
    FromRuwanoOnly,

    /** A daily limit never runs out: Ruwano cannot see how long an app was used. */
    TimeNotCounted,
    ;

    companion object {
        /**
         * @param guardOn the Settings guard runs (or is still starting).
         * @param watcherOn the app watcher runs.
         * @param countsTime the rule is a daily limit.
         */
        fun of(guardOn: Boolean, watcherOn: Boolean, usageAccess: Boolean, countsTime: Boolean = false): RuleReach = when {
            countsTime && !usageAccess -> TimeNotCounted
            !guardOn && !watcherOn -> FromRuwanoOnly
            else -> Everywhere
        }
    }
}
