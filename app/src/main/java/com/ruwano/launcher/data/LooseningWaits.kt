package com.ruwano.launcher.data

import android.content.Context
import com.ruwano.launcher.core.Mode

/**
 * Self-lock's waits before loosening: the website filter off, the app watcher off, an entry off the person's
 * list. Guardian mode has none, because the guardian loosens at once behind the PIN. A wait started in
 * Self-lock kept running after a switch to Guardian, where those pages show no countdown, so it could turn
 * the protection off a day later with nobody seeing it coming. Switching to Guardian drops them, and so does
 * every start of the app and every settling of a wait while in Guardian mode.
 */
object LooseningWaits {
    /** Drops every wait when the phone is in Guardian mode. Returns true when it is. */
    fun dropInGuardian(context: Context): Boolean {
        if (LockEngineProvider.get(context).mode != Mode.Guardian) return false
        drop(context)
        return true
    }

    /** Calls off every wait; what each one would have turned off stays on. */
    fun drop(context: Context) {
        if (AppPrefsStore.prefs.value.dnsOffAtMs != null) AppPrefsStore.update { it.cancelDnsOff() }
        // A looser daily limit waiting for midnight is a Self-lock wait too. One whose midnight has come is already
        // in force and is kept; one still waiting is called off, so the current limit stays. Limits use wall time.
        if (AppPrefsStore.prefs.value.pendingLimit.isNotEmpty()) {
            AppPrefsStore.update { it.settleLimits(System.currentTimeMillis()).copy(pendingLimit = emptyMap()) }
        }
        if (StrongLayer.watcherOffAt(context) != null) StrongLayer.cancelWatcherOff(context)
        CustomBlocksStore.init(context)
        CustomBlocksStore.update { it.keepAll() }
        TestSwitch.clear(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.cancelPending(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.cancelOff(context)
        UnhideWaits.cancelAll(context)
    }
}
