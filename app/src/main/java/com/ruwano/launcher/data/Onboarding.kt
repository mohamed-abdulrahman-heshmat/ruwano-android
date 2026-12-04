package com.ruwano.launcher.data

import android.content.Context

/** Remembers whether the Ready screen and the tutorial have been shown on this phone. */
object Onboarding {
    private const val FILE = "ruwano_onboarding"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun readyDone(c: Context) = prefs(c).getBoolean("ready", false)

    fun tutorialDone(c: Context) = prefs(c).getBoolean("tutorial", false)

    fun setReadyDone(c: Context) = prefs(c).edit().putBoolean("ready", true).apply()

    /** The Ready screen shows again (a switch into Guardian mode without uninstall protection). */
    fun setReadyAgain(c: Context) = prefs(c).edit().putBoolean("ready", false).apply()

    fun setTutorialDone(c: Context) = prefs(c).edit().putBoolean("tutorial", true).apply()

    /** Protection was removed: the next setup shows both again. */
    fun reset(c: Context) = prefs(c).edit().clear().apply()
}
