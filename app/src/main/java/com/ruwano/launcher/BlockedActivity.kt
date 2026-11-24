package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.LockEngineProvider
import com.ruwano.launcher.ui.CoverAppIcon
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoTheme
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.blackSystemBars
import com.ruwano.launcher.ui.launcher.timeLeftText

/** Why the page is shown. The page says what happened and what the person can do next. */
enum class BlockKind {
    /** Not approved (Guardian) or hidden (Self-lock). */
    App,
    Paused,

    /** Approved, but closed while the website filter is not running. */
    Gate,

    /** An Android screen that can switch protection off. */
    Settings,

    /** Installing an app from outside Play Store (Guardian). */
    Install,

    /** Another home app is in front (Guardian). */
    OtherHome,

    /** The app's daily time limit is used up; it opens again tomorrow. */
    TimeUp,

    /** An app opened a link in its own browser tab, and the person chose to close those. */
    InAppBrowser,
}

/**
 * The "not available" page (user test 2, P14). The Settings guard opens it over an app or screen that is
 * closed. It stays until the person taps the button or presses Back or Home; before, the guard only sent
 * the person Home, which showed no message at all.
 *
 * Not exported: only Ruwano can open it. The intent carries a kind, a package name and a label; no text
 * from it is shown except the app's own label.
 */
class BlockedActivity : ComponentActivity() {
    private data class Request(val kind: BlockKind, val guardian: Boolean, val pkg: String?, val label: String?, val untilMs: Long)

    private var request by mutableStateOf(Request(BlockKind.App, guardian = true, pkg = null, label = null, untilMs = 0))

