package com.ruwano.launcher.ui.protection

import android.text.format.DateFormat
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Bedtime
import com.ruwano.launcher.core.BedtimeRules
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.BedtimeNow
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBrand
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.RuwanoSurface
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import java.util.Calendar

/**
 * Bedtime's hours, on Protection: in Guardian mode only the guardian sets them, behind the PIN. Covering more of the
 * night (on, earlier, later) is at once in every mode; covering less waits in Self-lock like every loosening
 * ([BedtimeNow.request]), and the waiting change shows here and at the top of the page with its Cancel.
 */
@Composable
internal fun BedtimeSection(mode: Mode?) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val plan = prefs.bedtime
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var tooLong by rememberSaveable { mutableStateOf(false) }
    // Hours that close every app are read back in words before they are saved: a slip between AM and PM would
    // otherwise close the phone for hours, and in Self-lock making it shorter again waits (owner, 2026-12-11).
    // Saved through a rotation: the dialog stays open on the hours picked, and nothing is dropped without a word.
    var confirming by rememberSaveable(stateSaver = bedtimeSaver) { mutableStateOf<Bedtime?>(null) }

    fun ask(next: Bedtime) {
        tooLong = !BedtimeRules.valid(next)
        if (tooLong) return
        // Turning bedtime off closes nothing, so it needs no read-back.
        if (next.on && next != plan) confirming = next else BedtimeNow.request(context, next)
    }

    com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.bedtime_title))
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp), padded = true) {
        // The switch leads and the short description sits under it as its hint: the person sees the control first,
        // not a six-line paragraph (owner's review, 2026-12-04).
        com.ruwano.launcher.ui.SwitchRow(
            label = stringResource(R.string.bedtime_switch),
            checked = plan.on,
            onCheckedChange = { on -> ask(plan.copy(on = on)) },
            hint = stringResource(R.string.bedtime_desc),
        )
        com.ruwano.launcher.ui.launcher.MenuRow(
            stringResource(R.string.bedtime_starts),
            timeText(context, plan.startMin),
        ) { picking = START }
        com.ruwano.launcher.ui.launcher.MenuRow(
            stringResource(R.string.bedtime_ends),
            timeText(context, plan.endMin),
        ) { picking = END }
        if (tooLong) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.bedtime_length_rule), RuwanoAmber, Modifier.padding(top = 6.dp))
        }
        val waiting = prefs.bedtimePending
        val at = prefs.bedtimePendingAtMs
        if (waiting != null && at != null) {
            // Read so the time left counts down while the page is open, instead of standing still.
            val tick = com.ruwano.launcher.ui.rememberTick()
            val left = remember(tick, at) { at - com.ruwano.launcher.data.WaitClock.now(context) }
            if (left > 0) {
                com.ruwano.launcher.ui.StatusNote(
                    stringResource(R.string.pending_bedtime, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(left))),
                    RuwanoAmber,
                    Modifier.padding(top = 6.dp),
                )
            }
        }
        if (mode == Mode.SelfLock) {
            Text(
                stringResource(R.string.bedtime_self_note),
                style = MaterialTheme.typography.bodySmall,
                color = RuwanoMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    confirming?.let { next ->
        BedtimeConfirmDialog(next, plan, mode, onDone = { confirming = null })
    }

    picking?.let { which ->
        val start = which == START
        BedtimeTimeDialog(
            title = stringResource(if (start) R.string.bedtime_starts_pick else R.string.bedtime_ends_pick),
            minuteOfDay = if (start) plan.startMin else plan.endMin,
            onPick = { m ->
                picking = null
                // Choosing a time turns bedtime on: the person came here to set it.
                ask(if (start) plan.copy(on = true, startMin = m) else plan.copy(on = true, endMin = m))
            },
            onDismiss = { picking = null },
        )
    }
}

private const val START = "start"
private const val END = "end"

/** A time of day in the phone's own format (12 or 24 hours). */
internal fun timeText(context: android.content.Context, minuteOfDay: Int): String {
    val c = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
        set(Calendar.MINUTE, minuteOfDay % 60)
    }
    return DateFormat.getTimeFormat(context).format(c.time)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BedtimeTimeDialog(title: String, minuteOfDay: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(minuteOfDay / 60, minuteOfDay % 60, DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = RuwanoWhite) },
        text = {
            // The hour and minute boxes draw in displayLarge, which in Ruwano is the 88sp Home clock: "10" filled its
            // box and the minutes were cut to one clipped "0" (owner's phone, 2026-12-04). The picker gets the 56sp
            // step of the scale, close to Material's own 57sp, so both digits of each field fit.
            val type = MaterialTheme.typography
            MaterialTheme(typography = type.copy(displayLarge = type.displayMedium)) {
                TimePicker(state, colors = bedtimePickerColors())
            }
        },
        confirmButton = {
            com.ruwano.launcher.ui.DialogActions(
                stringResource(R.string.bedtime_time_ok),
                { onPick(state.hour * 60 + state.minute) },
                stringResource(R.string.cancel),
                onDismiss,
            )
        },
        containerColor = RuwanoSurface,
    )
}

