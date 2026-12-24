package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.core.ProtectionSummary
import com.ruwano.launcher.core.ProtectionSummary.Part
import com.ruwano.launcher.core.ProtectionSummary.Step
import com.ruwano.launcher.core.SummaryFacts
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.FilterScope
import com.ruwano.launcher.data.ForegroundWatcherService
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.VpnStatus
import com.ruwano.launcher.data.screen.ScreenCoverService
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoStatusWarning
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.StatusNote
import com.ruwano.launcher.ui.rememberDnsEnabler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val WATCH_MS = 3_000L

/** App guard gets about ten seconds to start, as on its own card; after that, not running is a fault. */
private const val START_ASKS = 4

/** Reads what [ProtectionSummary] needs, again on every return to the page. Each value is the observed one. */
@Composable
internal fun rememberSummaryFacts(guardian: Boolean, uninstall: UninstallGuard, guardWorks: Boolean?): SummaryFacts {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val isHome = remember(refresh) { com.ruwano.launcher.AppRepository.isDefaultHome(context) }
    val guardEnabled = remember(refresh, guardWorks) { StrongLayer.guardEnabled(context) }
    // These have no flow of their own, and the cards below change them while the page is open: asked again and again.
    var appGuardRuns by remember { mutableStateOf(ForegroundWatcherService.alive) }
    var appGuardLost by remember { mutableStateOf(false) }
    var appGuardStopped by remember { mutableStateOf(false) }
    var filterHasApps by remember { mutableStateOf(true) }
    LaunchedEffect(refresh) {
        var down = 0
        while (true) {
            // Off the main thread: permission checks and a settings file, again and again while the page scrolls.
            val (lost, runs, hasApps) = withContext(Dispatchers.IO) {
                Triple(StrongLayer.watcherLost(context), StrongLayer.watcherRunning(context), FilterScope.hasApps(context))
            }
            appGuardRuns = ForegroundWatcherService.alive
            appGuardLost = lost
            down = if (appGuardRuns || !runs) 0 else down + 1
            appGuardStopped = down >= START_ASKS
            filterHasApps = hasApps
            delay(WATCH_MS)
        }
    }
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val filterRuns by VpnStatus.running.collectAsStateWithLifecycle()
    val lookupsReach by VpnStatus.lookupsReachFilter.collectAsStateWithLifecycle()
    val resolverReach by VpnStatus.resolverReachable.collectAsStateWithLifecycle()
    val coverRuns by ScreenCoverService.running.collectAsStateWithLifecycle()
    return SummaryFacts(
        guardian = guardian,
        isHome = isHome,
        uninstallOn = uninstall != UninstallGuard.Off,
        filterWanted = prefs.dnsEnabled,
        filterRuns = filterRuns,
        filterHasApps = filterHasApps,
        lookupsReach = lookupsReach,
        resolverReach = resolverReach,
        guardEnabled = guardEnabled,
        guardWorks = guardWorks,
        appGuardRuns = appGuardRuns,
        appGuardLost = appGuardLost,
        appGuardStopped = appGuardStopped,
        coverRuns = coverRuns,
    )
}

/**
 * First on the Protection page: what works now, in one sentence, and the one next step with the page's yellow button.
 * The page under it is several screens long, and nothing on it said where to look first (owner, 2026-12-23).
 */
