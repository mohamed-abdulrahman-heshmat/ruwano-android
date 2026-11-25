package com.ruwano.launcher.data

import android.content.Context
import com.ruwano.launcher.core.FrictionPolicy
import com.ruwano.launcher.core.GuardianSwitchWait

/**
 * MD-03: Delay lock back to Test mode is looser, so it waits ([FrictionPolicy.TO_TEST_WAIT_MS]) in guarded time.
 * Nothing changes while it runs, and it can be called off at once.
 */
object TestSwitch {
    private const val FILE = "ruwano_test_switch"
    private const val KEY_AT = "ready_at"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun readyAt(c: Context): Long? = prefs(c).getLong(KEY_AT, 0L).takeIf { it > 0L && !GuardianSwitchWait.lapsed(it, WaitClock.now(c)) }

    fun request(c: Context) {
        val at = GuardianSwitchWait.start(readyAt(c), WaitClock.now(c), FrictionPolicy.TO_TEST_WAIT_MS)
        prefs(c).edit().putLong(KEY_AT, at).apply()
    }

    fun ready(c: Context): Boolean = GuardianSwitchWait.ready(readyAt(c), WaitClock.now(c))

    fun clear(c: Context) {
        prefs(c).edit().remove(KEY_AT).apply()
    }
}
