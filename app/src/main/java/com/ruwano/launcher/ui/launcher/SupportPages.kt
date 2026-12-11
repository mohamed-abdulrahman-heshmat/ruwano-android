package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.CameraOutlined
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.TextAction
import com.ruwano.launcher.ui.TonalButton
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.quantityString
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
    /** During bedtime only: the way to the hours, last on the page and quiet, so breathing stays the clear first step. */
    bedtimeFooter: (@Composable ColumnScope.() -> Unit)? = null,
    /** Just before the trusted person's number opens in the phone app. */
    onTrustedCall: () -> Unit = {},
    /** Opens the trusted person's WhatsApp under WhatsApp's own rules (paused, hidden, approved). */
    onOpenShortcut: ((android.content.Intent, Int?) -> Unit)? = null,
) {
    // What was last logged this visit, for one line of encouragement under the count.
    var logged by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Setback?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var confirmReversal by remember { mutableStateOf(false) }
    var pickDay by remember { mutableStateOf(false) }
    var breathing by remember { mutableStateOf(false) }
    // Changes to the count go through the phone's own lock when the counter lock is on (like the journal's).
    val guarded = rememberPhoneLockGate(stringResource(R.string.counter_lock_title)) { CounterLock.on(it) }
    // The daily line moved out of the app (owner, 2026-12-02): a reminder still on from an older version is stopped.
    LaunchedEffect(prefs.dailyReminder) { if (prefs.dailyReminder) onReminder(false) }
    if (pickDay) PastDayDialog(nowMs, prefs.counterStart, onPick = { pickDay = false; onCounterFrom(it) }, onDismiss = { pickDay = false })
    if (breathing) com.ruwano.launcher.ui.BreathingDialog(onDismiss = { breathing = false })
    // SU-04: a break cannot be ended early, so it is confirmed first, with its length and what still opens.
    var awayAsk by remember { mutableStateOf<Int?>(null) }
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
        ) { com.ruwano.launcher.ui.DialogText(stringResource(R.string.away_confirm_body)) }
    }
    val body: @Composable ColumnScope.() -> Unit = {
        bedtime?.invoke(this)
        // In a hard moment the lightest help comes first, then the one that asks for more: breathe, someone you
        // trust, a break from the phone. Progress and the daily habits follow (owner's review).
        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.support_now), first = true)
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.breathe_title))
            Text(stringResource(R.string.breathe_intro), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            Spacer(Modifier.height(12.dp))
            PrimaryButton(stringResource(R.string.breathe_open), { breathing = true })
        }
        Gap()
        // SU-03: the tip "contact someone you trust" as a button.
        TrustedContactCard(callOnly = bedtime != null, beforeCall = onTrustedCall, onOpenApp = onOpenShortcut)
        if (bedtime == null) {
            Gap()
            RuwanoCard(padded = true) {
                CardTitle(stringResource(R.string.away_title))
                Text(stringResource(R.string.away_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppPrefs.STEP_AWAY_MINUTES.forEach { m ->
                        TonalButton(quantityString(R.plurals.away_minutes_short, m.toLong()), { awayAsk = m }, Modifier.weight(1f), compact = true)
                    }
                }
            }
        }
        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.support_progress))
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.counter_title))
            val days = prefs.counterDays(nowMs)
            // The count is the card's headline, in white: violet is kept for what can be tapped, and a violet number
            // read as a link (owner's review, 2026-12-03).
            Text(
                if (days == null) stringResource(R.string.counter_none) else quantityString(R.plurals.counter_days, days),
                style = if (days == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.displaySmall,
                color = if (days == null) RuwanoLightGray else RuwanoWhite,
            )
            val best = prefs.bestDays(nowMs)
            // The best run only when it says something new: "Best: 2 days" under "2 days" repeated the count.
            if (best > 0 && best > (days ?: 0)) {
                Text(
                    stringResource(R.string.counter_best, quantityString(R.plurals.counter_days, best)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RuwanoLightGray,
                )
            }
            if (prefs.recovering(nowMs)) {
                Text(
                    stringResource(R.string.counter_recovering, quantityString(R.plurals.counter_days, prefs.recoverTo)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = RuwanoLightGray,
                )
            }
            // What was just logged is a status line, not a link: a mark and plain text.
            logged?.let { com.ruwano.launcher.ui.StatusNote(stringResource(it.done), RuwanoMuted, Modifier.padding(top = 4.dp)) }
            Text(
                stringResource(R.string.counter_note),
                style = MaterialTheme.typography.bodySmall,
                color = RuwanoMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
            // During bedtime the count is to read, not to change (owner's review, 2026-12-11): a setback or another
            // start day can be logged in the morning, and a "Log a setback" button under the count at night is a cue
            // to the very thing the night is guarding against. Only starting the count stays: it is a commitment.
            if (days == null || bedtime == null) Spacer(Modifier.height(12.dp))
            when {
                // One main way to start, and the rarer one under it (owner's review, 2026-12-03): two equal buttons
                // side by side said both mattered the same. The violet button and the text action, as in the
                // trusted-person card, so the second still reads as something to tap.
                days == null -> {
                    PrimaryButton(stringResource(R.string.counter_start), onStartCounter)
                    if (bedtime == null) TextAction(stringResource(R.string.counter_from_past)) { guarded { pickDay = true } }
                }
                bedtime != null -> Unit
                confirmReversal -> {
                    Text(stringResource(R.string.counter_reset_confirm), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                    // As in every decision dialog: the way on as the button, the way out as text under it.
                    Spacer(Modifier.height(8.dp))
                    // Coral: starting over removes the count, like every step that removes something.
                    com.ruwano.launcher.ui.DangerButton(
                        stringResource(R.string.counter_reset_yes),
                        { confirmReversal = false; choosing = false; logged = Setback.REVERSAL; onSetback(Setback.REVERSAL) },
                    )
                    TextAction(stringResource(R.string.counter_reset_no)) { confirmReversal = false }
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
                            color = RuwanoMuted,
                            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                        )
                    }
                    TextAction(stringResource(R.string.counter_reset_no)) { choosing = false }
                }
                // Logging what happened is the everyday action; moving the start day is rare, so it is the text action.
                else -> {
                    TonalButton(stringResource(R.string.setback_log), { guarded { logged = null; choosing = true } })
                    TextAction(stringResource(R.string.counter_change_start)) { guarded { pickDay = true } }
                }
            }
        }
        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.support_daily))
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.journal_title))
            Text(stringResource(R.string.journal_note), style = MaterialTheme.typography.bodySmall, color = RuwanoMuted)
            Spacer(Modifier.height(12.dp))
            TonalButton(stringResource(R.string.journal_open), rememberJournalOpener(onJournal))
        }
        // No "Just for today" card (owner's choice): a promise that changed nothing and was gone at midnight. The day
        // counter and the journal carry the same idea and keep it. The page itself is now called "Just for today".
        if (bedtime != null) bedtimeFooter?.let { Spacer(Modifier.height(16.dp)); it() }
        Spacer(Modifier.height(24.dp))
    }
    if (bedtime == null) {
        PageFrame(stringResource(R.string.settings_support), onBack, content = body)
    } else {
        // No back arrow: during bedtime this page is Home, and there is nowhere else to go.
        Column(Modifier.fillMaxSize().pageBody().verticalScroll(rememberScrollState()), content = body)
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
            androidx.compose.material3.Button(
                shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                colors = com.ruwano.launcher.ui.ruwanoAccentButtonColors(),
                onClick = {
                val utc = state.selectedDateMillis
                if (utc == null || utc == current) {
                    onDismiss()
                } else {
                    // The picker answers in UTC midnight; the counter counts from the local midnight of that day
                    // (the zone's own midnight, right also on a day the clocks change).
                    onPick(java.time.LocalDate.ofEpochDay(Math.floorDiv(utc, 86_400_000L)).atStartOfDay(zone).toInstant().toEpochMilli())
                }
            }) { Text(stringResource(R.string.counter_from_pick)) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = RuwanoWhite) }
        },
    ) {
        androidx.compose.material3.DatePicker(state, title = {
            Text(stringResource(R.string.counter_from_title), Modifier.padding(start = 24.dp, top = 16.dp), color = RuwanoWhite)
        })
    }
}

