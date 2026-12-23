package com.ruwano.launcher.ui.protection

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.DeviceProtection
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.VpnStatus
import com.ruwano.launcher.ui.PinError
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoDarkGray
import com.ruwano.launcher.ui.RuwanoGood
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.pin.DigitPad
import com.ruwano.launcher.ui.pin.PinDots
import com.ruwano.launcher.ui.pin.SecureWindow
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.rememberDnsEnabler
import com.ruwano.launcher.ui.spokenWhenShown
import com.ruwano.launcher.ui.turnOffDnsFilter
import java.util.Date
import kotlinx.coroutines.delay

@Composable
private fun ScreenFrame(top: Boolean = true, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(RuwanoBlack)
            .safeDrawingPadding()
            .pageBody(top),
        content = content,
    )
}

/** Guardian mode: the PIN is asked before Protection opens. Wrong tries and the wait are shown here. */
@Composable
fun PinPromptScreen(
    ui: ProtectionUi,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    onForgot: () -> Unit,
    onBack: () -> Unit,
) {
    SecureWindow()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    // One buzz per wrong try. Saved, because a rotation runs this effect again with the same error, and the phone
    // buzzed a second time for a try that was already answered.
    var buzzed by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(ui.pinError) {
        val wrong = ui.pinError == PinError.Wrong
        if (wrong && !buzzed) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        buzzed = wrong
    }
    ScreenFrame {
        // The title, dots and pad sit together in the middle of the space above the buttons: at the top, a tall
        // phone left a third of the screen empty under the pad. Still scrolls with a large font.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
            val fullHeight = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = fullHeight),
                verticalArrangement = Arrangement.Center,
            ) {
                com.ruwano.launcher.ui.ScreenTitle(
                    stringResource(R.string.prompt_title),
                    Modifier.fillMaxWidth(),
                    androidx.compose.ui.text.style.TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                PinDots(count = ui.pinEntry.length)
                val message = when {
                    // Past a minute in minutes and hours: "30720 seconds" could not be read.
                    ui.lockSeconds > SECONDS_PER_MINUTE -> stringResource(
                        R.string.prompt_locked_long,
                        com.ruwano.launcher.ui.durationText(DurationParts.timeLeft(ui.lockSeconds * MS_PER_SECOND)),
                    )
                    ui.lockSeconds > 0 -> quantityString(R.plurals.prompt_locked, ui.lockSeconds)
                    ui.pinError == PinError.Wrong -> stringResource(R.string.prompt_wrong)
                    else -> ""
                }
                // TalkBack reads the line when it appears. A lockout counts down every second: it is read once, with
                // the wait it started with, and not again at every second.
                val locked = ui.lockSeconds > 0
                val spoken = remember(locked, ui.pinError) { message }
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = RuwanoCoral,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 24.dp)
                        .clearAndSetSemantics {
                            contentDescription = spoken
                            liveRegion = LiveRegionMode.Polite
                        },
                )
                Spacer(Modifier.height(8.dp))
                DigitPad(
                    onDigit = onDigit,
                    onDelete = onDelete,
                    enabled = !locked,
                    // The same rule as OK below: nothing typed, a check running or a lockout and Enter does nothing.
                    onEnter = { if (ui.pinEntry.isNotEmpty() && !ui.saving && ui.lockSeconds <= 0) onSubmit() },
                )
                // Under the pad, on its own line: beside Back and OK it was squeezed at a large font and in Arabic.
                // Accent, like every other text action: in light gray it read as a caption under the pad.
                TextButton(
                    shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                    onClick = onForgot,
                    enabled = !ui.saving,
                    modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.prompt_forgot), style = MaterialTheme.typography.labelLarge, color = RuwanoAccent)
                }
            }
        }
        // Checking the PIN takes a moment on a slow phone: the same thin bar as setup says the tap was heard, instead of
        // a greyed OK and a silent wait.
        if (ui.saving) {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                color = RuwanoAccent,
                trackColor = com.ruwano.launcher.ui.RuwanoSurface,
            )
        }
        // The same footer as setup: Back and the way on are both full buttons (an arrow and a small OK before).
        com.ruwano.launcher.ui.FooterButtons(
            primaryLabel = stringResource(R.string.prompt_ok),
            onPrimary = onSubmit,
            onBack = onBack,
            primaryEnabled = ui.pinEntry.isNotEmpty() && !ui.saving && ui.lockSeconds <= 0,
        )
    }
}

