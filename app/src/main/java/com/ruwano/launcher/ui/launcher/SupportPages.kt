package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Settings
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
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.TextAction
import com.ruwano.launcher.ui.TonalButton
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
    onPromiseToday: () -> Unit = {},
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
    PageFrame(stringResource(R.string.settings_support), onBack) {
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
        TrustedContactCard()
        Gap()
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.away_title))
            Text(stringResource(R.string.away_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppPrefs.STEP_AWAY_MINUTES.forEach { m ->
                    TonalButton(quantityString(R.plurals.away_minutes, m.toLong()), { awayAsk = m }, Modifier.weight(1f), compact = true)
                }
            }
        }
        com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.support_progress))
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.counter_title))
            val days = prefs.counterDays(nowMs)
            Text(
                if (days == null) stringResource(R.string.counter_none) else quantityString(R.plurals.counter_days, days),
                style = if (days == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.displaySmall,
                color = if (days == null) RuwanoLightGray else RuwanoAccent,
            )
            val best = prefs.bestDays(nowMs)
            if (best > 0) {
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
            logged?.let { Text(stringResource(it.done), style = MaterialTheme.typography.bodyMedium, color = RuwanoAccent) }
            Text(
                stringResource(R.string.counter_note),
                style = MaterialTheme.typography.bodySmall,
                color = RuwanoMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(12.dp))
            when {
                // Two ways to start, as two equal buttons: "I stopped earlier" was a link that opened a dialog, beside
                // a button that did the same kind of thing (owner's review of 0.6.14).
                days == null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalButton(stringResource(R.string.counter_start), onStartCounter, Modifier.weight(1f), compact = true)
                    TonalButton(stringResource(R.string.counter_from_past), { guarded { pickDay = true } }, Modifier.weight(1f), compact = true)
                }
                confirmReversal -> {
                    Text(stringResource(R.string.counter_reset_confirm), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TonalButton(stringResource(R.string.counter_reset_no), { confirmReversal = false }, Modifier.weight(1f), compact = true)
                        PrimaryButton(
                            stringResource(R.string.counter_reset_yes),
                            { confirmReversal = false; choosing = false; logged = Setback.REVERSAL; onSetback(Setback.REVERSAL) },
                            Modifier.weight(1f),
                            compact = true,
                        )
                    }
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
                else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalButton(stringResource(R.string.setback_log), { guarded { logged = null; choosing = true } }, Modifier.weight(1f), compact = true)
                    TonalButton(stringResource(R.string.counter_change_start), { guarded { pickDay = true } }, Modifier.weight(1f), compact = true)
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
        Gap()
        // "Just for today": one promise for one day, the size of step recovery works in. Gone at midnight.
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.today_title))
            if (prefs.promisedToday(dayKey(nowMs))) {
                Text(stringResource(R.string.today_done), style = MaterialTheme.typography.bodyMedium, color = RuwanoAccent)
            } else {
                Text(stringResource(R.string.today_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                Spacer(Modifier.height(12.dp))
                PrimaryButton(stringResource(R.string.today_promise), onPromiseToday)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** What happened, from lightest to heaviest. Each changes the day counter differently (see [AppPrefs]). */
enum class Setback(val label: Int, val hint: Int, val done: Int) {
    SLIP(R.string.setback_slip, R.string.setback_slip_hint, R.string.setback_slip_done),
    RELAPSE(R.string.setback_relapse, R.string.setback_relapse_hint, R.string.setback_relapse_done),
    REVERSAL(R.string.setback_reversal, R.string.setback_reversal_hint, R.string.counter_restarted),
}

/** The local calendar day of [ms], as stored for the daily promise. */
fun dayKey(ms: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(Date(ms))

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
 * Shown while a step-away is running (user test 2, P8). One message, centered: you are away from the
 * phone, and for how long. The time left is the large element; the end time is one short line that cannot
 * break between the time and AM/PM. Phone and Camera stay, because a call or a photo may be needed, and
 * they are real icon buttons with labels instead of two small words on the bottom edge.
 */
@Composable
fun StepAwayPage(untilMs: Long, nowMs: Long, onPhone: () -> Unit, onCamera: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    // A no-break space keeps "4:12 AM" together on one line. untilMs is on the guarded clock: the end time shown is the
    // phone's own clock plus what is left, so it agrees with the countdown.
    val endsAt = System.currentTimeMillis() + (untilMs - nowMs)
    val time = DateFormat.getTimeFormat(context).format(Date(endsAt)).replace(' ', NO_BREAK_SPACE)
    Column(
        Modifier.fillMaxSize().background(RuwanoBlack).padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Centered when it fits; scrolls on a small screen or with a large font instead of being cut.
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.away_heading),
                fontSize = 20.sp,
                lineHeight = 26.sp,
                color = RuwanoWhite,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            Text(
                timeLeftText(untilMs - nowMs, standalone = true),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 60.sp, lineHeight = 68.sp),
                color = RuwanoAccent,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.away_until, time),
                style = MaterialTheme.typography.bodyLarge,
                color = RuwanoMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(40.dp))
            listOf(R.string.away_tip_1, R.string.away_tip_2, R.string.away_tip_3).forEach { tip ->
                Text(
                    stringResource(tip),
                    fontSize = 17.sp,
                    lineHeight = 24.sp,
                    color = RuwanoLightGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }
        }
        Text(
            stringResource(R.string.away_still_available),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        ) {
            AwayShortcut(Icons.Outlined.Call, stringResource(R.string.home_phone), onPhone)
            AwayShortcut(CameraOutlined, stringResource(R.string.home_camera), onCamera)
            // Basic settings are never paused (CLAUDE.md): Wi-Fi, sound or the alarm may be needed meanwhile.
            AwayShortcut(Icons.Outlined.Settings, stringResource(R.string.home_settings), onSettings)
        }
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
