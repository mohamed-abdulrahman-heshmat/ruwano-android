package com.ruwano.launcher.data

import android.os.SystemClock

/**
 * Set whenever Ruwano opens one of Android's settings screens itself (a permission step, the home-app picker, the app
 * page): for a few minutes, Android's Settings app is not covered by its own hide, pause, limit or approval rule, so the
 * step the person is taking is not covered. The Settings guard's list of screens that can switch protection off is a
 * separate rule and is not touched by this.
 */
object SystemScreenPass {
    private const val WINDOW_MS = 120_000L

    @Volatile private var until = 0L

    /** True while a Protection screen is open after the PIN (or first-run setup). Set by ProtectionViewModel. */
    @Volatile var protectionOpen = false

    /**
     * True only while the Ready page right after setup is on screen. Its steps are the guardian's own first run; once
     * the page is left (Continue, Home, Back) they need Protection and the PIN like everything else.
     */
    @Volatile var readyOpen = false

    fun grant() {
        until = SystemClock.elapsedRealtime() + WINDOW_MS
    }

    fun active(): Boolean = SystemClock.elapsedRealtime() < until
}