    // Latin digits in every language (see LatinDigits).
    override fun attachBaseContext(newBase: android.content.Context) =
        super.attachBaseContext(com.ruwano.launcher.data.LatinDigitsContext.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        blackSystemBars()
        request = read(intent)
        setContent {
            RuwanoTheme {
                BackHandler(onBack = ::leave)
                BlockedPage(request, onLeave = ::leave)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // One surface (BL-01): the app watcher's black curtain comes down once this page is up.
        com.ruwano.launcher.data.ForegroundWatcherService.pageShown()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request = read(intent)
    }

    private fun read(intent: Intent?): Request {
        val kind = BlockKind.entries.getOrNull(intent?.getIntExtra(EXTRA_KIND, 0) ?: 0) ?: BlockKind.App
        return Request(
            kind = kind,
            guardian = intent?.getBooleanExtra(EXTRA_GUARDIAN, true) ?: true,
            pkg = intent?.getStringExtra(EXTRA_PACKAGE),
            label = intent?.getStringExtra(EXTRA_LABEL),
            untilMs = intent?.getLongExtra(EXTRA_UNTIL, 0L) ?: 0L,
        )
    }

    /** Always Ruwano's own home page, so the closed app or screen is not what comes back. */
    private fun leave() {
        startActivity(MainActivity.homeIntent(this))
        // BL-03: excludeFromRecents keeps the page out of Recents; Home is Ruwano, so the closed app does not come back.
        finish()
    }

    @Composable
    private fun BlockedPage(r: Request, onLeave: () -> Unit) {
        val label = r.label
        val title = when (r.kind) {
            BlockKind.App ->
                if (label != null) stringResource(R.string.blocked_app_title, label) else stringResource(R.string.overlay_unavailable)
            BlockKind.Paused ->
                if (label != null) stringResource(R.string.paused_title, label) else stringResource(R.string.overlay_paused)
            BlockKind.Gate ->
                if (label != null) stringResource(R.string.blocked_gate_title, label) else stringResource(R.string.overlay_unavailable)
            BlockKind.Settings -> stringResource(R.string.blocked_settings_title)
            BlockKind.Install -> stringResource(R.string.blocked_install_title)
            BlockKind.OtherHome -> stringResource(R.string.blocked_home_title)
            BlockKind.TimeUp ->
                if (label != null) stringResource(R.string.limit_title, label) else stringResource(R.string.limit_title_plain)
            BlockKind.InAppBrowser -> stringResource(R.string.blocked_tab_title)
        }
        // Urge lines and breathing are for the person in Self-lock mode, at an app or link they closed. A child at the
        // end of a game's daily time, or at an app the filter's state closed, is not having an urge (council review).
        // BL-07: the daily limit is a rule the person set for time, not an urge, so no calm lines or breathing there.
        val calm = !r.guardian && r.kind != BlockKind.Settings && r.kind != BlockKind.Install && r.kind != BlockKind.Gate &&
            r.kind != BlockKind.OtherHome && r.kind != BlockKind.TimeUp
        val body = when (r.kind) {
            // BL-05: how to show the app again depends on the mode: instant in Test, a wait in Delay lock, the PIN in Supervised.
            BlockKind.App -> when {
                r.guardian -> stringResource(R.string.blocked_app_body_guardian)
                remember { LockEngineProvider.get(this).mode } == com.ruwano.launcher.core.Mode.Test ->
                    stringResource(R.string.blocked_app_body_test)
                else -> stringResource(
                    R.string.blocked_app_body_self,
                    timeLeftText(com.ruwano.launcher.core.FrictionPolicy.LOOSEN_WAIT_MS),
                )
            }
            BlockKind.Paused -> {
                val left = r.untilMs - System.currentTimeMillis()
                if (left > 0) {
                    stringResource(if (r.guardian) R.string.paused_body_guardian else R.string.paused_body_self, timeLeftText(left))
                } else {
                    stringResource(R.string.overlay_paused)
                }
            }
            BlockKind.Gate -> stringResource(R.string.blocked_gate_body)
            // Android's settings screens are covered in Guardian mode only.
            BlockKind.Settings -> {
                // During the removal wait the guard stays on, but the person may not have the PIN ("Forgot PIN").
                val waiting = remember { LockEngineProvider.get(this).removalStatus() != RemovalStatus.NotStarted }
                stringResource(if (waiting) R.string.blocked_settings_body_waiting else R.string.blocked_settings_body_guardian)
            }
            BlockKind.Install -> stringResource(R.string.blocked_install_body)
            BlockKind.OtherHome -> stringResource(R.string.blocked_home_body)
            BlockKind.TimeUp -> stringResource(R.string.limit_body)
            BlockKind.InAppBrowser -> stringResource(R.string.blocked_tab_body)
        }
        Column(
            Modifier
                .fillMaxSize()
                .background(RuwanoBlack)
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
        ) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                r.pkg?.let { CoverAppIcon(it) }
                Text(title, style = MaterialTheme.typography.headlineLarge, color = RuwanoWhite)
                Spacer(Modifier.height(12.dp))
                Text(body, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp), color = RuwanoLightGray)
                if (calm) {
                    // A new calm line on each visit (spec: rotating supportive message).
                    val line = remember(r) { com.ruwano.launcher.ui.calmLinesFor(r.guardian).random() }
                    Spacer(Modifier.height(28.dp))
                    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
                        Text(stringResource(line), style = MaterialTheme.typography.titleMedium, color = RuwanoAccent)
                    }
                }
            }
            if (calm) {
                var breathing by remember { mutableStateOf(false) }
                if (breathing) com.ruwano.launcher.ui.BreathingDialog(onDismiss = { breathing = false })
                com.ruwano.launcher.ui.TonalButton(stringResource(R.string.breathe_open), { breathing = true })
                Spacer(Modifier.height(10.dp))
            }
            com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.overlay_home), onLeave)
        }
    }

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_GUARDIAN = "guardian"
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_UNTIL = "until"

        fun intent(context: Context, kind: BlockKind, guardian: Boolean, app: AppInfo? = null, untilMs: Long? = null): Intent =
            Intent(context, BlockedActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra(EXTRA_KIND, kind.ordinal)
                .putExtra(EXTRA_GUARDIAN, guardian)
                .putExtra(EXTRA_PACKAGE, app?.packageName)
                .putExtra(EXTRA_LABEL, app?.label)
                .putExtra(EXTRA_UNTIL, untilMs ?: 0L)
    }
}
