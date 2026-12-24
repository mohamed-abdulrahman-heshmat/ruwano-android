package com.ruwano.launcher.data

import android.os.SystemClock
import com.ruwano.launcher.core.GuardPass

/**
 * Set whenever Ruwano opens one of Android's settings screens itself (a permission step, the home-app picker, the app
 * page): until the person is back, at most [GuardPass.STEP_MS], Android's Settings app is not covered by its own hide,
 * pause, limit or approval rule, so the step the person is taking is not covered. The Settings guard's list of screens that can switch protection off is a
 * separate rule and is not touched by this.
 */
object SystemScreenPass {
    /** When the pass ends (monotonic clock); 0 when there is none. */
    @Volatile var until = 0L
        private set

    /** True while a Protection screen is open after the PIN (or first-run setup). Set by ProtectionViewModel. */
    @Volatile var protectionOpen = false

    /**
     * True only while the Ready page right after setup is on screen. Its steps are the guardian's own first run; once
     * the page is left (Continue, Home, Back) they need Protection and the PIN like everything else.
     */
    @Volatile var readyOpen = false

    /** True while an app's guardian options are open after the PIN: its Android app page may open (Guardian). */
    @Volatile var appOptionsOpen = false

    /** Android's settings were seen in front since the last [grant]. */
    @Volatile private var settingsSeen = false

    fun grant() {
        settingsSeen = false
        until = SystemClock.elapsedRealtime() + GuardPass.STEP_MS
    }

    /**
     * What is in front now. Back in Ruwano after the step (Home included) the pass ends: from Home the hidden or used-up
     * Settings app could otherwise be opened again, every screen of it, for the rest of the window. The next step Ruwano
     * opens grants a new one.
     */
    fun inFront(settings: Boolean, own: Boolean) {
        if (!active()) return
        if (settings) {
            settingsSeen = true
        } else if (own && settingsSeen) {
            until = 0L
        }
    }

    /** The pass ends now: the PIN-checked screens that gave it were left. */
    fun end() {
        until = 0L
    }

    fun active(): Boolean = SystemClock.elapsedRealtime() < until
}
