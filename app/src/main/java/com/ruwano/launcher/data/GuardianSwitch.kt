package com.ruwano.launcher.data

import android.content.Context
import com.ruwano.launcher.core.GuardianSwitchWait

/** Stores the wait before Self-lock can switch to Guardian ([GuardianSwitchWait]), in guarded time. */
object GuardianSwitch {
    private const val FILE = "ruwano_guardian_switch"
    private const val KEY_AT = "ready_at"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** When the switch may be made, or null when none was asked for. */
    fun readyAt(c: Context): Long? = prefs(c).getLong(KEY_AT, 0L).takeIf { it > 0L && !GuardianSwitchWait.lapsed(it, WaitClock.now(c)) }

    fun request(c: Context, delayMs: Long) {
        val at = GuardianSwitchWait.start(readyAt(c), WaitClock.now(c), delayMs)
        prefs(c).edit().putLong(KEY_AT, at).apply()
    }

    fun ready(c: Context): Boolean = GuardianSwitchWait.ready(readyAt(c), WaitClock.now(c))

    fun clear(c: Context) {
        prefs(c).edit().remove(KEY_AT).apply()
    }
}