/**
 * The picker on the Ruwano palette. Without this the AM/PM choice fell back to Material's default tertiary container,
 * a muddy rose that is in no Ruwano screen, and the dial's hand was plain white. What is chosen (hour or minute box,
 * AM or PM, the hand on the dial) is brand violet with white text, like every filled choice in the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun bedtimePickerColors() = TimePickerDefaults.colors(
    clockDialColor = RuwanoSurfaceHigh,
    selectorColor = RuwanoBrand,
    containerColor = RuwanoSurface,
    clockDialSelectedContentColor = RuwanoWhite,
    clockDialUnselectedContentColor = RuwanoWhite,
    periodSelectorBorderColor = RuwanoOutline,
    periodSelectorSelectedContainerColor = RuwanoBrand,
    periodSelectorUnselectedContainerColor = RuwanoSurface,
    periodSelectorSelectedContentColor = RuwanoWhite,
    periodSelectorUnselectedContentColor = RuwanoLightGray,
    timeSelectorSelectedContainerColor = RuwanoBrand,
    timeSelectorUnselectedContainerColor = RuwanoSurfaceHigh,
    timeSelectorSelectedContentColor = RuwanoWhite,
    timeSelectorUnselectedContentColor = RuwanoWhite,
)

/** Keeps the hours waiting for their read-back through a rotation or the process being stopped. */
private val bedtimeSaver = androidx.compose.runtime.saveable.listSaver<Bedtime?, Int>(
    save = { b -> if (b == null) emptyList() else listOf(if (b.on) 1 else 0, b.startMin, b.endMin) },
    restore = { l -> if (l.size == 3) Bedtime(on = l[0] == 1, startMin = l[1], endMin = l[2]) else null },
)

/**
 * A break running now, on Protection: the guardian (this page is behind the PIN) and the trial can end it here. The
 * "Guardian unlock" link on a break's pages leads here. Self-lock gets nothing: a break there cannot end early.
 */
@Composable
internal fun BreakSection(mode: Mode?) {
    if (mode != Mode.Guardian && mode != Mode.Test) return
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val until = prefs.stepAwayUntil ?: return
    val now by androidx.compose.runtime.produceState(com.ruwano.launcher.data.WaitClock.now(context), until) {
        while (true) {
            value = com.ruwano.launcher.data.WaitClock.now(context)
            kotlinx.coroutines.delay(BREAK_TICK_MS)
        }
    }
    if (until <= now) return
    com.ruwano.launcher.ui.SectionHeader(stringResource(R.string.away_title))
    com.ruwano.launcher.ui.RuwanoCard(Modifier.padding(top = 12.dp), padded = true) {
        com.ruwano.launcher.ui.StatusNote(
            stringResource(R.string.away_running, com.ruwano.launcher.ui.durationText(DurationParts.waitLeft(until - now))),
            RuwanoAmber,
        )
        com.ruwano.launcher.ui.TonalButton(
            stringResource(R.string.away_end),
            { AppPrefsStore.update { it.endStepAway() } },
            Modifier.padding(top = 8.dp),
        )
    }
}

private const val BREAK_TICK_MS = 30_000L

/**
 * "Check bedtime": reads [next] back with its hours and length before it is saved, says when saving starts bedtime at
 * once and when, in Self-lock, a plan that covers less of the night than [plan] waits. Save goes through
 * [BedtimeNow.request]. Used by the Bedtime section and by the Ready page's bedtime line.
 */
@Composable
internal fun BedtimeConfirmDialog(next: Bedtime, plan: Bedtime, mode: Mode?, onDone: () -> Unit) {
    val context = LocalContext.current
    val now = com.ruwano.launcher.data.CalendarTime.now(context)
    val zone = java.time.ZoneId.systemDefault()
    // Saving these hours starts bedtime at once: say so, since every app closes the moment the person taps Save.
    // In Self-lock a plan that covers less of the night waits ([BedtimeNow.request]): say so before Save.
    val waits = mode == Mode.SelfLock && !BedtimeRules.covers(next, plan)
    val startsNow = !waits && BedtimeRules.active(next, now, zone) && !BedtimeRules.active(plan, now, zone)
    com.ruwano.launcher.ui.DecisionDialog(
        title = stringResource(R.string.bedtime_confirm_title),
        confirmLabel = stringResource(R.string.bedtime_confirm_save),
        onConfirm = {
            onDone()
            BedtimeNow.request(context, next)
        },
        dismissLabel = stringResource(R.string.cancel),
        onDismiss = onDone,
    ) {
        androidx.compose.foundation.layout.Column {
            com.ruwano.launcher.ui.DialogText(
                stringResource(
                    R.string.bedtime_confirm_body,
                    timeText(context, next.startMin),
                    timeText(context, next.endMin),
                    com.ruwano.launcher.ui.durationText(
                        DurationParts.waitLeft(BedtimeRules.lengthMin(next) * 60_000L),
                        standalone = true,
                    ),
                ),
            )
            if (waits) {
                com.ruwano.launcher.ui.StatusNote(stringResource(R.string.bedtime_confirm_waits), RuwanoAmber, Modifier.padding(top = 8.dp))
            }
            if (startsNow) {
                com.ruwano.launcher.ui.StatusNote(stringResource(R.string.bedtime_confirm_now), RuwanoAmber, Modifier.padding(top = 8.dp))
            }
        }
    }
}
