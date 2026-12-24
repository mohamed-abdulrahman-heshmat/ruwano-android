package com.ruwano.launcher.ui.protection

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.DeviceProtection
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.VpnStatus
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoDarkGray
import com.ruwano.launcher.ui.RuwanoGood
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.rememberDnsEnabler
import com.ruwano.launcher.ui.turnOffDnsFilter
import java.util.Date
import kotlinx.coroutines.delay

/** "Turning off in 11h 5m": the state of a feature whose turn-off wait runs (P-02). */
@Composable
private fun turningOffIn(leftMs: Long): String = if (leftMs <= 0) {
    // The wait is over and asks for the person's confirmation: "in 1 min" read as a wait that never ended.
    stringResource(R.string.state_awaiting_confirm)
} else {
    stringResource(R.string.state_turning_off_in, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(leftMs)))
}

/** The website filter as it is now. [ok]: true only after a real check; null: off, or not checked yet. */
internal class FilterState(val words: String, val ok: Boolean?)

@Composable
internal fun filterState(): FilterState {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val dnsRunning by VpnStatus.running.collectAsStateWithLifecycle()
    val lookupsReach by VpnStatus.lookupsReachFilter.collectAsStateWithLifecycle()
    // Running, but the phone's lookups go around it: the same truth as Settings, never a green "Running".
    val bypassed = dnsRunning && lookupsReach == false
    // Running, but its lookups get no answer (a network that closes the filter service, or none at all): browsers open
    // nothing, and "Running" beside that sent the person looking elsewhere (council, 2026-12-23).
    val resolverReach by VpnStatus.resolverReachable.collectAsStateWithLifecycle()
    val unreachable = dnsRunning && resolverReach == false
    val offAt = prefs.dnsOffAtMs
    // Ticks while a turn-off wait runs, so the time left counts down.
    val now by androidx.compose.runtime.produceState(com.ruwano.launcher.data.WaitClock.now(context), offAt) {
        while (offAt != null) {
            value = com.ruwano.launcher.data.WaitClock.now(context)
            delay(30_000)
        }
    }
    val words = when {
        !prefs.dnsEnabled -> stringResource(R.string.strong_off)
        // P-02: a pending turn-off is the state, not a footnote under "On".
        offAt != null -> turningOffIn(offAt - now)
        bypassed -> stringResource(R.string.dns_filter_private_dns)
        unreachable -> stringResource(R.string.dns_filter_unreachable)
        // Running, but the check could not answer (no connection yet): not "Running" and not a fault.
        dnsRunning && lookupsReach == null -> stringResource(R.string.dns_filter_unchecked)
        dnsRunning -> stringResource(R.string.dns_filter_running)
        else -> stringResource(R.string.dns_filter_not_running)
    }
    val ok = when {
        !prefs.dnsEnabled -> null
        unreachable -> false
        dnsRunning && lookupsReach == null -> null
        else -> dnsRunning && !bypassed && offAt == null
    }
    return FilterState(words, ok)
}