@Composable
fun ForgotPinScreen(ui: ProtectionUi, onConfirm: () -> Unit, onKeep: () -> Unit, onBack: () -> Unit) {
    // A wait already running: its time left and the one-tap way to stop it, without the PIN (Home shows neither).
    val counting = ui.removal as? RemovalStatus.Counting
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            com.ruwano.launcher.ui.ScreenTitle(stringResource(R.string.forgot_title))
            Spacer(Modifier.height(16.dp))
            if (counting != null) {
                com.ruwano.launcher.ui.StatusNote(
                    stringResource(R.string.protection_counting, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(counting.remainingMs))),
                    RuwanoAmber,
                )
                // When it ends, as a date and time: the countdown alone does not say whether the wait has started.
                val endsAt = remember(counting.remainingMs) {
                    // One left-to-right unit inside any sentence: no-break spaces keep the date and time together, and
                    // the isolate keeps Arabic text around it from reordering the digits (the phone test showed a
                    // direction-neutral wrap still scrambled "2026/11/28 8:09").
                    val text = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                        .format(java.util.Date(System.currentTimeMillis() + counting.remainingMs))
                    // The locale's own pattern carries direction marks that scrambled the digits; drop them, then isolate the whole
                    // text as one left-to-right unit (LRI ... PDI).
                    val plain = text.filterNot { it in BIDI_MARKS }.replace(' ', '\u00A0')
                    "\u2066" + plain + "\u2069"
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.forgot_started, endsAt), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                Spacer(Modifier.height(16.dp))
                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.keep_protection), onKeep, enabled = !ui.saving)
            } else if (ui.removal == RemovalStatus.Eligible) {
                Text(stringResource(R.string.forgot_ready), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
            } else {
                Text(stringResource(R.string.forgot_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.forgot_limits), style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted)
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                SaveFailedNote()
            }
        }
        // A wait already running has its one action (Keep protection on) in the page: then Back stands alone. Starting
        // the wait turns protection down, so it is coral, as on Protection.
        com.ruwano.launcher.ui.FooterButtons(
            primaryLabel = if (counting == null) {
                stringResource(if (ui.removal == RemovalStatus.Eligible) R.string.forgot_ready_continue else R.string.forgot_start)
            } else {
                null
            },
            onPrimary = onConfirm,
            onBack = onBack,
            primaryEnabled = !ui.saving,
            backEnabled = !ui.saving,
            danger = true,
        )
    }
}

/** Shown once the 48-hour wait is complete. Finishing returns the app to first-run setup. */
@Composable
fun FinishRemovalScreen(ui: ProtectionUi, onFinish: () -> Unit, onBack: () -> Unit) {
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            com.ruwano.launcher.ui.ScreenTitle(stringResource(R.string.finish_title))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.finish_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                SaveFailedNote()
            }
        }
        // "Not now" is a button too: as bare text beside the coral one it read as a caption.
        com.ruwano.launcher.ui.FooterButtons(
            primaryLabel = stringResource(R.string.finish_confirm),
            onPrimary = onFinish,
            onBack = onBack,
            backLabel = stringResource(R.string.finish_not_now),
            primaryEnabled = !ui.saving,
            backEnabled = !ui.saving,
            danger = true,
        )
    }
}

/**
 * Protection turned off on purpose (owner's UX review, 2026-12-16): Ruwano stays the Home app and this page says so,
 * with one way to turn protection on again (the mode picker). Uninstalling Ruwano is Android's, not this page's.
 */
@Composable
fun ProtectionOffScreen(onTurnOn: () -> Unit, onBack: () -> Unit) {
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            com.ruwano.launcher.ui.ScreenTitle(stringResource(R.string.protection_off_title))
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.protection_off_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
        }
        com.ruwano.launcher.ui.FooterButtons(
            primaryLabel = stringResource(R.string.protection_turn_on),
            onPrimary = onTurnOn,
            onBack = onBack,
            backLabel = stringResource(R.string.setup_back),
        )
    }
}

private enum class Pending { TurnOff, Guardian, Finish }

