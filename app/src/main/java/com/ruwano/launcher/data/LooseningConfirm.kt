package com.ruwano.launcher.data

import android.content.Context
import androidx.core.content.edit
import com.ruwano.launcher.data.screen.CoverSettingsStore

/**
 * Self-lock: a loosening that waited is not carried out by itself. When its wait ends the person must say yes
 * once more, calmly, within [WINDOW_MS]; with no answer it is called off and protection stays as it was. The
 * answer is kept as one time on the guarded clock ([WaitClock]): a yes counts for every wait that ended before it.
 */
object LooseningConfirm {
    /** How long after the wait ends the person can still confirm. */
    const val WINDOW_MS = 60L * 60 * 1000

    enum class State { Waiting, NeedsConfirm, Confirmed, Missed }

    private const val FILE = "ruwano_loosen_confirm"
    private const val KEY = "confirmed_at"
    private const val NOTIFIED = "notified_due"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun state(c: Context, dueAtMs: Long): State {
        val now = WaitClock.now(c)
        if (now < dueAtMs) return State.Waiting
        if (prefs(c).getLong(KEY, 0L) >= dueAtMs) return State.Confirmed
        return if (now > dueAtMs + WINDOW_MS) State.Missed else State.NeedsConfirm
    }

    /** The person said yes: every wait that has ended can now be carried out. */
    fun confirm(c: Context) {
        prefs(c).edit { putLong(KEY, WaitClock.now(c)) }
        clearConfirmReadyNotice(c)
    }

    /**
     * Posts the "your wait is over" notice once per ended wait, and removes it when nothing waits for a yes any more
     * (confirmed, kept, or missed). Called by the periodic check, so it can be up to about 15 minutes late.
     */
    fun refreshNotice(c: Context) {
        val ready = dues(c).filter { state(c, it) == State.NeedsConfirm }
        if (ready.isEmpty()) return clearConfirmReadyNotice(c)
        val newest = ready.max()
        if (prefs(c).getLong(NOTIFIED, 0L) >= newest) return
        prefs(c).edit { putLong(NOTIFIED, newest) }
        showConfirmReadyNotice(c)
    }

    /** The end times of every loosening that waits. */
    fun dues(c: Context): List<Long> = buildList {
        val p = AppPrefsStore.prefs.value
        if (p.dnsEnabled) p.dnsOffAtMs?.let { add(it) }
        p.closeSharingOffAtMs?.let { add(it) }
        p.closeAiOffAtMs?.let { add(it) }
        StrongLayer.watcherOffAt(c)?.let { add(it) }
        CoverSettingsStore.pendingAt(c)?.let { add(it) }
        CoverSettingsStore.offAt(c)?.let { add(it) }
        addAll(UnhideWaits.dueTimes(c))
    }

    /** Some wait has ended and is waiting for the person's yes. */
    fun awaiting(c: Context): Boolean = dues(c).any { state(c, it) == State.NeedsConfirm }

    /** Carries out what was confirmed and calls off what was missed, in every kind of wait. */
    fun settleAll(c: Context) {
        com.ruwano.launcher.ui.settleDnsOff(c)
        CoverSettingsStore.settle(c)
        UnhideWaits.settle(c)
        CloseWaits.settle(c)
        StrongLayer.settleWatcherOff(c)
    }
}