/** The website filter's page. Turning it off is offered here only, behind the PIN in Guardian mode (P12). */
@Composable
internal fun FilterSection(guardian: Boolean) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val dnsRunning by VpnStatus.running.collectAsStateWithLifecycle()
    val enableDns = rememberDnsEnabler()
    val offAt = prefs.dnsOffAtMs
    val state = filterState()
    FeatureCard(title = null, state = state.words, ok = state.ok, description = stringResource(R.string.dns_filter_subtitle)) {
        FilterAppsRow()
        if (!prefs.dnsEnabled || !dnsRunning) {
            ActionButton(stringResource(R.string.fix_vpn), true, primary = true, onClick = enableDns)
        }
        if (prefs.dnsEnabled) {
            when {
                // The guardian is behind the PIN on this page: off at once.
                guardian -> {
                    var ask by rememberSaveable { mutableStateOf(false) }
                    ActionButton(stringResource(R.string.dns_turn_off), true, danger = true, quiet = true) { ask = true }
                    if (ask) {
                        com.ruwano.launcher.ui.launcher.DisclosureDialog(
                            title = stringResource(R.string.confirm_dns_off_title),
                            body = stringResource(R.string.confirm_dns_off_body),
                            continueLabel = stringResource(R.string.dns_turn_off),
                            danger = true,
                            onContinue = {
                                ask = false
                                turnOffDnsFilter(context)
                            },
                            onDismiss = { ask = false },
                        )
                    }
                }
                // Off at once in a trial, after the wait in Self-lock (requestDnsOff reads the mode). A wait left from
                // before can still be cancelled.
                offAt == null -> ActionButton(stringResource(R.string.dns_turn_off), true, danger = true, quiet = true) {
                    com.ruwano.launcher.ui.requestDnsOff(context)
                }
                else -> ActionButton(stringResource(R.string.cancel_turning_off), true) {
                    AppPrefsStore.update { it.cancelDnsOff() }
                }
            }
        }
    }
}

/** A state, not a button: a round mark, then the words (P7, P11). The words say the state; the mark only echoes it. */
@Composable
internal fun StatusLine(label: String, ok: Boolean?) {
    val color = when (ok) {
        true -> RuwanoGood
        false -> RuwanoAmber
        null -> RuwanoMuted
    }
    // One spoken line for TalkBack: the label carries the state, the mark is visual only.
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
        com.ruwano.launcher.ui.StatusMark(ok, color, size = 26.dp)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = if (ok == false) RuwanoAmber else RuwanoWhite)
    }
}

/**
 * Safe actions are quiet filled buttons, the next recommended step is violet, actions that weaken protection are coral.
 * [quiet] makes a coral action plain coral text: inside a feature card, turning one feature off is a small step, not
 * the card's loudest element (owner's review). Turning all protection off keeps the outlined button.
 */
@Composable
internal fun ActionButton(
    text: String,
    enabled: Boolean,
    primary: Boolean = false,
    danger: Boolean = false,
    quiet: Boolean = false,
    onClick: () -> Unit,
) {
    val modifier = Modifier.padding(vertical = 5.dp)
    when {
        primary -> com.ruwano.launcher.ui.PrimaryButton(text, onClick, modifier, enabled)
        // Turning one feature off: a secondary button like the others in the card, tinted coral (DESIGN.md: coral text
        // on a 12% coral tint). Never bare text in one mode and a button in another.
        danger && quiet -> Button(
            shape = com.ruwano.launcher.ui.RuwanoButtonShape,
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth().heightIn(min = com.ruwano.launcher.ui.BUTTON_HEIGHT),
            colors = ButtonDefaults.buttonColors(
                containerColor = RuwanoCoral.copy(alpha = 0.12f),
                contentColor = RuwanoCoral,
                disabledContainerColor = RuwanoSurfaceHigh,
                disabledContentColor = RuwanoDarkGray,
            ),
        ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        danger -> androidx.compose.material3.OutlinedButton(
            shape = com.ruwano.launcher.ui.RuwanoButtonShape,
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth().heightIn(min = com.ruwano.launcher.ui.BUTTON_HEIGHT),
            border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) RuwanoCoral.copy(alpha = 0.5f) else RuwanoDarkGray),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = RuwanoCoral, disabledContentColor = RuwanoDarkGray),
        ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        else -> com.ruwano.launcher.ui.TonalButton(text, onClick, modifier, enabled)
    }
}

