package com.ruwano.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.ruwano.launcher.data.screen.CoverSettingsStore
import com.ruwano.launcher.data.screen.ScreenCoverService
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.blackSystemBars
import com.ruwano.launcher.ui.launcher.DisclosureDialog

/**
 * Turns the screen cover back on from its "off" notices, without the PIN (owner's phone test, 2026-12-08). Android
 * forgets the screen-sharing permission at every restart of the phone, and in Guardian mode the cover's switch is on
 * the PIN-protected Protection page, so the child had to ask the guardian after every restart. Turning the cover on
 * only adds protection: it starts with the choices already saved (which apps, what to cover), and nothing here can
 * change them or turn anything off.
 *
 * Shows the same notice as the switch (Play: prominent disclosure before capture), then Android's own prompt. Without
 * "Display over other apps" the cover cannot draw, and only the guardian can grant it: Ruwano opens as before.
 * Not exported: only Ruwano's notices open it.
 */
class CoverResumeActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) =
        super.attachBaseContext(com.ruwano.launcher.data.LatinDigitsContext.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ScreenCoverService.running.value) return finish()
        if (!android.provider.Settings.canDrawOverlays(this)) {
            // Said, not only Home: the tap seemed to do nothing.
            // In Guardian mode only the guardian can open the Protection page, so the person is told whom to ask.
            val guardian = com.ruwano.launcher.data.LockEngineProvider.get(this).mode == com.ruwano.launcher.core.Mode.Guardian
            val said = if (guardian) R.string.cover_resume_needs_overlay_guardian else R.string.cover_resume_needs_overlay
            android.widget.Toast.makeText(this, said, android.widget.Toast.LENGTH_LONG).show()
            runCatching { startActivity(MainActivity.homeIntent(this)) }
            return finish()
        }
        blackSystemBars()
        setContent {
            RuwanoTheme {
                var asked by rememberSaveable { mutableStateOf(false) }
                val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
                    val data = r.data
                    if (r.resultCode == Activity.RESULT_OK && data != null) {
                        // Same as the switch: turning it on calls off an "off" wait left from an earlier run.
                        CoverSettingsStore.cancelOff(this)
                        ScreenCoverService.start(this, r.resultCode, data)
                    }
                    finish()
                }
                Box(Modifier.fillMaxSize().background(RuwanoBlack)) {
                    if (!asked) {
                        DisclosureDialog(
                            title = stringResource(R.string.cover_disclosure_title),
                            body = com.ruwano.launcher.ui.launcher.coverDisclosureBody(),
                            continueLabel = stringResource(R.string.cover_disclosure_continue),
                            onContinue = {
                                asked = true
                                if (runCatching { consent.launch(captureIntent()) }.isFailure) finish()
                            },
                            onDismiss = ::finish,
                        )
                    }
                }
            }
        }
    }

    /** Android's screen-sharing prompt, for the whole screen (the cover chooses the apps itself). */
    private fun captureIntent(): Intent {
        val mpm = getSystemService(android.media.projection.MediaProjectionManager::class.java)
        return if (android.os.Build.VERSION.SDK_INT >= 34) {
            mpm.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mpm.createScreenCaptureIntent()
        }
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, CoverResumeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}
