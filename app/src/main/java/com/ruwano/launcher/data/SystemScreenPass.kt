package com.ruwano.launcher.data

import android.os.SystemClock
import com.ruwano.launcher.core.GuardPass

/**
 * Set whenever Ruwano opens one of Android's settings screens itself (a permission step, the home-app picker, the app
 * page): until the person is back, at most [GuardPass.STEP_MS], Android's Settings app is not covered by its own hide,
 * pause, limit or approval rule, so the step the person is taking is not covered. The Settings guard's list of screens
 * that can switch protection off is a separate rule ([GuardPass]); both end together when the step is over.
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
        closedAt = 0L
        until = SystemClock.elapsedRealtime() + GuardPass.STEP_MS
    }

    /** When a step was over while Ruwano was not visible (monotonic clock); 0 before any. Protection closes on the return. */
    @Volatile var closedAt = 0L
        private set

    @Volatile private var returnedAt = 0L

    @Volatile private var screenOffAt = 0L

    /** Android's settings are in front. */
    fun settingsInFront() {
        if (active()) settingsSeen = true
    }

    /**
     * Back in Ruwano after the step (Home included): from Home the hidden or used-up Settings app could otherwise be
     * opened again, every screen of it, for the rest of the window. The next step Ruwano opens grants a new one.
     */
    fun backInRuwano() {
        if (active()) returnedAt = SystemClock.elapsedRealtime()
        end()
        GuardState.pass.revokeSteps()
    }

    /**
     * Ruwano came back a moment ago. The guard and the app watcher hear of it a little later and still take the step's page
     * for the one in front: closing it then put the "not available" page over Ruwano itself.
     */
    fun justReturned(): Boolean = returnedAt != 0L && SystemClock.elapsedRealtime() - returnedAt < RETURN_MS

    /** An ordinary app came to the front after the step's page: the person went on to something else. */
    fun leftForAnotherApp() {
        if (active() && settingsSeen) close()
    }

    /** The screen went off. A short time-out in the middle of a step is not its end: see [screenOn]. */
    fun screenOff() {
        screenOffAt = SystemClock.elapsedRealtime()
    }

    /** The screen is on again: after a longer while the phone may be in other hands. */
    fun screenOn() {
        val off = screenOffAt
        screenOffAt = 0L
        if (off != 0L && SystemClock.elapsedRealtime() - off >= SCREEN_OFF_MS) close()
    }

    private fun close() {
        closedAt = SystemClock.elapsedRealtime()
        end()
        GuardState.pass.revokeSteps()
    }

    /** The pass ends now: the PIN-checked screens that gave it were left. */
    fun end() {
        until = 0L
    }

    fun active(): Boolean = SystemClock.elapsedRealtime() < until

    private const val RETURN_MS = 3_000L
    private const val SCREEN_OFF_MS = 60_000L
}
