package com.ruwano.launcher.data

import android.content.Context
import androidx.core.content.edit
import com.ruwano.launcher.core.Change
import com.ruwano.launcher.core.FrictionPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * X-01, G-02: showing a hidden app again is a loosening. Test mode shows it at once; Delay lock waits a day
 * first, on the guarded clock, and the app stays hidden until then. Cancel keeps it hidden and is always instant.
 */
object UnhideWaits {
    private const val FILE = "ruwano_unhide"
    private val _due = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** Package name to the time it shows again. */
    val due: StateFlow<Map<String, Long>> = _due.asStateFlow()

    @Volatile private var loaded = false

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    @Synchronized
    private fun load(c: Context) {
        if (loaded) return
        _due.value = prefs(c).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()
        loaded = true
    }

    /** "Show" on a hidden app: at once when the mode allows it, else the wait starts. */
    @Synchronized
    fun request(c: Context, pkg: String) {
        load(c)
        val mode = LockEngineProvider.get(c).mode
        // Guardian mode has no Hidden apps page; a page left open from before a mode change, or restored, never shows an
        // app at once there: a wait of 0 also means "needs the PIN", which this path does not ask for.
        if (FrictionPolicy.of(Change.ShowHidden, mode) == com.ruwano.launcher.core.Friction.Pin) return
        val wait = FrictionPolicy.waitMs(Change.ShowHidden, mode)
        if (wait == 0L) {
            AppPrefsStore.update { it.unhide(pkg) }
            return
        }
        if (pkg in _due.value) return
        val at = WaitClock.now(c) + wait
        prefs(c).edit { putLong(pkg, at) }
        _due.value = _due.value + (pkg to at)
    }

    @Synchronized
    fun cancel(c: Context, pkg: String) {
        load(c)
        prefs(c).edit { remove(pkg) }
        _due.value = _due.value - pkg
    }

    @Synchronized
    fun cancelAll(c: Context) {
        load(c)
        prefs(c).edit { clear() }
        _due.value = emptyMap()
    }

    /** The times the waiting apps would show again. */
    fun dueTimes(c: Context): List<Long> {
        load(c)
        return _due.value.values.toList()
    }

    /**
     * Shows the apps whose wait is over and was confirmed ([LooseningConfirm]); an app whose confirmation was missed
     * stays hidden. Called while Ruwano's screens are open, like the other waits.
     */
    @Synchronized
    fun settle(c: Context) {
        load(c)
        val states = _due.value.mapValues { (_, at) -> LooseningConfirm.state(c, at) }
        val missed = states.filterValues { it == LooseningConfirm.State.Missed }.keys
        val ready = states.filterValues { it == LooseningConfirm.State.Confirmed }.keys
        if (missed.isNotEmpty()) {
            prefs(c).edit { missed.forEach { remove(it) } }
            _due.value = _due.value - missed
        }
        if (ready.isEmpty()) return
        // A Self-lock wait left over in Guardian mode is called off, never carried out.
        if (LooseningWaits.dropInGuardian(c)) return
        AppPrefsStore.update { p -> ready.fold(p) { acc, pkg -> acc.unhide(pkg) } }
        prefs(c).edit { ready.forEach { remove(it) } }
        _due.value = _due.value - ready
    }
}