/** The title inside a support card. A heading for TalkBack. */
@Composable
internal fun CardTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = RuwanoWhite,
        modifier = Modifier.padding(bottom = 6.dp).semantics { heading() },
    )
}

@Composable
private fun Gap() = Spacer(Modifier.height(12.dp))

/**
 * The top of the Just for today page while a step-away runs (user test 2, P8; owner's review, 2026-12-04). One message:
 * you are away from the phone, and for how long. The time left is the large element; the end time is one short line
 * that cannot break between the time and AM/PM. Phone and Camera stay, because a call or a photo may be needed in the
 * day, as real icon buttons with labels. Settings is no longer offered (it could remove Ruwano during the break); the
 * activities under this header are what the break offers instead: an urge peaks and passes, and breathing, someone you
 * trust and writing it down help it pass.
 */
@Composable
fun StepAwayHeader(untilMs: Long, nowMs: Long, onPhone: () -> Unit, onCamera: () -> Unit) {
    val context = LocalContext.current
    // A no-break space keeps "4:12 AM" together on one line. untilMs is on the guarded clock: the end time shown is the
    // phone's own clock plus what is left, so it agrees with the countdown.
    val endsAt = System.currentTimeMillis() + (untilMs - nowMs)
    val time = DateFormat.getTimeFormat(context).format(Date(endsAt)).replace(' ', NO_BREAK_SPACE)
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.away_heading),
            fontSize = 20.sp,
            lineHeight = 26.sp,
            color = RuwanoWhite,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            timeLeftText(untilMs - nowMs, standalone = true),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp, lineHeight = 60.sp),
            // White like the day count: a big violet number read as something to tap.
            color = RuwanoWhite,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.away_until, time),
            style = MaterialTheme.typography.bodyLarge,
            color = RuwanoMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.away_tip_1),
            fontSize = 17.sp,
            lineHeight = 24.sp,
            color = RuwanoLightGray,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.away_still_available),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
            AwayShortcut(Icons.Outlined.Call, stringResource(R.string.home_phone), onPhone)
            AwayShortcut(CameraOutlined, stringResource(R.string.home_camera), onCamera)
        }
    }
}

