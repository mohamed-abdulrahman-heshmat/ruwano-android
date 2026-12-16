package com.ruwano.launcher.data

import android.content.Context

/**
 * Protection was turned off on purpose (owner's UX review, 2026-12-16). Ruwano stays the Home app, with no mode and
 * nothing closed, instead of going back to first-run setup as if it had just been installed. The Protection page
 * then says that protection is off and offers to turn it on again. Kept apart from [Onboarding], which turning
 * protection off resets.
 */
object ProtectionOff {
    private const val FILE = "protection_off"
    private const val KEY = "off"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun on(c: Context): Boolean = prefs(c).getBoolean(KEY, false)

    fun set(c: Context, off: Boolean) {
        prefs(c).edit().putBoolean(KEY, off).commit()
    }
}
