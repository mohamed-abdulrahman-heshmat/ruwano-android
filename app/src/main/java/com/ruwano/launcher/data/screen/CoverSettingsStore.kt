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

    private const val CLEAR_AGREED = "clear_agreed"
    private val _clearAgreed = MutableStateFlow(false)

    /**
     * The person read that the cover helper sees the app under the covers (Android 14 and later, [ClearView]) and went
     * on. Someone who turned the helper on when it only heard scrolls has not: it takes no picture until they agree.
     */
    val clearAgreed: StateFlow<Boolean> = _clearAgreed.asStateFlow()

    fun agreeClear(context: Context) {
        init(context)
        _clearAgreed.value = true
        prefs(context).edit { putBoolean(CLEAR_AGREED, true) }
    }

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _settings.value = CoverSettings.decode(prefs(context).getString(KEY, null))
            _clearAgreed.value = prefs(context).getBoolean(CLEAR_AGREED, false)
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
            // Only the old Self-lock wait read the list a change came from; it is no longer kept.
            remove(EARLIER)
        }
        // The cover-on button belongs to a chosen app with reminders on: a change can take that away.
        if (!next.remind || next.apps != before.apps) CoverBubble.hide()
    }

    private const val EARLIER = "earlier_apps"

    private const val PENDING = "pending"
    private const val PENDING_AT = "pending_at"
    private const val OFF_AT = "off_at"

    /**
     * C-02, X-01: a change applies at once. In Supervised mode these choices sit behind the PIN already.
     * Returns null (the change took effect now); a wait left from the old Self-lock mode is dropped.
     */
    @Synchronized
    fun request(context: Context, change: (CoverSettings) -> CoverSettings): Long? {
        init(context)
        val p = prefs(context)
        // Every choice applies now: no mode waits before loosening any more (Self-lock was removed, 2026-12-16).
        update(context) { change(_settings.value) }
        p.edit { remove(PENDING).remove(PENDING_AT) }
        return null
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
     * Turning the cover off: now. In Guardian mode the switch is behind the PIN already. Returns null (no wait any more).
     */
    @Synchronized
    fun requestOff(context: Context): Long? {
        ScreenCoverService.stop(context)
        return null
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
        if (com.ruwano.launcher.data.LooseningWaits.dropLeftovers(context)) return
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