/**
 * The top of the Just for today page while bedtime runs: one calm message, the time left as the large element, and the
 * time Ruwano opens again. Every app is closed until then (owner, 2026-12-04), Phone, Camera and Settings too: the
 * activities under it are what the night offers, and the trusted person's Call is the way to reach someone. A call
 * that comes in can be answered, and the lock screen's emergency call is Android's own and never covered.
 *
 * @param endsAtMs and [nowMs] are on the calendar clock; [endText] is the plan's end time, already formatted.
 */
@Composable
fun BedtimeHeader(endsAtMs: Long, nowMs: Long, endText: String) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(R.string.bedtime_heading),
            fontSize = 20.sp,
            lineHeight = 26.sp,
            color = RuwanoWhite,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            timeLeftText(endsAtMs - nowMs, standalone = true),
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp, lineHeight = 60.sp),
            // White like the break's countdown: a big violet number read as something to tap.
            color = RuwanoWhite,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.away_until, endText.replace(' ', NO_BREAK_SPACE)),
            style = MaterialTheme.typography.bodyLarge,
            color = RuwanoMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.bedtime_closed_note),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoLightGray,
            textAlign = TextAlign.Center,
        )
        // No way to the hours up here: a link to loosen bedtime right under "rest now" invites it at the weakest moment
        // (owner's review, 2026-12-11). The page's footer has the quiet way out where one is needed (LauncherScreen).
    }
}

/** U+00A0, written as a number so no invisible character sits in the source. */
private val NO_BREAK_SPACE: Char = 0x00A0.toChar()

/** A rounded-square icon button with its label underneath; the whole column is the touch target. */
@Composable
private fun AwayShortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(com.ruwano.launcher.ui.RuwanoButtonShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(com.ruwano.launcher.ui.RuwanoButtonShape).background(RuwanoSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = RuwanoWhite, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = RuwanoWhite)
    }
}

/** "2 h 5 min", "3 d 4 h" or "12 min", rounded up so a running pause never reads zero. */
@Composable
fun timeLeftText(ms: Long, standalone: Boolean = false): String =
    com.ruwano.launcher.ui.durationText(com.ruwano.launcher.core.DurationParts.timeLeft(ms), standalone)

/** How far back the start day of the counter can go. */
private const val MAX_YEARS_BACK = 50
