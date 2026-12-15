package com.ruwano.launcher.core

/**
 * The two protection modes. The stored names stay as they were:
 * - [Test]: the person tries everything; protection runs for real, and every loosening is instant.
 * - [Guardian], shown as "Supervised": another person holds the PIN; loosening needs it.
 *
 * Self-lock ("On my own", a mode where loosening waited) was removed (owner, 2026-12-16): Android's own Settings
 * could switch it off at once, so it promised more than it held. A phone saved in it reads back as [Test]
 * ([LockStateCodec]).
 */
enum class Mode {
    Guardian,
    Test,
    ;

    /** How strict the mode is; a higher rank is harder to loosen. */
    val rank: Int get() = when (this) {
        Test -> 0
        Guardian -> 2
    }
}