class ProtectionActions(
    val onSwitchToGuardian: () -> Unit,
    val onChangePin: () -> Unit,
    val onTurnOff: () -> Unit,
    val onCancelTurnOff: () -> Unit,
    val onFinish: () -> Unit,
    val onApproved: () -> Unit,
    /** Guardian: the activity log, behind the PIN that opened Protection. */
    val onActivity: () -> Unit = {},
    val onBack: () -> Unit,
    val guard: UninstallGuard,
    val onEnableGuard: () -> Unit,
    /** Called just before Ruwano opens an Android settings screen, so Protection is still open on return. */
    val onSystemScreen: () -> Unit = {},
)

/**
 * The Protection screen (finding P7). Grouped: the mode as a status line, the child's apps, extra
 * protection (each feature a card with its real state and one next step), and last, in coral, the actions
 * that weaken protection. Destructive actions ask in a dialog before they run: the old inline question
 * appeared below the last button, off the screen, so the button looked dead (user test 2, P4).
 */
@Composable
fun ProtectionScreen(ui: ProtectionUi, actions: ProtectionActions) {
    var pending by rememberSaveable { mutableStateOf<Pending?>(null) }
    val guardian = ui.mode == Mode.Guardian
    val test = ui.mode == Mode.Test
    val removal = ui.removal
    val scroll = rememberScrollState()
    // The countdown appears at the top of the page: bring it into view when the wait starts or is cancelled.
    // Only a real change counts: a rotation runs this effect again with the same value, and the page jumped
    // to the top (phone test of 0.6.10).
    val waiting = removal != RemovalStatus.NotStarted
    var shownWaiting by rememberSaveable { mutableStateOf(waiting) }
    LaunchedEffect(waiting) {
        if (waiting == shownWaiting) return@LaunchedEffect
        shownWaiting = waiting
        scroll.animateScrollTo(0)
    }
    // The same frame as the other pages (PageFrame): the arrow stays, the title scrolls away with the cards. A fixed
    // title cut the cards off under it in mid-line (phone test of the Nocturne build).
    ScreenFrame(top = false) {
        val title = stringResource(R.string.protection_title)
        com.ruwano.launcher.ui.PageBackBar(actions.onBack, title, com.ruwano.launcher.ui.titleScrolledAway(scroll))
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            com.ruwano.launcher.ui.PageTitle(title)
            // First the mode, in words: who changes protection and how (a PIN, or a wait). Then what waits or needs a
            // look, then what protects the phone, then changing the mode or turning it off (owner's review).
            ModeCard(ui, actions)
            if (test) MakeItReal(ui, actions)
            PendingChanges()
            when (removal) {
                RemovalStatus.NotStarted -> Unit
                is RemovalStatus.Counting -> {
                    Spacer(Modifier.height(8.dp))
                    com.ruwano.launcher.ui.StatusNote(
                        stringResource(R.string.protection_counting, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(removal.remainingMs))),
                        RuwanoAmber,
                        Modifier.padding(vertical = 6.dp),
                    )
                    ActionButton(stringResource(R.string.protection_cancel_off), enabled = !ui.saving, onClick = actions.onCancelTurnOff)
                }
                RemovalStatus.Eligible -> {
                    Spacer(Modifier.height(8.dp))
                    com.ruwano.launcher.ui.StatusNote(stringResource(R.string.protection_eligible), RuwanoAmber, Modifier.padding(vertical = 6.dp))
                    // Ends all protection: asks first, like every other action in coral here.
                    ActionButton(stringResource(R.string.finish_confirm), enabled = !ui.saving, danger = true) { pending = Pending.Finish }
                    // The guardian is behind the PIN here, so the wait can be called off in child mode too.
                    ActionButton(stringResource(R.string.keep_protection), enabled = !ui.saving, onClick = actions.onCancelTurnOff)
                }
            }

            StatusChecks(actions)

            val removalFree = removal == RemovalStatus.NotStarted
            if (guardian) {
                ListRow(stringResource(R.string.protection_approved), stringResource(R.string.protection_approved_hint), actions.onApproved)
                // What happened to protection while the guardian was away: the filter going off, a wrong PIN.
                // Since the guardian last opened it: how many new lines, and how many need a look (benchmark, 2026-12-14).
                val activityContext = LocalContext.current
                LaunchedEffect(Unit) { com.ruwano.launcher.data.ActivityStore.load(activityContext) }
                val activityEvents by com.ruwano.launcher.data.ActivityStore.events.collectAsStateWithLifecycle()
                val activityUnseen by com.ruwano.launcher.data.ActivityStore.unseen.collectAsStateWithLifecycle()
                val since = com.ruwano.launcher.core.ActivityLog.sinceLastLook(activityEvents.orEmpty(), activityUnseen)
                ListRow(
                    stringResource(R.string.activity_title),
                    activitySinceText(since) ?: stringResource(R.string.activity_row_hint),
                    actions.onActivity,
                    summaryColor = if (since.needsLook > 0) RuwanoAmber else RuwanoMuted,
                )
            }

            StrongLayerSection(
                guardian = guardian,
                guardWorking = ui.guardOn == true,
                guardChecking = ui.guardOn == null,
                onSystemScreen = actions.onSystemScreen,
                pictures = {
                    // The cover's switch and choices, in every mode: every protection lives on this page. In child
                    // mode it is behind the PIN.
                    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp)) {
                        com.ruwano.launcher.ui.launcher.CoverSection(onSystemScreen = actions.onSystemScreen)
                    }
                    // Guardian mode: quiet notifications are turned off here, behind the PIN (Settings sends the guardian here).
                    if (guardian) {
                        com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp)) {
                            com.ruwano.launcher.ui.launcher.QuietNotificationsRow()
                        }
                    }
                },
            )

            BreakSection(ui.mode)

            BedtimeSection()

            NoteSection(guardian)

            JournalLockSection()

            if (removalFree) {
                SectionTitle(stringResource(R.string.protection_group_danger))
                // The button says what it does in this mode: at once in the trial, otherwise after the wait set at setup.
                val turnOffLabel = if (test) {
                    stringResource(R.string.protection_turn_off)
                } else {
                    stringResource(R.string.protection_turn_off_after, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(ui.delayMs)))
                }
                ActionButton(turnOffLabel, enabled = !ui.saving, danger = true) { pending = Pending.TurnOff }
            }

            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                SaveFailedNote()
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    pending?.let { which ->
        val toGuardian = which == Pending.Guardian
        val finish = which == Pending.Finish
        com.ruwano.launcher.ui.DecisionDialog(
            title = stringResource(
                when {
                    toGuardian -> R.string.protection_to_guardian
                    else -> R.string.finish_title
                },
            ),
            confirmLabel = stringResource(
                when {
                    finish -> R.string.finish_confirm
                    toGuardian -> R.string.confirm_to_guardian_go
                    test -> R.string.confirm_turn_off_now
                    else -> R.string.confirm_start_wait
                },
            ),
            onConfirm = {
                pending = null
                when {
                    finish -> actions.onFinish()
                    toGuardian -> actions.onSwitchToGuardian()
                    else -> actions.onTurnOff()
                }
            },
            dismissLabel = stringResource(if (toGuardian) R.string.confirm_dont_switch else R.string.confirm_keep_on),
            onDismiss = { pending = null },
            danger = true,
            confirmEnabled = !ui.saving,
        ) {
            com.ruwano.launcher.ui.DialogText(
                when {
                    finish -> stringResource(R.string.finish_body)
                    // The new PIN is chosen on the next screen; waits that were running are called off.
                    toGuardian -> stringResource(R.string.confirm_to_guardian)
                    test -> stringResource(R.string.confirm_turn_off_test)
                    // With a Guardian: the full stop waits.
                    else -> stringResource(
                        R.string.confirm_turn_off,
                        com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(ui.delayMs)),
                    )
                },
            )
        }
    }
}

