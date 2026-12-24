package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import com.ruwano.launcher.core.Bedtime
import com.ruwano.launcher.core.BedtimeRules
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

    /** A change of the plan from Protection or the Ready page: at once. In Guardian mode both are behind the PIN. */
    fun request(next: Bedtime) = AppPrefsStore.update { it.setBedtime(next) }
}
