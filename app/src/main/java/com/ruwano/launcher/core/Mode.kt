package com.ruwano.launcher.core

/**
 * The three protection modes (UX plan, section 3). The stored names stay as they were, so no saved
 * setup needs a migration:
 * - [Test]: the person tries everything; protection runs for real, and every loosening is instant.
 * - [SelfLock], shown as "Delay lock": the person alone; loosening waits.
 * - [Guardian], shown as "Supervised": another person holds the PIN; loosening needs it.
 */
enum class Mode {
    Guardian,
    SelfLock,
    Test,
    ;

    /** How strict the mode is; a higher rank is harder to loosen. */
    val rank: Int get() = when (this) {
        Test -> 0
        SelfLock -> 1
        Guardian -> 2
    }
}
