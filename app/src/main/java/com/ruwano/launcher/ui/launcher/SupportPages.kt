package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.CardTitle
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace16
import com.ruwano.launcher.ui.RuwanoSpace24
import com.ruwano.launcher.ui.RuwanoSpace4
import com.ruwano.launcher.ui.RuwanoSpace8
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.TonalButton
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.protection.PageRow
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.spokenWhenShown
import java.util.Date

@Composable
fun SupportPage(
    prefs: AppPrefs,
    nowMs: Long,
    onStepAway: (Int) -> Unit,
    onStartCounter: () -> Unit,
    onBack: () -> Unit,
    onJournal: () -> Unit = {},
    onReminder: (Boolean) -> Unit = {},
    onSetback: (Setback) -> Unit = {},
    onCounterFrom: (Long) -> Unit = {},
    /**
     * A break or bedtime is running and this page is Home: the countdown is drawn at the top instead of the page title,
     * a new break is not offered, and the trusted person can be called but not messaged (WhatsApp is closed meanwhile).
     */
    bedtime: (@Composable ColumnScope.() -> Unit)? = null,
    /**
     * During a break or bedtime only: the mode's quiet way out (the guardian's PIN, or the trial's settings or end of the
     * break), last on the page, so breathing stays the clear first step.
     */
    bedtimeLink: String? = null,
    /** What [bedtimeLink] does: opens Protection (behind the PIN in Guardian mode), or ends the trial's break. */
    onBedtimeLink: () -> Unit = {},
    /** [bedtimeLink] does something here (ends the break): a button. Otherwise it opens a page: words and an arrow. */
    bedtimeLinkActs: Boolean = false,
    /**
     * During a break or bedtime: opens the emergency dialer. The phone app is closed then, and a phone with no screen
     * lock has no Emergency call on its lock screen (council review).
     */
    onEmergency: (() -> Unit)? = null,
    /** Just before the trusted person's number opens in the phone app. */
    onTrustedCall: () -> Unit = {},
    /** Opens the trusted person's WhatsApp under WhatsApp's own rules (paused, hidden, approved). */
    onOpenShortcut: ((android.content.Intent, Int?) -> Unit)? = null,
    /** The trial: a break ends in one tap there, so the page does not say it cannot. */
    breakEndsEarly: Boolean = false,
    /** Opens the Protection page from the break's question, when a break would hold only Ruwano's Home ([ReachNote]). */
    onProtection: (() -> Unit)? = null,
) {
    var breathing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The daily line moved out of the app (owner, 2026-12-02): a reminder still on from an older version is stopped.
    LaunchedEffect(prefs.dailyReminder) { if (prefs.dailyReminder) onReminder(false) }
    val openJournal = rememberJournalOpener(onJournal)
    val scroll = rememberScrollState()
    var counterOpen by rememberSaveable { mutableStateOf(false) }
    // A break or bedtime that starts here makes this page Home: it does not come back to the counter afterwards.
    LaunchedEffect(bedtime != null) { if (bedtime != null) counterOpen = false }
    if (counterOpen && bedtime == null) {
        androidx.activity.compose.BackHandler { counterOpen = false }
        PageFrame(stringResource(R.string.counter_title), { counterOpen = false }) {
            CounterCard(prefs, nowMs, onStartCounter, onSetback, onCounterFrom, readOnly = false)
        }
        return
    }
    if (breathing) com.ruwano.launcher.ui.BreathingDialog(onDismiss = { breathing = false }, nextStep = bedtime == null)
    // SU-04: a break cannot be ended early, so it is confirmed first, with its length and what still opens.
    var awayAsk by remember { mutableStateOf<Int?>(null) }
    // Asks the trusted card to open the contact picker, from the break's confirm dialog.
    var pickTrusted by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    awayAsk?.let { m ->
        com.ruwano.launcher.ui.DecisionDialog(
            title = stringResource(R.string.away_confirm_title, quantityString(R.plurals.away_minutes, m.toLong())),
            confirmLabel = stringResource(R.string.away_confirm_start),
            onConfirm = {
                awayAsk = null
                onStepAway(m)
            },
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = { awayAsk = null },
        ) {
            androidx.compose.foundation.layout.Column {
                com.ruwano.launcher.ui.DialogText(stringResource(if (breakEndsEarly) R.string.away_confirm_body_trial else R.string.away_confirm_body))
                ReachNote(Modifier.padding(top = RuwanoSpace12), onProtection = onProtection)
                // No one to call yet: said before the break, not found out inside it, where contacts are closed too.
                // The person may choose now or start anyway (owner, 2026-12-11).
                if (!trustedChosen(androidx.compose.ui.platform.LocalContext.current)) {
                    com.ruwano.launcher.ui.StatusNote(
                        stringResource(R.string.away_no_trusted),
                        com.ruwano.launcher.ui.StatusKind.Neutral,
                        Modifier.padding(top = RuwanoSpace12),
                    )
                    com.ruwano.launcher.ui.ArrowAction(stringResource(R.string.away_choose_trusted), {
                        awayAsk = null
                        pickTrusted++
                    })
                }
            }
        }
    }
    val body: @Composable ColumnScope.() -> Unit = {
        bedtime?.invoke(this)
        // In a hard moment the lightest help comes first, then the one that asks for more: breathe, someone you
        // trust, a break from the phone. Progress and the daily habits follow (owner's review).
        // The label only under the countdown of a break or bedtime: right under the page's own title it said nothing.
        if (bedtime != null) com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.support_now), first = true)
        // First why, then the one thing to do (owner, 2026-12-24). Not in a break or bedtime: the page is Home then, in sight
        // of anyone for hours, and at night the place to go is bed.
        if (bedtime == null) {
            com.ruwano.launcher.ui.protection.NoteOnPage(byGuardian = false, Modifier.padding(bottom = RuwanoSpace16))
            com.ruwano.launcher.ui.protection.NoteOnPage(byGuardian = true, Modifier.padding(bottom = RuwanoSpace16))
            Text(
                stringResource(R.string.hard_moment_step),
                Modifier.padding(bottom = RuwanoSpace16),
                style = MaterialTheme.typography.titleLarge,
                color = RuwanoTextPrimary,
            )
        }
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.breathe_title))
            Text(stringResource(R.string.breathe_intro), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
            Spacer(Modifier.height(RuwanoSpace12))
            PrimaryButton(stringResource(R.string.breathe_open), { breathing = true })
        }
        Gap()
        // SU-03: the tip "contact someone you trust" as a button.
        TrustedContactCard(callOnly = bedtime != null, beforeCall = onTrustedCall, onOpenApp = onOpenShortcut, pickRequest = pickTrusted)
        if (bedtime == null) {
            Gap()
            RuwanoCard(padded = true) {
                CardTitle(stringResource(R.string.away_title))
                Text(
                    stringResource(if (breakEndsEarly) R.string.away_body_trial else R.string.away_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RuwanoTextSecondary,
                )
                Spacer(Modifier.height(RuwanoSpace12))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RuwanoSpace8)) {
                    AppPrefs.STEP_AWAY_MINUTES.forEach { m ->
                        // TalkBack hears the whole word: the short label ("15 min", Arabic "15 د") was read as letters.
                        val spoken = quantityString(R.plurals.away_minutes, m.toLong())
                        TonalButton(
                            quantityString(R.plurals.away_minutes_short, m.toLong()),
                            { awayAsk = m },
                            Modifier.weight(1f).semantics { contentDescription = spoken },
                            compact = true,
                        )
                    }
                }
            }
        }
        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.support_progress))
        if (bedtime == null) {
            // Rows that open a page, as on Protection: the help of the moment is what this page is for, and the count and
            // the journal pushed it off the screen (owner, 2026-12-24).
            RuwanoCard {
                val days = prefs.counterDays(nowMs)
                PageRow(
                    stringResource(R.string.counter_title),
                    if (days == null) stringResource(R.string.counter_none) else quantityString(R.plurals.counter_days, days),
                ) { counterOpen = true }
                com.ruwano.launcher.ui.CardDivider()
                PageRow(stringResource(R.string.journal_title), stringResource(R.string.journal_note), onOpen = openJournal)
            }
        } else {
            // Home for now, with nowhere else to go: the count is here to read.
            CounterCard(prefs, nowMs, onStartCounter, onSetback, onCounterFrom, readOnly = true)
            Gap()
            RuwanoCard {
                PageRow(stringResource(R.string.journal_title), stringResource(R.string.journal_note), onOpen = openJournal)
            }
        }
        // No "Just for today" card (owner's choice): a promise that changed nothing and was gone at midnight. The day
        // counter and the journal carry the same idea and keep it. The page itself is now called "Just for today".
        // Three ranks, not two equal violet links (owner's review, 2026-12-13): breathing is the one filled button, an
        // emergency call is a real button with a phone mark (found at once, never a line of text), and the guardian's
        // unlock stays the quiet way out under it.
        if (bedtime != null && onEmergency != null) {
            Spacer(Modifier.height(RuwanoSpace24))
            TonalButton(stringResource(R.string.emergency_call), onEmergency, icon = Icons.Filled.Call)
        }
        if (bedtime != null && bedtimeLink != null) {
            val centered = Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally)
            if (bedtimeLinkActs) {
                // Far enough from the emergency call that a hurried thumb does not end the break instead.
                Spacer(Modifier.height(RuwanoSpace24))
                com.ruwano.launcher.ui.SmallButton(bedtimeLink, onBedtimeLink, centered)
            } else {
                Spacer(Modifier.height(if (onEmergency != null) RuwanoSpace8 else RuwanoSpace16))
                com.ruwano.launcher.ui.ArrowAction(bedtimeLink, onBedtimeLink, centered)
            }
        }
    }
    if (bedtime == null) {
        PageFrame(stringResource(R.string.settings_support), onBack, scroll = scroll, content = body)
    } else {
        // No back arrow: during bedtime this page is Home, and there is nowhere else to go.
        Column(Modifier.fillMaxSize().pageBody().verticalScroll(scroll), content = body)
    }
}

