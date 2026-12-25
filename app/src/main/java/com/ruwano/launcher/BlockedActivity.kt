package com.ruwano.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.PendingScreen
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.LockEngineProvider
import com.ruwano.launcher.data.WaitClock
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace24
import com.ruwano.launcher.ui.RuwanoTheme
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

    /** An app where adult content is shared (Telegram, Discord, ...), closed by the "Also close" switch. */
    Closed,

    /** A web page opened inside an app whose links are closed, and going back did not close it. */
    InAppLink,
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
    private data class Request(
        val kind: BlockKind,
        val guardian: Boolean,
        val pkg: String?,
        val label: String?,
        val untilMs: Long,
        val screen: PendingScreen = PendingScreen.None,
    )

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
            screen = PendingScreen.entries.getOrNull(intent?.getIntExtra(EXTRA_SCREEN, 0) ?: 0) ?: PendingScreen.None,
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
            BlockKind.Closed ->
                if (label != null) stringResource(R.string.blocked_closed_title, label) else stringResource(R.string.overlay_unavailable)
            BlockKind.InAppLink ->
                if (label != null) stringResource(R.string.links_closed_toast, label) else stringResource(R.string.overlay_unavailable)
        }
        // Urge lines and breathing are for the person in Self-lock mode, at an app or link they closed. A child at the
        // end of a game's daily time, or at an app the filter's state closed, is not having an urge (council review).
        // BL-07: the daily limit is a rule the person set for time, not an urge, so no calm lines or breathing there.
        val calm = !r.guardian && r.kind != BlockKind.Settings && r.kind != BlockKind.Install && r.kind != BlockKind.Gate &&
            r.kind != BlockKind.OtherHome && r.kind != BlockKind.TimeUp
        // With a Guardian the person holding the phone may be an adult who gave the PIN away, or a child. The way to help
        // is there for both, by its neutral name: nothing on this page speaks of an urge (council, 2026-12-23).
        val offerHelp = r.guardian && r.kind in HELP_KINDS
        // The gate: the filter is down, or it runs and Private DNS goes around it. Turning it on helps only the first.
        val filterRuns by com.ruwano.launcher.data.VpnStatus.running.collectAsState()
        val lookupsReach by com.ruwano.launcher.data.VpnStatus.lookupsReachFilter.collectAsState()
        val turnOn = r.kind == BlockKind.Gate && !filterRuns
        val body = when (r.kind) {
            // BL-05: how to show the app again: at once from Settings without a PIN, the guardian's approval in child mode.
            BlockKind.App -> when {
                r.guardian -> stringResource(R.string.blocked_app_body_guardian)
                else -> stringResource(R.string.blocked_app_body_test)
            }
            BlockKind.Paused -> {
                val tick = com.ruwano.launcher.ui.rememberTick()
                val left = remember(tick, r.untilMs) { r.untilMs - WaitClock.now(this) }
                if (left > 0) {
                    stringResource(if (r.guardian) R.string.paused_body_guardian else R.string.paused_body_self, timeLeftText(left))
                } else if (r.untilMs > 0L) {
                    // The pause ended while this page was up: it no longer says the app is paused.
                    stringResource(R.string.paused_body_over)
                } else {
                    stringResource(R.string.overlay_paused)
                }
            }
            BlockKind.Gate -> stringResource(
                when {
                    !filterRuns -> R.string.blocked_gate_body
                    lookupsReach == false -> R.string.blocked_gate_body_dns
                    // It came back while this page was up (from the notice): the page no longer says it is off.
                    else -> R.string.blocked_gate_over
                },
            )
            BlockKind.Closed -> stringResource(if (r.guardian) R.string.blocked_closed_body_guardian else R.string.blocked_closed_body_self)
            BlockKind.InAppLink -> stringResource(R.string.links_closed_body)
            // Android's settings screens are covered in Guardian mode only.
            BlockKind.Settings -> {
                // During the removal wait the guard stays on, but the person may not have the PIN ("Forgot PIN").
                val waiting = remember { LockEngineProvider.get(this).removalStatus() != RemovalStatus.NotStarted }
                stringResource(
                    when {
                        waiting -> R.string.blocked_settings_body_waiting
                        // The PIN leads back to this very page (a permission step that ran out of time, or was found by hand).
                        r.screen.passKind != null -> R.string.blocked_settings_body_step
                        else -> R.string.blocked_settings_body_guardian
                    },
                )
            }
            BlockKind.Install -> stringResource(R.string.blocked_install_body)
            BlockKind.OtherHome -> stringResource(R.string.blocked_home_body)
            BlockKind.TimeUp -> stringResource(R.string.limit_body)
        }
        // A parent holding the phone can go straight to the PIN from here, as from the paused cover in the launcher.
        val askParent = r.guardian
        com.ruwano.launcher.ui.UnavailablePage(
            packageName = r.pkg,
            title = title,
            body = body,
            primaryLabel = stringResource(if (turnOn) R.string.fix_vpn else R.string.overlay_home),
            onPrimary = if (turnOn) ::turnOnFilter else onLeave,
            // TalkBack says the title when the page comes up over the closed app.
            modifier = Modifier.semantics { paneTitle = title },
            inScroll = {
                // One thing to do, the same on each visit: a rotating line was a tip one time and a kind word the next
                // (owner, 2026-12-24). With the person's own note too: that says why, this says what now.
                if (calm) {
                    Spacer(Modifier.height(RuwanoSpace24))
                    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
                        Text(
                            stringResource(R.string.hard_moment_step),
                            style = MaterialTheme.typography.titleMedium,
                            color = com.ruwano.launcher.ui.RuwanoTextPrimary,
                        )
                    }
                }
            },
            pinned = {
                if (turnOn) {
                    com.ruwano.launcher.ui.TonalButton(stringResource(R.string.overlay_home), onLeave)
                    Spacer(Modifier.height(RuwanoSpace12))
                }
                if (calm) {
                    // Saved, so turning the phone mid-breath carries on, as on the Just for today page.
                    var breathing by rememberSaveable { mutableStateOf(false) }
                    if (breathing) com.ruwano.launcher.ui.BreathingDialog(onDismiss = { breathing = false })
                    com.ruwano.launcher.ui.TonalButton(stringResource(R.string.breathe_open), { breathing = true })
                    Spacer(Modifier.height(RuwanoSpace12))
                }
                if (offerHelp) {
                    com.ruwano.launcher.ui.TonalButton(stringResource(R.string.settings_support), ::openSupport)
                    Spacer(Modifier.height(RuwanoSpace12))
                }
            },
            onGuardian = if (askParent) ::askForPin else null,
        )
    }

    /** The way back from a filter that is down: it adds protection, so no PIN (as from the "filter is OFF" notice). */
    private fun turnOnFilter() {
        startActivity(MainActivity.fixFilterIntent(this))
        finish()
    }

    /** The Just for today page, as from its quick settings button. It opens from Settings without the PIN too. */
    private fun openSupport() {
        startActivity(MainActivity.supportIntent(this))
        finish()
    }

    /** Ruwano's own page, asking for the PIN: the way a parent resumes an app, approves it or changes protection. */
    private fun askForPin() {
        // After a correct PIN the launcher opens what the person was heading to (see ProtectionViewModel.pinSubmit).
        GuardState.pending.set(request.screen, request.label)
        startActivity(MainActivity.protectionIntent(this))
        finish()
    }

    companion object {
        /** An app or a link that is closed: not Android's own screens, the filter's state or a time rule. */
        private val HELP_KINDS = setOf(BlockKind.App, BlockKind.Closed, BlockKind.Paused, BlockKind.InAppLink)

        private const val EXTRA_KIND = "kind"
        private const val EXTRA_GUARDIAN = "guardian"
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_UNTIL = "until"
        private const val EXTRA_SCREEN = "screen"

        fun intent(
            context: Context,
            kind: BlockKind,
            guardian: Boolean,
            app: AppInfo? = null,
            untilMs: Long? = null,
            screen: PendingScreen = PendingScreen.None,
        ): Intent =
            Intent(context, BlockedActivity::class.java)
                // NO_USER_ACTION: the covered app is not told the person left it, which starts picture-in-picture in many
                // video apps and browsers, and that small window stayed on top of this page (council review).
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NO_ANIMATION or
                        Intent.FLAG_ACTIVITY_NO_USER_ACTION,
                )
                .putExtra(EXTRA_KIND, kind.ordinal)
                .putExtra(EXTRA_GUARDIAN, guardian)
                .putExtra(EXTRA_PACKAGE, app?.packageName)
                .putExtra(EXTRA_LABEL, app?.label)
                .putExtra(EXTRA_UNTIL, untilMs ?: 0L)
                .putExtra(EXTRA_SCREEN, screen.ordinal)
    }
}
