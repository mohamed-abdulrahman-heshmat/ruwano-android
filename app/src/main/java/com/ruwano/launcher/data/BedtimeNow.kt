package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import com.ruwano.launcher.core.Bedtime
import com.ruwano.launcher.core.BedtimeRules
import com.ruwano.launcher.core.Change
import com.ruwano.launcher.core.FrictionPolicy
import java.time.ZoneId

/**
 * Bedtime on this phone. The night's hours are read on [CalendarTime], the phone's date without the jumps made in
 * Android's settings: moving the clock ahead to the morning, or back to the evening, does not end bedtime.
 */
object BedtimeNow {
    private const val CALL_PASS_MS = 120_000L

    @Volatile private var callPassUntil = 0L

    /**
     * The trusted person's Call was tapped: for two minutes the phone app may open, with that number in it. A call
     * itself passes on its own once it rings or connects.
     */
    fun grantCall() {
        callPassUntil = SystemClock.elapsedRealtime() + CALL_PASS_MS
    }

    fun callPassed(): Boolean = SystemClock.elapsedRealtime() < callPassUntil

    fun active(context: Context): Boolean =
        AppPrefsStore.prefs.value.bedtimeActive(CalendarTime.now(context), ZoneId.systemDefault())

    /** When the bedtime running now ends, on the guarded clock ([WaitClock]) that the pause pages count down on. */
    fun endsAtWait(context: Context): Long? {
        val cal = CalendarTime.now(context)
        val end = BedtimeRules.endsAt(AppPrefsStore.prefs.value.bedtime, cal, ZoneId.systemDefault()) ?: return null
        return WaitClock.now(context) + (end - cal)
    }

    /**
     * A change from Protection. Covering more of the night is at once; covering less follows the role's rule like every
     * other loosening ([FrictionPolicy]): Self-lock waits, the trial is at once, and in Guardian mode the page is
     * already behind the guardian's PIN.
     */
    fun request(context: Context, next: Bedtime) {
        val mode = LockEngineProvider.get(context).mode
        val wait = FrictionPolicy.waitMs(Change.Loosen, mode)
        val at = WaitClock.now(context) + wait
        AppPrefsStore.update { it.setBedtime(next, immediate = wait == 0L, effectiveAtMs = at) }
    }

    /** Carries out a wait that is over and confirmed, or drops one that was missed ([LooseningConfirm]). */
    fun settle(context: Context) {
        val at = AppPrefsStore.prefs.value.bedtimePendingAtMs ?: return
        val state = LooseningConfirm.state(context, at)
        if (state != LooseningConfirm.State.Confirmed && state != LooseningConfirm.State.Missed) return
        // A Self-lock wait left over in Guardian mode is called off, never carried out.
        if (LooseningWaits.dropInGuardian(context)) return
        AppPrefsStore.update { it.resolveBedtimePending(state == LooseningConfirm.State.Confirmed, state == LooseningConfirm.State.Missed) }
    }
}
