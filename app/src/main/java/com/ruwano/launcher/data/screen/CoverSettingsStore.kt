package com.ruwano.launcher.data.screen

import android.content.Context
import androidx.core.content.edit
import com.ruwano.launcher.core.CoverSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keeps the cover choices on the phone. The running cover reads [settings] on every frame, so a change shows at once. */
object CoverSettingsStore {
    private const val FILE = "ruwano_cover"
    private const val KEY = "settings"
    private val _settings = MutableStateFlow(CoverSettings())

    @Volatile private var loaded = false

    val settings: StateFlow<CoverSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _settings.value = CoverSettings.decode(prefs(context).getString(KEY, null))
            loaded = true
        }
    }

    /** [settings], read from the phone first if this is the first use. */
    fun loaded(context: Context): StateFlow<CoverSettings> {
        init(context)
        return settings
    }

    @Synchronized
    fun update(context: Context, change: (CoverSettings) -> CoverSettings) {
        init(context)
        val next = change(_settings.value)
        // Nothing changed (a slider dragged over the same step): no disk write.
        val before = _settings.value
        if (next == before) return
        _settings.value = next
        prefs(context).edit {
            putString(KEY, next.encode())
            // The list it came from, while it is empty (see CoverPlaces.weighedAgainst).
            when {
                next.apps.isNotEmpty() -> remove(EARLIER)
                before.apps.isNotEmpty() -> putString(EARLIER, before.apps.joinToString("|"))
            }
        }
        // The cover-on button belongs to a chosen app with reminders on: a change can take that away.
        if (!next.remind || next.apps != before.apps) CoverBubble.hide()
    }

    private const val EARLIER = "earlier_apps"

    private fun earlier(context: Context): Set<String> =
        prefs(context).getString(EARLIER, null)?.split('|')?.filterTo(HashSet()) { it.isNotBlank() }.orEmpty()

    private const val PENDING = "pending"
    private const val PENDING_AT = "pending_at"
    private const val OFF_AT = "off_at"

    /**
     * C-02, X-01: a change that covers less waits in Delay lock, like every other loosening. Stricter changes and
     * looks apply at once. A new choice while one waits builds on the waiting one, and one that no longer covers
     * less than now applies at once and ends the wait. In Supervised mode these choices sit behind the PIN already.
     * Returns the time the change takes effect, or null when it took effect now.
     */
    @Synchronized
    fun request(context: Context, change: (CoverSettings) -> CoverSettings): Long? {
        init(context)
        val p = prefs(context)
        val now = _settings.value
        val waiting = p.getString(PENDING, null)?.let { CoverSettings.decode(it) }
        val mode = com.ruwano.launcher.data.LockEngineProvider.get(context).mode
        val wait = com.ruwano.launcher.core.FrictionPolicy.waitMs(com.ruwano.launcher.core.Change.Loosen, mode)
        // A stricter choice (or any choice, when loosening costs nothing) applies now, even while another one waits;
        // the waiting one gets the same choice, and ends when it no longer covers less than now.
        val direct = change(now)
        if (!com.ruwano.launcher.core.CoverPlaces.weighedAgainst(now, earlier(context)).loosenedBy(direct) || wait == 0L) {
            update(context) { direct }
            val rest = waiting?.let(change)
            if (rest == null || wait == 0L || !direct.loosenedBy(rest)) {
                p.edit { remove(PENDING).remove(PENDING_AT) }
                return null
            }
            p.edit { putString(PENDING, rest.encode()) }
            return pendingAt(context)
        }
        // A choice that covers less waits. A second one joins the first and keeps its time only if it loosens
        // nothing more; one that covers less again starts a full wait, so a change asked a minute before the
        // first applies never skips the wait (code review).
        val next = change(waiting ?: now)
        val kept = p.getLong(PENDING_AT, 0L).takeIf { it > 0 && (waiting == null || !waiting.loosenedBy(next)) }
        val at = kept ?: (com.ruwano.launcher.data.WaitClock.now(context) + wait)
        p.edit { putString(PENDING, next.encode()).putLong(PENDING_AT, at) }
        return at
    }

    /** The choices as they will be once a waiting change applies: the waiting ones, else the current ones. */
    fun upcoming(context: Context): CoverSettings {
        init(context)
        return prefs(context).getString(PENDING, null)?.let { CoverSettings.decode(it) } ?: _settings.value
    }

    /** When the waiting change takes effect, or null with none waiting. */
    fun pendingAt(context: Context): Long? = prefs(context).getLong(PENDING_AT, 0L).takeIf { it > 0 }

    fun cancelPending(context: Context) = prefs(context).edit { remove(PENDING).remove(PENDING_AT) }

    /**
     * Turning the cover off. Instant in Test mode; Delay lock keeps it running for the wait. Android ends screen
     * capture on restart anyway, so this guards the moment, not the phone. Returns the time it goes off, or null.
     */
    @Synchronized
    fun requestOff(context: Context): Long? {
        val mode = com.ruwano.launcher.data.LockEngineProvider.get(context).mode
        val wait = com.ruwano.launcher.core.FrictionPolicy.waitMs(com.ruwano.launcher.core.Change.Loosen, mode)
        if (wait == 0L) {
            ScreenCoverService.stop(context)
            return null
        }
        val p = prefs(context)
        // A wait whose confirm window was missed is over for good: a new ask starts a new wait. Reused, it said "goes off
        // in 1 minute" and the next settle called it off (code review, 2026-12-15).
        offAt(context)?.let {
            if (com.ruwano.launcher.data.LooseningConfirm.state(context, it) == com.ruwano.launcher.data.LooseningConfirm.State.Missed) {
                cancelOff(context)
            }
        }
        val at = p.getLong(OFF_AT, 0L).takeIf { it > 0 } ?: (com.ruwano.launcher.data.WaitClock.now(context) + wait)
        p.edit { putLong(OFF_AT, at) }
        return at
    }

    fun offAt(context: Context): Long? = prefs(context).getLong(OFF_AT, 0L).takeIf { it > 0 }

    fun cancelOff(context: Context) = prefs(context).edit { remove(OFF_AT) }

    /** Carries out waits that are over. Called while Ruwano's screens are open, like the filter's wait. */
    @Synchronized
    fun settle(context: Context) {
        init(context)
        val p = prefs(context)
        val pending = pendingAt(context)?.let { com.ruwano.launcher.data.LooseningConfirm.state(context, it) }
        val off = offAt(context)?.let { com.ruwano.launcher.data.LooseningConfirm.state(context, it) }
        // Not confirmed in time: the cover keeps its settings and stays on.
        if (pending == com.ruwano.launcher.data.LooseningConfirm.State.Missed) cancelPending(context)
        if (off == com.ruwano.launcher.data.LooseningConfirm.State.Missed) cancelOff(context)
        val applyPending = pending == com.ruwano.launcher.data.LooseningConfirm.State.Confirmed
        val applyOff = off == com.ruwano.launcher.data.LooseningConfirm.State.Confirmed
        if (!applyPending && !applyOff) return
        // A Self-lock wait left over in Guardian mode is called off, never carried out.
        if (com.ruwano.launcher.data.LooseningWaits.dropInGuardian(context)) return
        if (applyPending) {
            val next = CoverSettings.decode(p.getString(PENDING, null))
            cancelPending(context)
            update(context) { next }
        }
        if (applyOff) {
            cancelOff(context)
            ScreenCoverService.stop(context)
        }
    }

    /**
     * Drops chosen apps that are no longer on the phone ([CoverPlaces.installedOnly]); called when an app is
     * removed and when the cover starts. With none left, the cover works in every app.
     */
    @Synchronized
    fun forgetRemoved(context: Context) {
        init(context)
        val pm = context.packageManager
        val now = _settings.value
        // A disabled app (a phone's own browser turned off) is still installed: it stays chosen, with no wait skipped.
        val flags = android.content.pm.PackageManager.MATCH_DISABLED_COMPONENTS or android.content.pm.PackageManager.MATCH_UNINSTALLED_PACKAGES
        val kept = com.ruwano.launcher.core.CoverPlaces.installedOnly(now) { pkg ->
            runCatching { pm.getPackageInfo(pkg, flags) }.getOrNull()?.applicationInfo?.let {
                it.flags and android.content.pm.ApplicationInfo.FLAG_INSTALLED != 0
            } == true
        }
        if (kept !== now) update(context) { it.copy(apps = it.apps.intersect(kept.apps)) }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
