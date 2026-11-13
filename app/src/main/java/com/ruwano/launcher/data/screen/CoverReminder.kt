package com.ruwano.launcher.data.screen

import android.content.Context
import com.ruwano.launcher.data.showCoverOffNotice

/**
 * The screen cover cannot come back by itself: Android asks the person before every start of screen sharing.
 * So when the cover ended without the person switching it off (Android ended the app's process to free
 * memory, the phone restarted, or Android stopped the sharing), a notice says that it is off.
 */
object CoverReminder {
    private const val FILE = "ruwano_cover"
    private const val KEY = "was_running"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun started(context: Context) {
        prefs(context).edit().putBoolean(KEY, true).apply()
    }

    /** The cover ended in the normal way. [byAndroid]: not from Ruwano's own switch. */
    fun stopped(context: Context, byAndroid: Boolean) {
        prefs(context).edit().putBoolean(KEY, false).apply()
        if (byAndroid) showCoverOffNotice(context.applicationContext)
    }

    /** At the start of the app's process: a cover that was on when the process ended is gone now. */
    fun check(context: Context) {
        val sp = prefs(context)
        if (!sp.getBoolean(KEY, false) || ScreenCoverService.running.value) return
        sp.edit().putBoolean(KEY, false).apply()
        showCoverOffNotice(context.applicationContext)
    }
}
