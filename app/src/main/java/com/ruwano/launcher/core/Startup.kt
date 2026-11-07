package com.ruwano.launcher.core

/** Where the app starts: the first-run setup, or a phone that already has a mode. */
enum class Startup {
    FirstRun,
    SetUp,
    ;

    companion object {
        /** A non-null mode means setup is done; there is no separate flag. */
        fun from(state: LockState): Startup = if (state.mode == null) FirstRun else SetUp
    }
}