/**
 * The day counter: the count, what lies ahead, and what can be logged.
 *
 * @param readOnly a break or bedtime is running: only starting the count is offered.
 */
@Composable
private fun CounterCard(
    prefs: AppPrefs,
    nowMs: Long,
    onStartCounter: () -> Unit,
    onSetback: (Setback) -> Unit,
    onCounterFrom: (Long) -> Unit,
    readOnly: Boolean,
) {
    // What was last logged this visit, for one line of encouragement under the count.
    var logged by rememberSaveable { mutableStateOf<Setback?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var confirmReversal by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    // Changes to the count go through the phone's own lock when the counter lock is on (like the journal's).
    val guarded = rememberPhoneLockGate(stringResource(R.string.counter_lock_title)) { CounterLock.on(it) }
    if (pickDay) PastDayDialog(nowMs, prefs.counterStart, onPick = { pickDay = false; onCounterFrom(it) }, onDismiss = { pickDay = false })
    RuwanoCard(padded = true) {
        // On its own page the page's title is the name.
        if (readOnly) CardTitle(stringResource(R.string.counter_title))
        val days = prefs.counterDays(nowMs)
        // The count is the card's headline, in white: the accent is kept for what can be tapped, and a violet number
        // read as a link (owner's review, 2026-12-03).
        Text(
            if (days == null) stringResource(R.string.counter_none) else quantityString(R.plurals.counter_days, days),
            style = if (days == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.displaySmall,
            color = if (days == null) RuwanoTextSecondary else RuwanoTextPrimary,
        )
        CounterLines(prefs, nowMs)
        // What was just logged is a status line, not a link: a mark and plain text.
        // Read out when it appears: the buttons that logged it are gone, so TalkBack had nothing to say.
        logged?.let {
            com.ruwano.launcher.ui.StatusNote(
                stringResource(it.done),
                com.ruwano.launcher.ui.StatusKind.Neutral,
                Modifier.padding(top = RuwanoSpace4).spokenWhenShown(),
            )
        }
        Text(
            stringResource(R.string.counter_note),
            style = MaterialTheme.typography.bodySmall,
            color = RuwanoTextSecondary,
            modifier = Modifier.padding(top = RuwanoSpace8),
        )
        // During bedtime the count is to read, not to change (owner's review, 2026-12-11): a setback or another
        // start day can be logged in the morning, and a "Log a setback" button under the count at night is a cue
        // to the very thing the night is guarding against. Only starting the count stays: it is a commitment.
        if (days == null || !readOnly) Spacer(Modifier.height(RuwanoSpace12))
        when {
            // One main way to start, and the rarer one under it (owner's review, 2026-12-03): two equal buttons
            // side by side said both mattered the same. The yellow button, and a small one under it.
            days == null -> {
                PrimaryButton(stringResource(R.string.counter_start), onStartCounter)
                if (!readOnly) {
                    com.ruwano.launcher.ui.SmallButton(
                        stringResource(R.string.counter_from_past),
                        { guarded { pickDay = true } },
                        Modifier.padding(top = RuwanoSpace12),
                    )
                }
            }
            readOnly -> Unit
            confirmReversal -> {
                // Coral: starting over removes the count, like every step that removes something.
                com.ruwano.launcher.ui.ConfirmInPlace(
                    stringResource(R.string.counter_reset_confirm),
                    stringResource(R.string.counter_reset_yes),
                    onConfirm = { confirmReversal = false; choosing = false; logged = Setback.REVERSAL; onSetback(Setback.REVERSAL) },
                    keepLabel = stringResource(R.string.counter_reset_no),
                    onKeep = { confirmReversal = false },
                )
            }
            choosing -> {
                // Lightest first: a slip keeps the count, a relapse wins it back, a reversal starts over.
                Setback.entries.forEach { kind ->
                    TonalButton(stringResource(kind.label), {
                        if (kind == Setback.REVERSAL) {
                            confirmReversal = true
                        } else {
                            choosing = false
                            logged = kind
                            onSetback(kind)
                        }
                    })
                    Text(
                        stringResource(kind.hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = RuwanoTextSecondary,
                        modifier = Modifier.padding(top = RuwanoSpace4, bottom = RuwanoSpace12),
                    )
                }
                TonalButton(stringResource(R.string.counter_reset_no), { choosing = false })
            }
            // Logging what happened is the everyday action; moving the start day is rare, so its button is small.
            else -> {
                TonalButton(stringResource(R.string.setback_log), { guarded { logged = null; choosing = true } })
                com.ruwano.launcher.ui.SmallButton(
                    stringResource(R.string.counter_change_start),
                    { guarded { pickDay = true } },
                    Modifier.padding(top = RuwanoSpace12),
                )
            }
        }
    }
}

/** The lines under the count: all the days so far; the next stop, or what is won back; the best run when no total shows. */
@Composable
private fun CounterLines(prefs: AppPrefs, nowMs: Long) {
    val days = prefs.counterDays(nowMs)
    // Right under the count: after a setback, what is not lost comes before what lies ahead (owner, 2026-12-23).
    val all = prefs.allDays(nowMs) ?: 0
    val showAll = prefs.earlierDays > 0 && all > (days ?: 0)
    if (showAll) {
        Text(
            stringResource(R.string.counter_all, quantityString(R.plurals.counter_days, all)),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoTextSecondary,
        )
    }
    // What is near, not only how far it is: "19 days" alone gave nothing to head for (12 of 26 other apps show it,
    // 2026-12-23). Not while days are won back: the count then goes faster than one a day.
    if (days != null && !prefs.recovering(nowMs)) {
        val stop = com.ruwano.launcher.core.CounterStops.next(days)
        val stopText = quantityString(R.plurals.counter_days, stop)
        Text(
            stringResource(if (days == 0L) R.string.counter_first_stop else R.string.counter_next_stop, stopText),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoTextSecondary,
        )
    }
    val best = prefs.bestDays(nowMs)
    // The best run only when it says something new: "Best: 2 days" under "2 days" repeated the count. Nor beside all the
    // days so far, which are never fewer.
    if (!showAll && best > (days ?: 0)) {
        Text(
            stringResource(R.string.counter_best, quantityString(R.plurals.counter_days, best)),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoTextSecondary,
        )
    }
    if (prefs.recovering(nowMs)) {
        Text(
            stringResource(R.string.counter_recovering, quantityString(R.plurals.counter_days, prefs.recoverTo)),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoTextSecondary,
        )
    }
}

/** What happened, from lightest to heaviest. Each changes the day counter differently (see [AppPrefs]). */
enum class Setback(val label: Int, val hint: Int, val done: Int) {
    SLIP(R.string.setback_slip, R.string.setback_slip_hint, R.string.setback_slip_done),
    RELAPSE(R.string.setback_relapse, R.string.setback_relapse_hint, R.string.setback_relapse_done),
    REVERSAL(R.string.setback_reversal, R.string.setback_reversal_hint, R.string.counter_restarted),
}

/** A day picker that offers only today and days before it. Returns the start of the chosen local day. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PastDayDialog(nowMs: Long, currentStartMs: Long?, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    val zone = java.time.ZoneId.systemDefault()

    // The picker works in UTC midnights: a local date is shown as the UTC midnight of that date.
    fun asPicker(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay() * 86_400_000L
    val today = remember(nowMs) { asPicker(nowMs) }
    // The day the counter counts from now, so confirming without a change changes nothing (it used to reset to 0).
    val current = remember(currentStartMs) { currentStartMs?.let(::asPicker) }
    val state = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = current ?: today,
        yearRange = (java.time.LocalDate.now(zone).year - MAX_YEARS_BACK)..java.time.LocalDate.now(zone).year,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today
        },
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            com.ruwano.launcher.ui.DialogScrim()
            // One row with equal shares, whatever the words: Material's two slots stack them when they are long.
            // The dialog itself leaves 6dp at the end: with 12dp at the start both sides are 12dp.
            Row(
                Modifier.fillMaxWidth().padding(start = RuwanoSpace12, end = 6.dp, bottom = RuwanoSpace4),
                horizontalArrangement = Arrangement.spacedBy(RuwanoSpace12),
            ) {
                TonalButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
                PrimaryButton(stringResource(R.string.counter_from_pick), {
                    val utc = state.selectedDateMillis
                    if (utc == null || utc == current) {
                        onDismiss()
                    } else {
                        // The picker answers in UTC midnight; the counter counts from the local midnight of that day
                        // (the zone's own midnight, right also on a day the clocks change).
                        onPick(java.time.LocalDate.ofEpochDay(Math.floorDiv(utc, 86_400_000L)).atStartOfDay(zone).toInstant().toEpochMilli())
                    }
                }, Modifier.weight(1f))
            }
        },
    ) {
        androidx.compose.material3.DatePicker(state, title = {
            Text(stringResource(R.string.counter_from_title), Modifier.padding(start = RuwanoSpace24, top = RuwanoSpace16), color = RuwanoTextPrimary)
        })
    }
}

@Composable
private fun Gap() = Spacer(Modifier.height(RuwanoSpace12))

/**
 * The top of the Just for today page while a break ("Delay your decision") runs. It is the bedtime page exactly
 * (owner, 2026-12-11): every app is closed until the break ends, Phone and Camera too, and the activities under this
 * header are what the break offers: breathing, the trusted person's Call, the journal and the day count. A call that
 * comes in can be answered, and the lock screen's emergency call is Android's own and never covered.
 *
 * [untilMs] and [nowMs] are on the guarded clock: the end time shown is the phone's own clock plus what is left, so it
 * agrees with the countdown.
 */
@Composable
fun StepAwayHeader(untilMs: Long, nowMs: Long, lineIndex: Int? = null) {
    val context = LocalContext.current
    // Both clocks read now: [nowMs] can be up to a minute old, which put the end time a minute late (council review).
    val endsAt = System.currentTimeMillis() + (untilMs - com.ruwano.launcher.data.WaitClock.now(context))
    HeldHeader(
        title = stringResource(R.string.away_heading),
        leftMs = untilMs - nowMs,
        endText = DateFormat.getTimeFormat(context).format(Date(endsAt)),
        lineIndex = lineIndex,
    )
}

/**
 * The top of the Just for today page while bedtime runs. Every app is closed until then (owner, 2026-12-04), Phone,
 * Camera and Settings too: the activities under it are what the night offers, and the trusted person's Call is the
 * way to reach someone. A call that comes in can be answered, and the lock screen's emergency call is never covered.
 * No way to the hours up here: a link to loosen bedtime under "rest now" invited it at the weakest moment (owner's
 * review, 2026-12-11). The page's footer has the quiet way out where one is needed (LauncherScreen).
 *
 * @param endsAtMs and [nowMs] are on the calendar clock; [endText] is the plan's end time, already formatted.
 */
@Composable
fun BedtimeHeader(endsAtMs: Long, nowMs: Long, endText: String) {
    HeldHeader(title = stringResource(R.string.bedtime_heading), leftMs = endsAtMs - nowMs, endText = endText)
}

/**
 * What a break and bedtime both show at the top, so the two pages are the same page: what is happening, the time left
 * as the large element, when Ruwano opens again (one line that cannot break between the time and AM/PM), and one
 * line that encourages the person to keep going, a new one on each visit.
 */
@Composable
private fun HeldHeader(title: String, leftMs: Long, endText: String, lineIndex: Int? = null) {
    // One line per visit: kept through a rotation or a theme change, so it does not change while it is read. A design
    // shot passes [lineIndex] so its picture is the same each run.
    val picked = rememberSaveable { keepGoingLineIds.indices.random() }
    val line = keepGoingLineIds[(lineIndex ?: picked).coerceIn(keepGoingLineIds.indices)]
    Column(Modifier.fillMaxWidth().padding(top = RuwanoSpace24, bottom = RuwanoSpace8), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = RuwanoTextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(RuwanoSpace16))
        Text(
            timeLeftText(leftMs, standalone = true),
            style = MaterialTheme.typography.displayMedium,
            // White like the day count: a big violet number read as something to tap.
            color = RuwanoTextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(RuwanoSpace4))
        Text(
            stringResource(R.string.away_until, endText.replace(' ', NO_BREAK_SPACE)),
            style = MaterialTheme.typography.bodyLarge,
            color = RuwanoTextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(RuwanoSpace16))
        Text(
            stringResource(line),
            style = MaterialTheme.typography.bodyLarge,
            color = RuwanoTextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The lines that encourage the person to keep going, on the break and bedtime pages. Never shaming, and none says
 * "you chose this": in Guardian mode the person did not set the break's rules or the night's hours.
 */
private val keepGoingLineIds = listOf(R.string.keep_going_1, R.string.keep_going_2, R.string.keep_going_3, R.string.keep_going_4)

/** U+00A0, written as a number so no invisible character sits in the source. */
private val NO_BREAK_SPACE: Char = 0x00A0.toChar()

/** "2 h 5 min", "3 d 4 h" or "12 min", rounded up so a running pause never reads zero. */
@Composable
fun timeLeftText(ms: Long, standalone: Boolean = false): String =
    com.ruwano.launcher.ui.durationText(com.ruwano.launcher.core.DurationParts.timeLeft(ms), standalone)

/** How far back the start day of the counter can go. */
private const val MAX_YEARS_BACK = 50
