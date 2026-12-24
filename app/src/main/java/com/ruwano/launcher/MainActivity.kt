package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ruwano.launcher.data.LockEngineProvider
import com.ruwano.launcher.data.ProtectionStarter
import com.ruwano.launcher.ui.RootRouter
import com.ruwano.launcher.ui.blackSystemBars

class MainActivity : ComponentActivity() {
    /** Bumped each time the system delivers a Home intent to this already-running activity. */
    private var homeSignal by mutableIntStateOf(0)

    // Latin digits in every language (see LatinDigits).
    override fun attachBaseContext(newBase: Context) =
        super.attachBaseContext(com.ruwano.launcher.data.LatinDigitsContext.wrap(newBase))

    // Every screen of Android's settings that Ruwano opens passes the Settings app's own rules for a few minutes.
    override fun startActivity(intent: Intent?, options: Bundle?) {
        val given = notePassFor(intent)
        try {
            super.startActivity(intent, options)
        } catch (e: RuntimeException) {
            // The phone has no such screen, or refused it: nothing opened, so nothing passes.
            if (given) com.ruwano.launcher.data.SystemScreenPass.end()
            throw e
        }
    }

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        val given = notePassFor(intent)
        try {
            @Suppress("DEPRECATION")
            super.startActivityForResult(intent, requestCode, options)
        } catch (e: RuntimeException) {
            if (given) com.ruwano.launcher.data.SystemScreenPass.end()
            throw e
        }
    }

    /** Gives the Settings pass when [intent] is a step that gets one; true when it did. */
    private fun notePassFor(intent: Intent?): Boolean {
        val granted = passes(this, intent?.action)
        if (granted) com.ruwano.launcher.data.SystemScreenPass.grant()
        return granted
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Kept across a rotation: the launcher compares it with the last Home press it handled.
        homeSignal = savedInstanceState?.getInt(KEY_HOME_SIGNAL) ?: 0
        blackSystemBars()
        if (savedInstanceState == null) {
            fixFilterIfAsked(intent)
            supportIfAsked(intent)
            protectionIfAsked(intent)
        }
        setContent { RootRouter(homeSignal) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Keeps getIntent() current, so a later read never sees an older intent.
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) homeSignal++
        fixFilterIfAsked(intent)
        supportIfAsked(intent)
        protectionIfAsked(intent)
    }

    /** Opened from the "not available" page by a parent: open Protection, which asks for the PIN first in child mode. */
    private fun protectionIfAsked(intent: Intent?) {
        if (!asked(intent, EXTRA_PROTECTION)) return
        intent?.removeExtra(EXTRA_PROTECTION)
        com.ruwano.launcher.data.ProtectionRequest.asked.value = true
    }

    /** Opened from the Quick Settings tile (SU-02): show the Support page. */
    private fun supportIfAsked(intent: Intent?) {
        if (!asked(intent, EXTRA_SUPPORT)) return
        intent?.removeExtra(EXTRA_SUPPORT)
        com.ruwano.launcher.data.SupportRequest.asked.value = true
    }

    /**
     * Reads one of Ruwano's own flags. Both only open a page or turn protection on, so any sender may set them;
     * extras another app sent that cannot be read count as "not asked" instead of closing the home screen.
     */
    private fun asked(intent: Intent?, key: String): Boolean =
        runCatching { intent?.getBooleanExtra(key, false) == true }.getOrDefault(false)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_HOME_SIGNAL, homeSignal)
    }

    /** Opened from the "filter is OFF" notice. Turning the filter on adds protection, so it needs no PIN. */
    private fun fixFilterIfAsked(intent: Intent?) {
        if (!asked(intent, EXTRA_FIX_FILTER)) return
        intent?.removeExtra(EXTRA_FIX_FILTER)
        com.ruwano.launcher.data.FilterFix.ask()
    }

    override fun onStart() {
        super.onStart()
        // Off the main thread: coming back to the home screen must not wait for these checks.
        ProtectionStarter.ensureAsync(this)
    }

    override fun onStop() {
        super.onStop()
        // Off the main thread: the engine lock can be held during a PIN check.
        LockEngineProvider.checkpointAsync(this)
    }

    companion object {
        private const val EXTRA_FIX_FILTER = "com.ruwano.launcher.FIX_FILTER"
        private const val EXTRA_SUPPORT = "com.ruwano.launcher.SUPPORT"
        private const val EXTRA_PROTECTION = "com.ruwano.launcher.PROTECTION"
        private const val KEY_HOME_SIGNAL = "home_signal"

        /** True when Android's page [action], opened from Ruwano now, gets the Settings pass ([SystemScreenPass]). */
        fun passes(context: Context, action: String?): Boolean {
            if (action == null) return false
            val pass = com.ruwano.launcher.data.SystemScreenPass
            // First-run setup has no mode yet; an unreadable state counts as Guardian, like everywhere else.
            val mode = runCatching { LockEngineProvider.get(context).mode }
            val guardian = mode.isFailure || mode.getOrNull() == com.ruwano.launcher.core.Mode.Guardian
            // The Ready page right after setup is the guardian's own first run, as Protection is: its steps (Home app,
            // device admin) get the pass too, but only while it is on screen. Left by Home, it was trusted for the rest of
            // the run and after every restart, so a child got the PIN's steps without it.
            val option = pass.appOptionsOpen && com.ruwano.launcher.core.SystemPass.optionStep(action)
            // [SystemPass.grants] gives an app's own page only with trust, in every mode.
            return com.ruwano.launcher.core.SystemPass.grants(action, guardian, pass.protectionOpen || pass.readyOpen || option)
        }

        /** Ruwano, then Protection (its PIN prompt in child mode). Not a Home intent: nothing resets the page it opens. */
        fun protectionIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_PROTECTION, true)

        /** [homeIntent], then the Support page (Quick Settings tile). */
        fun supportIntent(context: Context): Intent = homeIntent(context).putExtra(EXTRA_SUPPORT, true)

        /** [homeIntent], and the launcher starts turning the website filter on (its notice first, then Android's consent). */
        fun fixFilterIntent(context: Context): Intent = homeIntent(context).putExtra(EXTRA_FIX_FILTER, true)

        /**
         * Opens Ruwano's own home page. Used instead of the system Home intent wherever another launcher
         * may have been made the default: that intent would open the other launcher.
         */
        fun homeIntent(context: Context): Intent =
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .setClass(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