/**
 * The mode and what it means, at the top of the page: its name, then who can turn protection down and how. A PIN
 * exists only when protecting a child, so the PIN's button lives here too (owner's review: "where is the PIN?").
 */
@Composable
private fun ModeCard(ui: ProtectionUi, actions: ProtectionActions) {
    val (name, meaning) = when (ui.mode) {
        Mode.Guardian -> R.string.protection_mode_guardian to R.string.limits_short
        else -> R.string.protection_mode_test to R.string.test_mode_note
    }
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        Text(
            stringResource(name),
            style = MaterialTheme.typography.titleLarge,
            color = RuwanoWhite,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(meaning),
            style = MaterialTheme.typography.bodyMedium,
            color = if (ui.mode == Mode.Test) RuwanoAmber else RuwanoLightGray,
        )
        if (ui.mode == Mode.Guardian) {
            Spacer(Modifier.height(8.dp))
            ActionButton(stringResource(R.string.protection_change_pin), enabled = !ui.saving, onClick = actions.onChangePin)
        }
    }
}

/**
 * X-02: every pending loosening in one place, at the top of Protection: one line each, with Cancel. Cancelling
 * keeps protection on, so it is instant in every mode and needs no PIN.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PendingChanges() {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    // The clock is read again when a wait starts or ends: a card that appears at once must not read up to 30 s too long.
    val now by androidx.compose.runtime.produceState(
        com.ruwano.launcher.data.WaitClock.now(context),
        refresh, prefs.dnsOffAtMs, prefs.closeSharingOffAtMs, prefs.closeAiOffAtMs, prefs.bedtimePendingAtMs,
    ) {
        while (true) {
            value = com.ruwano.launcher.data.WaitClock.now(context)
            delay(30_000)
        }
    }
    val dnsAt = prefs.dnsOffAtMs
    val watcherAt = remember(refresh, now) { StrongLayer.watcherOffAt(context) }
    val shareAt = prefs.closeSharingOffAtMs
    val aiAt = prefs.closeAiOffAtMs
    val lines = buildList {
        if (dnsAt != null && dnsAt > now) add(Triple(R.string.pending_dns, dnsAt) { AppPrefsStore.update { it.cancelDnsOff() } })
        if (shareAt != null && shareAt > now) {
            add(Triple(R.string.pending_close_sharing, shareAt) { AppPrefsStore.update { it.copy(closeSharingOffAtMs = null) } })
        }
        if (aiAt != null && aiAt > now) add(Triple(R.string.pending_close_ai, aiAt) { AppPrefsStore.update { it.copy(closeAiOffAtMs = null) } })
        val bedAt = prefs.bedtimePendingAtMs
        if (bedAt != null && bedAt > now) add(Triple(R.string.pending_bedtime, bedAt) { AppPrefsStore.update { it.cancelBedtimePending() } })
        if (watcherAt != null && watcherAt > now) add(Triple(R.string.pending_watcher, watcherAt) { StrongLayer.cancelWatcherOff(context) })
        val coverAt = com.ruwano.launcher.data.screen.CoverSettingsStore.pendingAt(context)
        if (coverAt != null && coverAt > now) {
            add(Triple(R.string.pending_cover_options, coverAt) { com.ruwano.launcher.data.screen.CoverSettingsStore.cancelPending(context) })
        }
        val coverOffAt = com.ruwano.launcher.data.screen.CoverSettingsStore.offAt(context)
        if (coverOffAt != null && coverOffAt > now) {
            add(Triple(R.string.pending_cover_off, coverOffAt) { com.ruwano.launcher.data.screen.CoverSettingsStore.cancelOff(context) })
        }
        // Longer daily limits waiting for midnight; Cancel keeps every current limit.
        val limitAt = prefs.pendingLimit.values.map { it.atMs }.filter { it > now }.minOrNull()
        if (limitAt != null) {
            add(Triple(R.string.pending_limits, limitAt) { AppPrefsStore.update { it.copy(pendingLimit = emptyMap()) } })
        }
    }
    // A wait that ended asks once more: yes carries it out, no answer (or Keep) leaves protection as it was.
    val needsConfirm = remember(refresh, now) { com.ruwano.launcher.data.LooseningConfirm.awaiting(context) }
    if (lines.isEmpty() && !needsConfirm) return
    Spacer(Modifier.height(8.dp))
    com.ruwano.launcher.ui.RuwanoCard(padded = true) {
        if (needsConfirm) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.confirm_ready_body), RuwanoAmber)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        com.ruwano.launcher.data.LooseningConfirm.confirm(context)
                        com.ruwano.launcher.data.LooseningConfirm.settleAll(context)
                        refresh++
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.confirm_ready_yes), color = RuwanoCoral) }
                TextButton(
                    onClick = {
                        com.ruwano.launcher.data.LooseningWaits.drop(context)
                        com.ruwano.launcher.data.LooseningConfirm.refreshNotice(context)
                        refresh++
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.confirm_keep_on), color = RuwanoAccent) }
            }
            if (lines.isNotEmpty()) Spacer(Modifier.height(10.dp))
        }
        lines.forEachIndexed { i, (text, at, cancel) ->
            if (i > 0) Spacer(Modifier.height(10.dp))
            val line = stringResource(text, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(at - now)))
            com.ruwano.launcher.ui.StatusNote(line, RuwanoAmber)
            // TalkBack names the wait: "Keep it on" repeats under every line.
            val keepLabel = stringResource(R.string.a11y_action_for, stringResource(R.string.pending_cancel), line)
            TextButton(
                onClick = { cancel(); refresh++ },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = keepLabel },
            ) {
                Text(stringResource(R.string.pending_cancel), color = RuwanoAccent)
            }
        }
    }
}

/**
 * MD-02: the way out of Test mode: a PIN that someone else holds. Stricter, so instant.
 */