@Composable
internal fun SummaryCard(facts: SummaryFacts, onEnableUninstall: () -> Unit, onSystemScreen: () -> Unit) {
    val context = LocalContext.current
    val requestHome = com.ruwano.launcher.rememberHomeRoleRequest(onSystemScreen) {}
    val enableFilter = rememberDnsEnabler()
    var askGuard by rememberSaveable { mutableStateOf(false) }
    val on = ProtectionSummary.on(facts)
    val next = ProtectionSummary.next(facts)
    val openAccessibility = rememberAccessibilityOpener(onSystemScreen)
    RuwanoCard(padded = true) {
        Text(
            stringResource(R.string.summary_title),
            style = MaterialTheme.typography.titleLarge,
            color = RuwanoTextPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        val unchecked = ProtectionSummary.unchecked(facts)
        if (on.isNotEmpty() || unchecked.isEmpty()) {
            Text(
                if (on.isEmpty()) stringResource(R.string.summary_none) else stringResource(R.string.summary_on, partNames(on)),
                style = MaterialTheme.typography.bodyLarge,
                color = RuwanoTextSecondary,
            )
        }
        if (unchecked.isNotEmpty()) {
            Text(
                stringResource(R.string.summary_unchecked, partNames(unchecked)),
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoTextSecondary,
            )
        }
        if (next == null) return@RuwanoCard
        Text(
            stringResource(if (next.fault) R.string.summary_look else R.string.summary_next),
            style = MaterialTheme.typography.labelLarge,
            color = RuwanoTextSecondary,
            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
        )
        StatusNote(stringResource(stepText(next.step)), if (next.fault) RuwanoStatusWarning else RuwanoTextSecondary)
        // A step without a button is done in Android or on another network: its words say where.
        val action: Pair<Int, () -> Unit>? = when (next.step) {
            Step.Home -> R.string.not_home_fix to requestHome
            Step.Uninstall -> R.string.guard_enable to onEnableUninstall
            Step.FilterStart -> R.string.fix_vpn to enableFilter
            Step.GuardStuck -> R.string.strong_open_accessibility to openAccessibility
            Step.GuardOn -> R.string.strong_turn_on_guard to { askGuard = true }
            Step.AppGuardStopped -> R.string.strong_turn_on_watcher to { StrongLayer.startWatcher(context) }
            Step.FilterEmpty, Step.FilterSkipped, Step.FilterOffline, Step.AppGuardLost -> null
        }
        if (action != null) {
            Spacer(Modifier.height(12.dp))
            PrimaryButton(stringResource(action.first), action.second)
        }
    }
    if (askGuard) GuardDisclosure(facts.guardian, onContinue = { askGuard = false; openAccessibility() }, onDismiss = { askGuard = false })
}

/** "Website filter, Settings guard, and App guard", joined as the language does it. */
@Composable
internal fun partNames(parts: List<Part>): String {
    val names = parts.map { stringResource(partName(it)) }
    // The language of the texts, not of the phone: on a French phone the names are English, and so is the "and".
    val arabic = LocalConfiguration.current.locales[0].language == "ar"
    return android.icu.text.ListFormatter.getInstance(java.util.Locale.forLanguageTag(if (arabic) "ar" else "en")).format(names)
}

private fun partName(p: Part): Int = when (p) {
    Part.Filter -> R.string.dns_filter_title
    Part.SettingsGuard -> R.string.strong_guard
    Part.AppGuard -> R.string.strong_watcher
    Part.Uninstall -> R.string.summary_uninstall
    Part.Cover -> R.string.summary_cover
}

private fun stepText(s: Step): Int = when (s) {
    Step.Home -> R.string.not_home_note
    Step.Uninstall -> R.string.ready_item_uninstall_off
    Step.FilterStart -> R.string.summary_filter_off
    Step.FilterEmpty -> R.string.summary_filter_empty
    Step.FilterSkipped -> R.string.summary_filter_skipped
    Step.FilterOffline -> R.string.summary_filter_offline
    Step.GuardStuck -> R.string.strong_guard_stuck
    Step.GuardOn -> R.string.ready_item_guard_off
    Step.AppGuardLost -> R.string.summary_app_guard_lost
    Step.AppGuardStopped -> R.string.summary_app_guard_stopped
}

/** Android's Accessibility settings. The Settings guard closes that screen for everyone but the PIN holder: a short window. */
@Composable
internal fun rememberAccessibilityOpener(onSystemScreen: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val notAvailable = stringResource(R.string.screen_not_available)
    return {
        GuardState.pass.grant(GuardPass.Kind.Accessibility, GuardPass.ACCESSIBILITY_MS)
        onSystemScreen()
        if (!SystemScreens.open(context, SystemScreens.accessibility())) {
            android.widget.Toast.makeText(context, notAvailable, android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

/** Says exactly what the guard covers in this mode, before Android's own screen; Android settings screens in child mode only. */
@Composable
internal fun GuardDisclosure(guardian: Boolean, onContinue: () -> Unit, onDismiss: () -> Unit) {
    com.ruwano.launcher.ui.DecisionDialog(
        title = stringResource(R.string.strong_guard_disclosure_title),
        confirmLabel = stringResource(R.string.strong_guard_continue),
        onConfirm = onContinue,
        dismissLabel = stringResource(R.string.strong_guard_cancel),
        onDismiss = onDismiss,
    ) {
        com.ruwano.launcher.ui.DialogText(
            stringResource(if (guardian) R.string.strong_guard_disclosure_guardian else R.string.strong_guard_disclosure_self),
        )
    }
}
