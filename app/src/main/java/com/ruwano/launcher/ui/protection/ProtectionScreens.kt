package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.PinError
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoSurfaceScreen
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.StatusKind
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.pin.DigitPad
import com.ruwano.launcher.ui.pin.PinDots
import com.ruwano.launcher.ui.pin.SecureWindow
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.spokenWhenShown

@Composable
private fun ScreenFrame(top: Boolean = true, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(RuwanoSurfaceScreen)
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
                com.ruwano.launcher.ui.StatusNote(
                    message,
                    StatusKind.Problem,
                    centered = true,
                    modifier = Modifier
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
                com.ruwano.launcher.ui.ArrowAction(
                    stringResource(R.string.prompt_forgot),
                    onForgot,
                    Modifier.align(Alignment.CenterHorizontally),
                    enabled = !ui.saving,
                )
            }
        }
        // Checking the PIN takes a moment on a slow phone: the same thin bar as setup says the tap was heard, instead of
        // a greyed OK and a silent wait.
        if (ui.saving) {
            androidx.compose.material3.LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                color = com.ruwano.launcher.ui.RuwanoProgressBar,
                trackColor = com.ruwano.launcher.ui.RuwanoProgressTrack,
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
                    StatusKind.Warning,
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
                Text(stringResource(R.string.forgot_started, endsAt), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
                Spacer(Modifier.height(16.dp))
                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.keep_protection), onKeep, enabled = !ui.saving)
            } else if (ui.removal == RemovalStatus.Eligible) {
                Text(stringResource(R.string.forgot_ready), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
            } else {
                Text(stringResource(R.string.forgot_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.forgot_limits), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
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
            Text(stringResource(R.string.finish_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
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
            Text(stringResource(R.string.protection_off_body), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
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

/** The pages behind the rows of [ProtectionScreen]. */
private enum class SubPage { Filter, Closed, Cover, Strong, Bedtime, Note, Locks, Checks, Mode, Notices }

/**
 * The Protection page: what works now and the one next step, what waits, then one row for each part. Each row says how its
 * part is, and opens a page of its own (owner, 2026-12-24: all of it on one page was five screens long). Destructive
 * actions ask in a dialog before they run: the old inline question appeared below the last button, off the screen, so
 * the button looked dead (user test 2, P4).
 */
@Composable
fun ProtectionScreen(ui: ProtectionUi, actions: ProtectionActions) {
    val test = ui.mode == Mode.Test
    var pending by rememberSaveable { mutableStateOf<Pending?>(null) }
    val removal = ui.removal
    val scroll = rememberScrollState()
    // Kept here, not as routes, so the PIN that opened Protection holds for these pages too.
    var open by rememberSaveable { mutableStateOf<SubPage?>(null) }
    // Phone checks opens the notifications page: Back goes back to the checks.
    var openedFrom by rememberSaveable { mutableStateOf<SubPage?>(null) }
    val back = {
        open = openedFrom
        openedFrom = null
    }
    // The countdown appears at the top of this page: bring it into view when the wait starts or is cancelled.
    // Only a real change counts: a rotation runs this effect again with the same value, and the page jumped
    // to the top (phone test of 0.6.10).
    val waiting = removal != RemovalStatus.NotStarted
    var shownWaiting by rememberSaveable { mutableStateOf(waiting) }
    LaunchedEffect(waiting) {
        if (waiting == shownWaiting) return@LaunchedEffect
        shownWaiting = waiting
        open = null
        openedFrom = null
        scroll.animateScrollTo(0)
    }
    val page = open
    if (page == null) {
        ProtectionIndex(ui, actions, scroll, onFinish = { pending = Pending.Finish }) { open = it }
    } else {
        androidx.activity.compose.BackHandler { back() }
        val toNotices = {
            openedFrom = page
            open = SubPage.Notices
        }
        SubPageContent(page, ui, actions, onPending = { pending = it }, onNotices = toNotices) { back() }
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

/** Protection's first page. */
@Composable
private fun ProtectionIndex(
    ui: ProtectionUi,
    actions: ProtectionActions,
    scroll: androidx.compose.foundation.ScrollState,
    onFinish: () -> Unit,
    onOpen: (SubPage) -> Unit,
) {
    val guardian = ui.mode == Mode.Guardian
    val facts = rememberSummaryFacts(guardian, actions.guard, ui.guardOn)
    PageColumn(stringResource(R.string.protection_title), actions.onBack, scroll) {
        SummaryCard(facts, actions.onEnableGuard, actions.onSystemScreen)
        RemovalNote(ui, actions, onFinish)
        BreakSection(ui.mode)
        if (guardian) GuardianRows(actions)

        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.protection_group_parts))
        com.ruwano.launcher.ui.RuwanoCard {
            FilterRow(facts.filterHasApps) { onOpen(SubPage.Filter) }
            com.ruwano.launcher.ui.CardDivider()
            com.ruwano.launcher.ui.launcher.CoverRow { onOpen(SubPage.Cover) }
            com.ruwano.launcher.ui.CardDivider()
            ClosedRow(facts) { onOpen(SubPage.Closed) }
            com.ruwano.launcher.ui.CardDivider()
            StrongRow(facts) { onOpen(SubPage.Strong) }
        }

        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.protection_group_daily))
        com.ruwano.launcher.ui.RuwanoCard {
            BedtimeRow { onOpen(SubPage.Bedtime) }
            com.ruwano.launcher.ui.CardDivider()
            NoteRow { onOpen(SubPage.Note) }
            if (com.ruwano.launcher.ui.launcher.JournalLock.available(LocalContext.current)) {
                com.ruwano.launcher.ui.CardDivider()
                LocksRow { onOpen(SubPage.Locks) }
            }
        }

        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.protection_group_phone))
        com.ruwano.launcher.ui.RuwanoCard {
            ChecksRow(actions.guard) { onOpen(SubPage.Checks) }
            com.ruwano.launcher.ui.CardDivider()
            ModeRow(ui.mode) { onOpen(SubPage.Mode) }
            // In the trial the page is in Settings, with the reminders.
            if (guardian) {
                com.ruwano.launcher.ui.CardDivider()
                com.ruwano.launcher.ui.launcher.MenuRow(stringResource(R.string.notices_title)) { onOpen(SubPage.Notices) }
            }
        }
        if (ui.saveFailed) {
            Spacer(Modifier.height(12.dp))
            SaveFailedNote()
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The page behind one row. */
@Composable
private fun SubPageContent(
    page: SubPage,
    ui: ProtectionUi,
    actions: ProtectionActions,
    onPending: (Pending) -> Unit,
    onNotices: () -> Unit,
    onBack: () -> Unit,
) {
    val guardian = ui.mode == Mode.Guardian
    if (page == SubPage.Cover) {
        ScreenFrame(top = false) { com.ruwano.launcher.ui.launcher.CoverPage(onSystemScreen = actions.onSystemScreen, onBack = onBack) }
        return
    }
    val title = when (page) {
        SubPage.Filter -> R.string.dns_filter_title
        SubPage.Closed -> R.string.closed_group
        SubPage.Cover -> R.string.cover_title
        SubPage.Strong -> R.string.strong_title
        SubPage.Bedtime -> R.string.bedtime_title
        SubPage.Note -> R.string.note_section
        SubPage.Locks -> R.string.protection_group_journal
        SubPage.Checks -> R.string.status_title
        SubPage.Mode -> modeRowTitle(ui.mode)
        SubPage.Notices -> R.string.notices_title
    }
    PageColumn(stringResource(title), onBack, rememberScrollState()) {
        when (page) {
            SubPage.Filter -> FilterSection(guardian)
            SubPage.Closed -> {
                ClosedChoices()
                // Guardian mode: quiet notifications are turned off here, behind the PIN (Settings sends the guardian here).
                if (guardian) {
                    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp)) { com.ruwano.launcher.ui.launcher.QuietNotificationsRow() }
                }
            }
            SubPage.Cover -> Unit
            SubPage.Strong -> StrongLayerSection(
                guardian = guardian,
                guardWorking = ui.guardOn == true,
                guardChecking = ui.guardOn == null,
                onSystemScreen = actions.onSystemScreen,
            )
            SubPage.Bedtime -> BedtimeSection()
            SubPage.Note -> NoteSection(guardian)
            SubPage.Locks -> LocksSection()
            SubPage.Checks -> StatusChecks(actions, onNotices)
            SubPage.Mode -> ModePage(ui, actions) { onPending(Pending.TurnOff) }
            SubPage.Notices -> com.ruwano.launcher.ui.launcher.NoticesContent(showReminders = !guardian, onSystemScreen = actions.onSystemScreen)
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The arrow stays, the title scrolls away with the cards, as on the other pages (PageFrame). */
@Composable
private fun PageColumn(
    title: String,
    onBack: () -> Unit,
    scroll: androidx.compose.foundation.ScrollState,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) = ScreenFrame(top = false) {
    com.ruwano.launcher.ui.PageBackBar(onBack, title, com.ruwano.launcher.ui.titleScrolledAway(scroll))
    Column(Modifier.weight(1f).verticalScroll(scroll)) {
        com.ruwano.launcher.ui.PageTitle(title)
        content()
    }
}

/** Turning all protection off: the time left and the way to stop it, or the last step when the wait is over. */
@Composable
private fun RemovalNote(ui: ProtectionUi, actions: ProtectionActions, onFinish: () -> Unit) {
    when (val removal = ui.removal) {
        RemovalStatus.NotStarted -> Unit
        is RemovalStatus.Counting -> {
            Spacer(Modifier.height(8.dp))
            com.ruwano.launcher.ui.StatusNote(
                stringResource(R.string.protection_counting, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(removal.remainingMs))),
                StatusKind.Warning,
                Modifier.padding(vertical = 6.dp),
            )
            ActionButton(stringResource(R.string.protection_cancel_off), enabled = !ui.saving, onClick = actions.onCancelTurnOff)
        }
        RemovalStatus.Eligible -> {
            Spacer(Modifier.height(8.dp))
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.protection_eligible), StatusKind.Warning, Modifier.padding(vertical = 6.dp))
            // Ends all protection: asks first, like every other action in coral here.
            ActionButton(stringResource(R.string.finish_confirm), enabled = !ui.saving, danger = true, onClick = onFinish)
            // The guardian is behind the PIN here, so the wait can be called off in child mode too.
            ActionButton(stringResource(R.string.keep_protection), enabled = !ui.saving, onClick = actions.onCancelTurnOff)
        }
    }
}

/** The line under a screen when saving did not work; TalkBack reads it when it appears. */
@Composable
internal fun SaveFailedNote() {
    com.ruwano.launcher.ui.StatusNote(stringResource(R.string.save_failed), StatusKind.Problem, Modifier.spokenWhenShown())
}

/** Unicode direction marks and embeddings, which a locale's date pattern may carry. */
private val BIDI_MARKS = setOf('\u200E', '\u200F', '\u061C', '\u202A', '\u202B', '\u202C', '\u202D', '\u202E', '\u2066', '\u2067', '\u2068', '\u2069')

private const val SECONDS_PER_MINUTE = 60L
private const val MS_PER_SECOND = 1000L