@Composable
private fun MakeItReal(ui: ProtectionUi, actions: ProtectionActions) {
    SectionTitle(stringResource(R.string.test_make_real))
    Text(stringResource(R.string.test_make_real_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
    Spacer(Modifier.height(8.dp))
    ActionButton(stringResource(R.string.test_make_real_pin), enabled = !ui.saving, primary = true, onClick = actions.onSwitchToGuardian)
}

/** "Turning off in 11h 5m": the state of a feature whose turn-off wait runs (P-02). */
@Composable
private fun turningOffIn(leftMs: Long): String = if (leftMs <= 0) {
    // The wait is over and asks for the person's confirmation: "in 1 min" read as a wait that never ended.
    stringResource(R.string.state_awaiting_confirm)
} else {
    stringResource(R.string.state_turning_off_in, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(leftMs)))
}

/** The journal's own lock lives with the other protections, so the person decides there who can open it. */
@Composable
private fun JournalLockSection() {
    val context = LocalContext.current
    if (!com.ruwano.launcher.ui.launcher.JournalLock.available(context)) return
    var locked by remember { mutableStateOf(com.ruwano.launcher.ui.launcher.JournalLock.on(context)) }
    // Turning the lock off asks for the phone's lock, like the counter's: otherwise anyone holding the phone could.
    val guarded = com.ruwano.launcher.ui.launcher.rememberPhoneLockGate(stringResource(R.string.journal_lock_off_title)) {
        com.ruwano.launcher.ui.launcher.JournalLock.on(it)
    }
    SectionTitle(stringResource(R.string.protection_group_journal))
    com.ruwano.launcher.ui.RuwanoCard {
        com.ruwano.launcher.ui.SwitchRow(
            label = stringResource(R.string.journal_lock),
            checked = locked,
            onCheckedChange = { on ->
                val apply = {
                    com.ruwano.launcher.ui.launcher.JournalLock.set(context, on)
                    locked = on
                }
                if (on) apply() else guarded(apply)
            },
            hint = stringResource(if (locked) R.string.journal_lock_hint_on else R.string.journal_lock_hint_off),
        )
        com.ruwano.launcher.ui.CardDivider()
        CounterLockRow()
    }
}

/** The day counter's lock. Turning it off asks for the phone's lock too, or anyone could turn it off first. */
@Composable
private fun CounterLockRow() {
    val context = LocalContext.current
    var locked by remember { mutableStateOf(com.ruwano.launcher.ui.launcher.CounterLock.on(context)) }
    val guarded = com.ruwano.launcher.ui.launcher.rememberPhoneLockGate(stringResource(R.string.counter_lock_title)) {
        com.ruwano.launcher.ui.launcher.CounterLock.on(it)
    }
    com.ruwano.launcher.ui.SwitchRow(
        label = stringResource(R.string.counter_lock),
        checked = locked,
        onCheckedChange = { on ->
            val apply = {
                com.ruwano.launcher.ui.launcher.CounterLock.set(context, on)
                locked = on
            }
            if (on) apply() else guarded(apply)
        },
        hint = stringResource(if (locked) R.string.counter_lock_hint_on else R.string.counter_lock_hint_off),
    )
}

@Composable
private fun SectionTitle(text: String) {
    com.ruwano.launcher.ui.SectionHeader(text)
}

/** A state, not a button: a round mark, then the words (P7, P11). The words say the state; the mark only echoes it. */
@Composable
private fun StatusLine(label: String, ok: Boolean?) {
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
private fun ActionButton(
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

/** A feature block on a card: title, its real state as a pill, a short plain description, then its steps. */
@Composable
private fun FeatureCard(title: String, state: String, ok: Boolean?, description: String, content: @Composable () -> Unit) {
    val color = when (ok) {
        true -> RuwanoGood
        false -> RuwanoAmber
        null -> RuwanoMuted
    }
    // A state of a word or two is a pill beside the title. A sentence (the filter going around Private DNS) is a
    // line of its own under the title: in the pill it took the whole row, squeezed the title to nothing and was
    // clipped by the pill's round ends (phone test of the Nocturne build).
    val short = state.length <= SHORT_STATE
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp), padded = true) {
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
        Text(description, style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted)
        if (!short) {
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
private fun StrongLayerSection(
    guardian: Boolean,
    guardWorking: Boolean,
    /** Right after a start the guard may still be connecting: neither on nor a fault yet. */
    guardChecking: Boolean = false,
    onSystemScreen: () -> Unit,
    pictures: @Composable () -> Unit,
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
    // Test mode: turning off is instant, so the buttons say so and promise no wait (P-09).
    val notAvailable = stringResource(R.string.screen_not_available)
    fun open(intents: List<android.content.Intent>) {
        onSystemScreen()
        if (!SystemScreens.open(context, intents)) {
            android.widget.Toast.makeText(context, notAvailable, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    SectionTitle(stringResource(R.string.protection_group_main))
    // The website filter. Turning it off is offered here only, behind the PIN in Guardian mode (P12).
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val dnsRunning by VpnStatus.running.collectAsStateWithLifecycle()
    val lookupsReach by VpnStatus.lookupsReachFilter.collectAsStateWithLifecycle()
    // Running, but the phone's lookups go around it: the same truth as Settings, never a green "Running".
    val bypassed = dnsRunning && lookupsReach == false
    // Running, but its lookups get no answer (a network that closes the filter service, or none at all): browsers open
    // nothing, and "Running" beside that sent the person looking elsewhere (council, 2026-12-23).
    val resolverReach by VpnStatus.resolverReachable.collectAsStateWithLifecycle()
    val unreachable = dnsRunning && resolverReach == false
    val enableDns = rememberDnsEnabler()
    val offAt = prefs.dnsOffAtMs
    val watcherOffAt = remember(refresh) { StrongLayer.watcherOffAt(context) }
    // Ticks while a turn-off wait runs, so the time left counts down and the wait ends on this page.
    val now by androidx.compose.runtime.produceState(com.ruwano.launcher.data.WaitClock.now(context), offAt, watcherOffAt) {
        while (true) {
            value = com.ruwano.launcher.data.WaitClock.now(context)
            com.ruwano.launcher.ui.settleDnsOff(context)
            com.ruwano.launcher.data.screen.CoverSettingsStore.settle(context)
            if (StrongLayer.settleWatcherOff(context)) refresh++
            kotlinx.coroutines.delay(30_000)
        }
    }
    FeatureCard(
        title = stringResource(R.string.dns_filter_title),
        state = when {
            !prefs.dnsEnabled -> off
            // P-02: a pending turn-off is the state, not a footnote under "On".
            offAt != null -> turningOffIn(offAt - now)
            bypassed -> stringResource(R.string.dns_filter_private_dns)
            unreachable -> stringResource(R.string.dns_filter_unreachable)
            // Running, but the check could not answer (no connection yet): not "Running" and not a fault.
            dnsRunning && lookupsReach == null -> stringResource(R.string.dns_filter_unchecked)
            dnsRunning -> stringResource(R.string.dns_filter_running)
            else -> stringResource(R.string.dns_filter_not_running)
        },
        ok = when {
            !prefs.dnsEnabled -> null
            unreachable -> false
            dnsRunning && lookupsReach == null -> null
            else -> dnsRunning && !bypassed && offAt == null
        },
        description = stringResource(R.string.dns_filter_subtitle),
    ) {
        FilterAppsRow()
        if (!prefs.dnsEnabled || !dnsRunning) {
            ActionButton(stringResource(R.string.fix_vpn), true, primary = prefs.dnsEnabled, onClick = enableDns)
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
                else -> ActionButton(stringResource(R.string.cancel_turning_off), true, primary = true) {
                    AppPrefsStore.update { it.cancelDnsOff() }
                }
            }
        }
    }

    SectionTitle(stringResource(R.string.closed_group))
    ClosedChoices()

    SectionTitle(stringResource(R.string.protection_group_pictures))
    pictures()

    SectionTitle(stringResource(R.string.strong_title))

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
            ActionButton(stringResource(R.string.strong_open_accessibility), true, primary = true) {
                // The Settings guard closes this Android screen for everyone but the PIN holder: a short window.
                GuardState.pass.grant(GuardPass.Kind.Accessibility, GuardPass.ACCESSIBILITY_MS)
                open(SystemScreens.accessibility())
            }
        } else if (!guardOn) {
            ActionButton(stringResource(R.string.strong_turn_on_guard), true, primary = guardian) { showGuardDisclosure = true }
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
                        ActionButton(stringResource(R.string.strong_turn_on_watcher), true, primary = true) { StrongLayer.startWatcher(context); refresh++ }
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
                        else -> ActionButton(stringResource(R.string.cancel_turning_off), true, primary = true) {
                            StrongLayer.cancelWatcherOff(context)
                            refresh++
                        }
                    }
                } else {
                    ActionButton(stringResource(R.string.strong_turn_on_watcher), true, primary = guardian) { StrongLayer.startWatcher(context); refresh++ }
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
        // Says exactly what the guard covers in this mode; Android settings screens in child mode only.
        com.ruwano.launcher.ui.DecisionDialog(
            title = stringResource(R.string.strong_guard_disclosure_title),
            confirmLabel = stringResource(R.string.strong_guard_continue),
            onConfirm = {
                showGuardDisclosure = false
                GuardState.pass.grant(GuardPass.Kind.Accessibility, GuardPass.ACCESSIBILITY_MS)
                open(SystemScreens.accessibility())
            },
            dismissLabel = stringResource(R.string.strong_guard_cancel),
            onDismiss = { showGuardDisclosure = false },
        ) {
            com.ruwano.launcher.ui.DialogText(
                stringResource(if (guardian) R.string.strong_guard_disclosure_guardian else R.string.strong_guard_disclosure_self),
            )
        }
    }
}

/**
 * What else stays closed, as two switches. The apps where adult content is shared are on by default for everyone; in
 * child mode this page needs the PIN, so a child cannot turn them off. Neither needs a wait: the person who can change
 * this page is the one who may.
 */
@Composable
private fun ClosedChoices() {
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp), padded = true) {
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

/** P-07: the list as one row that opens it, with what it holds underneath. */
@Composable
private fun ListRow(title: String, summary: String, onOpen: () -> Unit, summaryColor: androidx.compose.ui.graphics.Color = RuwanoMuted) {
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpen)
                // The card's row inset, like every MenuRow and SwitchRow: at 20dp its words stood 2dp off theirs.
                .padding(horizontal = com.ruwano.launcher.ui.LocalRowInset.current, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = summaryColor)
            }
            com.ruwano.launcher.ui.RowChevron()
        }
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
private fun StatusChecks(actions: ProtectionActions) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val requestHome = com.ruwano.launcher.rememberHomeRoleRequest { refresh++ }
    val isHome = remember(refresh) { com.ruwano.launcher.AppRepository.isDefaultHome(context) }
    val batteryLimited = remember(refresh) {
        context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == false
    }
    // Ruwano's own alerts (the filter or the screen cover stopped, a wait ended): off in Android, nothing says so.
    val alertsOn = remember(refresh) { com.ruwano.launcher.data.alertsAllowed(context) }
    val guard = actions.guard
    SectionTitle(stringResource(R.string.status_title))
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

/** The line under a screen when saving did not work; TalkBack reads it when it appears. */
@Composable
internal fun SaveFailedNote() {
    Text(
        stringResource(R.string.save_failed),
        style = MaterialTheme.typography.bodyMedium,
        color = RuwanoCoral,
        modifier = Modifier.spokenWhenShown(),
    )
}

/** Unicode direction marks and embeddings, which a locale's date pattern may carry. */
private val BIDI_MARKS = setOf('\u200E', '\u200F', '\u061C', '\u202A', '\u202B', '\u202C', '\u202D', '\u202E', '\u2066', '\u2067', '\u2068', '\u2069')

private const val SECONDS_PER_MINUTE = 60L
private const val MS_PER_SECOND = 1000L

/** "3 new since you last looked. 1 needs a look", or null when nothing is new. */
@Composable
internal fun activitySinceText(since: com.ruwano.launcher.core.SinceLastLook): String? {
    if (since.total == 0) return null
    val new = androidx.compose.ui.res.pluralStringResource(R.plurals.activity_new, since.total, since.total)
    if (since.needsLook == 0) return new
    return new + ". " + androidx.compose.ui.res.pluralStringResource(R.plurals.activity_needs_look, since.needsLook, since.needsLook)
}
