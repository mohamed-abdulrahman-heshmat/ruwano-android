package com.ruwano.launcher.data

import android.content.Context
import com.ruwano.launcher.core.Change
import com.ruwano.launcher.core.FrictionPolicy

/**
 * Turning off "Apps where adult content is shared" or "Sexual AI sites" is a loosening, so it follows the role's
 * rule like every other one ([FrictionPolicy]): Self-lock waits, the trial is at once, and in Guardian mode the
 * page is behind the guardian's PIN. The wait runs on the guarded clock ([WaitClock]).
 */
object CloseWaits {
    enum class Which { Sharing, Ai }

    fun requestOff(context: Context, which: Which) {
        val mode = LockEngineProvider.get(context).mode
        val wait = FrictionPolicy.waitMs(Change.Loosen, mode)
        if (wait == 0L) {
            AppPrefsStore.update { if (which == Which.Sharing) it.setCloseSharing(false) else it.setCloseAi(false) }
            return
        }
        val at = WaitClock.now(context) + wait
        AppPrefsStore.update { if (which == Which.Sharing) it.requestCloseSharingOff(at) else it.requestCloseAiOff(at) }
    }

    /** Carries out a wait that is over. Called while Ruwano's screens are open, like the filter's wait. */
    fun settle(context: Context) {
        val p = AppPrefsStore.prefs.value
        val share = p.closeSharingOffAtMs?.let { LooseningConfirm.state(context, it) }
        val ai = p.closeAiOffAtMs?.let { LooseningConfirm.state(context, it) }
        if (share == null && ai == null) return
        val confirmed = LooseningConfirm.State.Confirmed
        val missed = LooseningConfirm.State.Missed
        if (share != confirmed && ai != confirmed && share != missed && ai != missed) return
        // A Self-lock wait left over in Guardian mode is called off, never carried out.
        if (LooseningWaits.dropInGuardian(context)) return
        AppPrefsStore.update { it.resolveCloseOffs(share == confirmed, share == missed, ai == confirmed, ai == missed) }
    }
}
