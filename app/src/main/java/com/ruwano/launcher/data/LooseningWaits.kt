package com.ruwano.launcher.data

import android.content.Context

/**
 * The waits before loosening that the old Self-lock mode started: the website filter off, the app watcher off, an
 * entry off the person's list. Self-lock was removed (owner, 2026-12-16), and no mode starts these waits now; a
 * wait left from it would turn protection off later with nobody seeing it coming. Every start of the app and
 * every settling of a wait drops them, in both modes.
 */
object LooseningWaits {
    /** Drops every wait once setup is done (either mode). Returns true when it did. */
    fun dropLeftovers(context: Context): Boolean {
        if (LockEngineProvider.get(context).mode == null) return false
        drop(context)
        return true
    }

    /** Calls off every wait; what each one would have turned off stays on. */
    fun drop(context: Context) {
        if (AppPrefsStore.prefs.value.dnsOffAtMs != null) AppPrefsStore.update { it.cancelDnsOff() }
        // A looser daily limit waiting for midnight is a Self-lock wait too. One whose midnight has come is already
        // in force and is kept; one still waiting is called off, so the current limit stays. Limits use the guarded clock.
        if (AppPrefsStore.prefs.value.pendingLimit.isNotEmpty()) {
            AppPrefsStore.update { it.settleLimits(WaitClock.now(context)).copy(pendingLimit = emptyMap()) }
        }
        AppPrefsStore.update { it.cancelCloseOffs().cancelBedtimePending() }
        if (StrongLayer.watcherOffAt(context) != null) StrongLayer.cancelWatcherOff(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.cancelPending(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.cancelOff(context)
        UnhideWaits.cancelAll(context)
    }
}