/** A feature block on a card: its real state beside the title, a short plain description, then its steps. No [title]: the page has it. */
@Composable
private fun FeatureCard(title: String?, state: String, ok: Boolean?, description: String, content: @Composable () -> Unit) {
    val color = when (ok) {
        true -> RuwanoGood
        false -> RuwanoAmber
        null -> RuwanoMuted
    }
    // A state of a word or two is a pill beside the title. A sentence (the filter going around Private DNS) is a
    // line of its own under the title: in the pill it took the whole row, squeezed the title to nothing and was
    // clipped by the pill's round ends (phone test of the Nocturne build).
    val short = title != null && state.length <= SHORT_STATE
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        if (title != null) {
            // One heading for TalkBack: the feature's name, then its state ("Website filter, On"), so the state is never
            // read apart from what it belongs to, and the features can be jumped through by heading.
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = RuwanoWhite, modifier = Modifier.weight(1f))
                if (short) {
                    // A dot and the word, no box: a tinted box beside the title looked like a small button (affordance
                    // review of 0.6.14). The same mark as every other state in the app.
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        com.ruwano.launcher.ui.StatusDot(color)
                        Spacer(Modifier.width(6.dp))
                        // Ellipsis, not a hard clip, if a translated state or a large font is wider than the row.
                        Text(
                            state,
                            style = MaterialTheme.typography.labelMedium,
                            color = color,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        } else {
            com.ruwano.launcher.ui.StatusNote(state, color, Modifier.padding(bottom = 10.dp))
        }
        Text(description, style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted)
        if (title != null && !short) {
            com.ruwano.launcher.ui.StatusNote(state, color, Modifier.padding(top = 10.dp))
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/**
 * Opt-in strong layer (brief 9). Settings guard first, because it is the feature that closes the "opens
 * from inside another app" and "installs from outside Play Store" routes (P2, P3). Every Android screen is
 * opened through [SystemScreens], so a phone without that screen gets a message instead of a crash (P1).
 *
 * Every state shown here is the observed one. [guardWorking] is false for a guard that Android lists as
 * switched on but has not connected: that guard blocks nothing, so it is never shown as "On"
 * (user test 2, P13).
 */
@Composable
internal fun StrongLayerSection(
    guardian: Boolean,
    guardWorking: Boolean,
    /** Right after a start the guard may still be connecting: neither on nor a fault yet. */
    guardChecking: Boolean = false,
    onSystemScreen: () -> Unit,
) {
    val context = LocalContext.current
    var showGuardDisclosure by rememberSaveable { mutableStateOf(false) }
    var showUsageDisclosure by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    // ON_RESUME is replayed when this section first appears while the app is already resumed. That first one is
    // not a return from Android: revoking then would take away the pass the PIN just gave (Guardian, enter PIN).
    var shown by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        // Back from an Android screen: the usage-access window closes and the system state is read again.
        if (shown) GuardState.pass.revoke(GuardPass.Kind.UsageAccess)
        shown = true
        refresh++
    }
    // Re-read the system state whenever the person comes back from an Android settings screen.
    val usage = remember(refresh) { StrongLayer.hasUsageAccess(context) }
    val overlay = remember(refresh) { StrongLayer.hasOverlay(context) }
    val watcherOn = remember(refresh) { StrongLayer.watcherRunning(context) }
    val watcherLost = remember(refresh) { StrongLayer.watcherLost(context) }
    // The service answers a moment after "Turn on". Read it again until it does, so the card never keeps saying
    // "Not running yet" for a watcher that is already running. Gives up after ten seconds: then it is a real fault.
    var watcherAlive by remember { mutableStateOf(com.ruwano.launcher.data.ForegroundWatcherService.alive) }
    // false while it is still being asked: the card says "Starting…" in a neutral tone instead of flashing a fault.
    var watcherSettled by remember(refresh) { mutableStateOf(com.ruwano.launcher.data.ForegroundWatcherService.alive || !watcherOn) }
    LaunchedEffect(refresh, watcherOn) {
        var asked = 0
        // Never stops while the page is open: a watcher the system kills later must stop reading "On" (no "Active" without a check).
        while (true) {
            watcherAlive = com.ruwano.launcher.data.ForegroundWatcherService.alive
            if (watcherAlive || !watcherOn || ++asked >= WATCHER_POLLS) watcherSettled = true
            delay(if (watcherSettled) WATCHER_WATCH_MS else WATCHER_POLL_MS)
        }
    }
    val guardEnabled = remember(refresh, guardWorking) { StrongLayer.guardEnabled(context) }
    val guardOn = guardEnabled && guardWorking
    val guardStuck = guardEnabled && !guardWorking && !guardChecking
    val watcherSupported = remember { SystemScreens.watcherSupported(context) }
    val on = stringResource(R.string.strong_on)
    val off = stringResource(R.string.strong_off)
    val notAvailable = stringResource(R.string.screen_not_available)
    fun open(intents: List<android.content.Intent>) {
        onSystemScreen()
        if (!SystemScreens.open(context, intents)) {
            android.widget.Toast.makeText(context, notAvailable, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    val openAccessibility = rememberAccessibilityOpener(onSystemScreen)

    val watcherOffAt = remember(refresh) { StrongLayer.watcherOffAt(context) }
    // Ticks while a turn-off wait runs, so the time left counts down. The wait ends on this page too (SettleWaits): what
    // Android and the store say is read again each time.
    val now by androidx.compose.runtime.produceState(com.ruwano.launcher.data.WaitClock.now(context), watcherOffAt) {
        while (watcherOffAt != null) {
            delay(5_000)
            value = com.ruwano.launcher.data.WaitClock.now(context)
            if (StrongLayer.watcherOffAt(context) != watcherOffAt) refresh++
        }
    }

    FeatureCard(
        title = stringResource(R.string.strong_guard),
        state = when {
            guardOn -> on
            guardStuck -> stringResource(R.string.strong_not_working)
            else -> off
        },
        ok = if (guardOn) true else if (guardian || guardStuck) false else null,
        description = stringResource(if (guardian) R.string.strong_guard_desc_guardian else R.string.strong_guard_desc_self),
    ) {
        if (guardStuck) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.strong_guard_stuck), RuwanoAmber, Modifier.padding(vertical = 6.dp))
            Spacer(Modifier.height(4.dp))
            ActionButton(stringResource(R.string.strong_open_accessibility), true, onClick = openAccessibility)
        } else if (!guardOn) {
            ActionButton(stringResource(R.string.strong_turn_on_guard), true) { showGuardDisclosure = true }
        }
        if (guardian) {
            val ownerBlocks = remember(refresh) { DeviceProtection.blocksUnknownSources(context) }
            val installLeft = remember(refresh) { GuardState.pass.remainingMs(GuardPass.Kind.Install) }
            val allowedNow = guardOn && !ownerBlocks && installLeft > 0
            // The line goes back to "Blocked" by itself when the allowed time ends.
            LaunchedEffect(installLeft) {
                if (installLeft > 0) {
                    delay(installLeft + 250)
                    refresh++
                }
            }
            val status = when {
                ownerBlocks -> stringResource(R.string.install_blocked_owner)
                allowedNow -> stringResource(
                    R.string.install_allowed_until,
                    DateFormat.getTimeFormat(context).format(Date(System.currentTimeMillis() + installLeft)),
                )
                guardOn -> stringResource(R.string.install_blocked)
                else -> stringResource(R.string.install_not_blocked)
            }
            StatusLine(
                label = stringResource(R.string.install_status_line, stringResource(R.string.install_status_title), status),
                ok = (ownerBlocks || guardOn) && !allowedNow,
            )
            if (guardOn && !ownerBlocks) {
                if (allowedNow) {
                    ActionButton(stringResource(R.string.install_stop_allowing), true) {
                        GuardState.pass.revoke(GuardPass.Kind.Install)
                        refresh++
                    }
                } else {
                    // The guardian's own way to install an app or an update of Ruwano while the guard is on.
                    ActionButton(stringResource(R.string.install_allow), true) {
                        GuardState.pass.grant(GuardPass.Kind.Install, GuardPass.INSTALL_MS)
                        refresh++
                    }
                }
            }
            if (!guardOn) {
                com.ruwano.launcher.ui.StatusNote(stringResource(R.string.lock_partial), RuwanoAmber, Modifier.padding(vertical = 6.dp))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    FeatureCard(
        title = stringResource(R.string.strong_watcher),
        // "On" only while the service really runs, not because it is wanted and allowed: Android 15 can refuse to
        // start it from the background (council review of 0.6.12; never show protection as on without a check).
        state = when {
            watcherLost -> stringResource(R.string.strong_permission_removed)
            !watcherOn -> off
            watcherOffAt != null -> turningOffIn(watcherOffAt - now)
            watcherAlive -> on
            !watcherSettled -> stringResource(R.string.strong_starting)
            else -> stringResource(R.string.dns_filter_not_running)
        },
        ok = when {
            // A permission taken away is a fault, not a calm "Off": the watcher was wanted.
            watcherLost -> false
            watcherOn && (watcherSettled || watcherAlive) -> watcherAlive && watcherOffAt == null
            else -> null
        },
        description = stringResource(if (watcherSupported) R.string.strong_disclosure else R.string.strong_not_available),
    ) {
        if (watcherSupported) {
            if (!usage || !overlay) {
                StepButton(stringResource(R.string.strong_need_usage), done = usage) { showUsageDisclosure = true }
                StepButton(stringResource(R.string.strong_need_overlay), done = overlay) {
                    // Covered by the Settings guard in Guardian mode; the guardian, behind the PIN here, gets a window.
                    GuardState.pass.grant(GuardPass.Kind.Overlay, GuardPass.OVERLAY_MS)
                    open(SystemScreens.overlay(context))
                }
            }
            if (usage && overlay) {
                if (watcherOn) {
                    // Wanted but not answering: the next step is to start it again, not only to turn it off.
                    if (watcherSettled && !watcherAlive && watcherOffAt == null) {
                        ActionButton(stringResource(R.string.strong_turn_on_watcher), true) { StrongLayer.startWatcher(context); refresh++ }
                    }
                    when {
                        // The guardian is behind the PIN on this page: off at once.
                        guardian -> {
                            var ask by rememberSaveable { mutableStateOf(false) }
                            ActionButton(stringResource(R.string.strong_turn_off_watcher), true, danger = true, quiet = true) { ask = true }
                            if (ask) {
                                com.ruwano.launcher.ui.launcher.DisclosureDialog(
                                    title = stringResource(R.string.confirm_watcher_off_title),
                                    body = stringResource(R.string.confirm_watcher_off_body),
                                    continueLabel = stringResource(R.string.strong_turn_off_watcher),
                                    danger = true,
                                    onContinue = {
                                        ask = false
                                        StrongLayer.stopWatcher(context)
                                        refresh++
                                    },
                                    onDismiss = { ask = false },
                                )
                            }
                        }
                        watcherOffAt == null -> ActionButton(stringResource(R.string.strong_turn_off_watcher), true, danger = true, quiet = true) {
                            StrongLayer.requestWatcherOff(context)
                            refresh++
                        }
                        else -> ActionButton(stringResource(R.string.cancel_turning_off), true) {
                            StrongLayer.cancelWatcherOff(context)
                            refresh++
                        }
                    }
                } else {
                    ActionButton(stringResource(R.string.strong_turn_on_watcher), true) { StrongLayer.startWatcher(context); refresh++ }
                }
            }
        }
    }

    if (showUsageDisclosure) {
        // Android's Usage access screen is reached only through this notice.
        com.ruwano.launcher.ui.launcher.DisclosureDialog(
            title = stringResource(R.string.usage_disclosure_title),
            body = stringResource(R.string.usage_disclosure_body),
            continueLabel = stringResource(R.string.usage_disclosure_continue),
            onContinue = {
                showUsageDisclosure = false
                // The Settings guard closes this Android screen for everyone else. The guardian, who is
                // on this PIN-protected page, gets a short window to use it (user test 2, P2).
                GuardState.pass.grant(GuardPass.Kind.UsageAccess, GuardPass.USAGE_MS)
                open(SystemScreens.usageAccess(context))
            },
            onDismiss = { showUsageDisclosure = false },
        )
    }

    if (showGuardDisclosure) {
        GuardDisclosure(
            guardian,
            onContinue = {
                showGuardDisclosure = false
                openAccessibility()
            },
            onDismiss = { showGuardDisclosure = false },
        )
    }
}

/**
 * What else stays closed, as two switches. The apps where adult content is shared are on by default for everyone; in
 * child mode this page needs the PIN, so a child cannot turn them off. Neither needs a wait: the person who can change
 * this page is the one who may.
 */
@Composable
internal fun ClosedChoices() {
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        com.ruwano.launcher.ui.SwitchRow(
            label = stringResource(R.string.closed_sharing),
            checked = prefs.closeSharing,
            // Off goes through the role's rule: Self-lock waits, Guardian mode is already behind the PIN, the trial is at once.
            onCheckedChange = { on ->
                if (on) {
                    AppPrefsStore.update { it.setCloseSharing(true) }
                } else {
                    com.ruwano.launcher.data.CloseWaits.requestOff(com.ruwano.launcher.data.CloseWaits.Which.Sharing)
                }
            },
            hint = stringResource(R.string.closed_sharing_hint),
        )
        Spacer(Modifier.height(20.dp))
        com.ruwano.launcher.ui.SwitchRow(
            label = stringResource(R.string.closed_ai),
            checked = prefs.closeAi,
            onCheckedChange = { on ->
                if (on) {
                    AppPrefsStore.update { it.setCloseAi(true) }
                } else {
                    com.ruwano.launcher.data.CloseWaits.requestOff(com.ruwano.launcher.data.CloseWaits.Which.Ai)
                }
            },
            hint = quantityString(R.plurals.closed_ai_hint, com.ruwano.launcher.core.AiSites.domains.size.toLong()),
        )
        Spacer(Modifier.height(12.dp))
        LinksClosedRow()
    }
}

/** A numbered permission step: a button until granted, then a ✓ line (P7: confirmation after each grant). */
private const val SHORT_STATE = 22
private const val WATCHER_POLLS = 20
private const val WATCHER_POLL_MS = 500L
private const val WATCHER_WATCH_MS = 3_000L

@Composable
private fun StepButton(text: String, done: Boolean, onClick: () -> Unit) {
    if (done) {
        StatusLine(label = stringResource(R.string.strong_step_done_line, text, stringResource(R.string.strong_step_done)), ok = true)
    } else {
        ActionButton(text, true, onClick = onClick)
    }
}

/** What Android says about the four checks. */
internal data class PhoneChecks(val isHome: Boolean, val uninstallOn: Boolean, val batteryLimited: Boolean, val alertsOn: Boolean) {
    val needLook: Int get() = listOf(!isHome, !uninstallOn, batteryLimited, !alertsOn).count { it }
}

/** Read again on every return to the page. */
@Composable
internal fun rememberPhoneChecks(guard: UninstallGuard): PhoneChecks {
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    return readPhoneChecks(guard, refresh)
}

@Composable
private fun readPhoneChecks(guard: UninstallGuard, refresh: Int): PhoneChecks {
    val context = LocalContext.current
    return remember(guard, refresh) {
        PhoneChecks(
            isHome = com.ruwano.launcher.AppRepository.isDefaultHome(context),
            uninstallOn = guard != UninstallGuard.Off,
            batteryLimited = context.getSystemService(android.os.PowerManager::class.java)
                ?.isIgnoringBatteryOptimizations(context.packageName) == false,
            // Ruwano's own alerts (the filter or the screen cover stopped, a wait ended): off in Android, nothing says so.
            alertsOn = com.ruwano.launcher.data.alertsAllowed(context),
        )
    }
}

/**
 * What keeps protection running, as checks to read at a glance. Each comes from Android and is read again on every
 * return to this page, so a fix made in Android's settings shows here as done (the old battery note disappeared
 * without a word, and the person could not tell whether the fix had worked). Android reports battery optimization
 * only; some phone makers add limits it does not report, which Help explains. Home itself shows no notices (owner's
 * choice), so a Ruwano that is not the Home app is said here, with the way to fix it.
 */
@Composable
internal fun StatusChecks(actions: ProtectionActions) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val requestHome = com.ruwano.launcher.rememberHomeRoleRequest(actions.onSystemScreen) { refresh++ }
    val guard = actions.guard
    val checks = readPhoneChecks(guard, refresh)
    val isHome = checks.isHome
    val batteryLimited = checks.batteryLimited
    val alertsOn = checks.alertsOn
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        StatusLine(stringResource(if (isHome) R.string.home_ok else R.string.not_home_note), ok = isHome)
        if (!isHome) StatusFix(R.string.not_home_fix, requestHome)
        StatusLine(
            stringResource(
                when (guard) {
                    UninstallGuard.Off -> R.string.guard_status_off
                    UninstallGuard.Owner -> R.string.guard_status_owner
                    UninstallGuard.Admin -> R.string.guard_status_admin
                },
            ),
            ok = guard != UninstallGuard.Off,
        )
        val offAt = remember(refresh) { if (guard == UninstallGuard.Off) com.ruwano.launcher.data.AdminOff.at(context) else null }
        if (offAt != null) {
            val day = android.text.format.DateUtils.formatDateTime(
                context,
                offAt,
                android.text.format.DateUtils.FORMAT_SHOW_DATE or android.text.format.DateUtils.FORMAT_SHOW_TIME,
            )
            StatusLine(stringResource(R.string.guard_turned_off_at, day), ok = false)
        }
        if (guard == UninstallGuard.Off) StatusFix(R.string.guard_enable, actions.onEnableGuard)
        StatusLine(stringResource(if (batteryLimited) R.string.battery_note else R.string.battery_ok), ok = !batteryLimited)
        if (batteryLimited) {
            // The step names what to do there, not where it opens: "Open app info" left the person on a page of
            // settings without saying which one (owner's review, 2026-12-04). The check above stays short.
            StatusFix(R.string.battery_fix) {
                // An Android screen opened from here: coming back stays on Protection (P2), no new PIN.
                actions.onSystemScreen()
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(android.net.Uri.parse("package:" + context.packageName))
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    SystemScreens.noteOpened()
                }.onFailure {
                    // A phone without that Android page: said, instead of a tap that does nothing.
                    android.widget.Toast.makeText(context, R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
        StatusLine(stringResource(if (alertsOn) R.string.alerts_ok else R.string.alerts_off_note), ok = alertsOn)
        if (!alertsOn) {
            StatusFix(R.string.alerts_fix) {
                actions.onSystemScreen()
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    SystemScreens.noteOpened()
                }.onFailure {
                    // A phone without that Android page: said, instead of a tap that does nothing.
                    android.widget.Toast.makeText(context, R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

/** The step under a check that needs a look: its text lines up with the check's words, after the round mark. */
@Composable
private fun StatusFix(label: Int, onClick: () -> Unit) {
    TextButton(
        shape = com.ruwano.launcher.ui.RuwanoButtonShape,
        onClick = onClick,
        modifier = Modifier.padding(start = 26.dp).heightIn(min = 48.dp),
    ) { Text(stringResource(label), color = RuwanoAccent) }
}
