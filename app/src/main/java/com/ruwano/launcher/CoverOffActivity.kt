package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.ruwano.launcher.core.CoverOffRoute
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.data.LockEngineProvider
import com.ruwano.launcher.data.WaitClock
import com.ruwano.launcher.data.screen.CoverSettingsStore
import com.ruwano.launcher.data.screen.ScreenCoverService
import com.ruwano.launcher.ui.durationText

/**
 * Turns the screen cover off from outside Ruwano's settings: a long press on the cover button, the Quick Settings
 * tile, the notice's action. Each asks the same price as the switch ([CoverOffRoute]): off now in the trial, the
 * Self-lock wait, the Protection page and its PIN in Guardian mode. An activity, not a receiver, so that Guardian
 * mode can open the Protection page (Android 12 and later refuse an activity started from a notice's receiver).
 *
 * Invisible, and done in onCreate: it finishes before it is resumed, so it never counts as one of Ruwano's screens
 * ([com.ruwano.launcher.data.screen.OwnScreens]) and the app below stays as it was. Not exported.
 */
class CoverOffActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) =
        super.attachBaseContext(com.ruwano.launcher.data.LatinDigitsContext.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = CoverOffRoute.of(ScreenCoverService.running.value, LockEngineProvider.get(this).mode)
        val said = when (route) {
            CoverOffRoute.AlreadyOff -> getString(R.string.cover_off_already)
            CoverOffRoute.Now -> {
                CoverSettingsStore.requestOff(this)
                getString(R.string.cover_off_now)
            }
            CoverOffRoute.Wait -> {
                val at = CoverSettingsStore.requestOff(this)
                if (at == null) {
                    getString(R.string.cover_off_now)
                } else if (at <= WaitClock.now(this)) {
                    // The wait is already over and only needs the yes, which is given on the Protection page.
                    runCatching { startActivity(MainActivity.protectionIntent(this)) }
                    getString(R.string.confirm_ready_body)
                } else {
                    val left = DurationParts.waitLeft(at - WaitClock.now(this))
                    getString(R.string.cover_off_waits, durationText(resources, left))
                }
            }
            CoverOffRoute.Guardian -> {
                runCatching { startActivity(MainActivity.protectionIntent(this)) }
                getString(R.string.cover_off_guardian)
            }
        }
        Toast.makeText(applicationContext, said, Toast.LENGTH_LONG).show()
        finish()
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, CoverOffActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
