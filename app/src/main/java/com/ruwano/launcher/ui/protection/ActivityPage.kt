package com.ruwano.launcher.ui.protection

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.ActivityEvent
import com.ruwano.launcher.core.ActivityKind
import com.ruwano.launcher.core.ActivityLog
import com.ruwano.launcher.core.JournalTime
import com.ruwano.launcher.data.ActivityStore
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.StatusKind
import java.util.Date

/**
 * Guardian: the activity log (owner's decision, 2026-12-04, from the Windows version). What happened to protection,
 * newest first and grouped by day, so the guardian sees whether the filter was off while they were away. Reached from
 * Protection, behind the PIN. Lines that need a look are amber, the others white; the words say which.
 */
@Composable
fun ActivityPage(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { ActivityStore.load(context) }
    val events by ActivityStore.events.collectAsStateWithLifecycle()
    val unseen by ActivityStore.unseen.collectAsStateWithLifecycle()
    // What was new when the page opened stays said while it is open; leaving the page marks it read.
    val sinceAtOpen = remember(events != null) { events?.let { ActivityLog.sinceLastLook(it, unseen) } }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            // A rotation rebuilds the page: that is not leaving it.
            val rotating = (context as? android.app.Activity)?.isChangingConfigurations == true
            if (!rotating) ActivityStore.markLooked(context)
        }
    }
    // This route is drawn outside the launcher's frame, so it applies the system-bar insets itself (like
    // ApprovedAppsRoute); without them the back arrow sat under the status bar (owner's phone test).
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxSize().background(com.ruwano.launcher.ui.RuwanoSurfaceScreen).safeDrawingPadding(),
    ) {
        com.ruwano.launcher.ui.launcher.PageFrame(stringResource(R.string.activity_title), onBack) {
            Text(stringResource(R.string.activity_intro), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
            sinceAtOpen?.let { since ->
                activitySinceText(since)?.let {
                    com.ruwano.launcher.ui.StatusNote(it, if (since.needsLook > 0) StatusKind.Warning else StatusKind.Neutral, Modifier.padding(top = 12.dp))
                }
            }
            val list = events ?: return@PageFrame
            if (list.isEmpty()) {
                com.ruwano.launcher.ui.EmptyNote(stringResource(R.string.activity_none))
                return@PageFrame
            }
            // Today is the calendar clock's today, like the times in the log.
            val now = remember(list) { runCatching { com.ruwano.launcher.data.CalendarTime.now(context) }.getOrDefault(System.currentTimeMillis()) }
            val dateFormat = remember(context) { DateFormat.getMediumDateFormat(context) }
            val today = stringResource(R.string.journal_today)
            val yesterday = stringResource(R.string.journal_yesterday)
            fun dayOf(ms: Long) = when (JournalTime.daysAgo(ms, now)) {
                0 -> today
                1 -> yesterday
                else -> dateFormat.format(Date(ms))
            }
            val days = remember(list, now) { ActivityLog.newestFirst(list).groupBy { dayOf(it.atMs) }.toList() }
            // One time format for the whole log, not one made in every row.
            val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
            days.forEach { (day, items) ->
                com.ruwano.launcher.ui.SectionHeader(day)
                com.ruwano.launcher.ui.RuwanoCard {
                    items.forEachIndexed { j, e ->
                        if (j > 0) com.ruwano.launcher.ui.CardDivider()
                        ActivityRow(e, timeFormat)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ActivityRow(e: ActivityEvent, timeFormat: java.text.DateFormat) {
    val words = when (e.kind) {
        ActivityKind.FilterOff -> stringResource(R.string.activity_filter_off)
        ActivityKind.FilterBack -> e.fromMs?.let {
            stringResource(R.string.activity_filter_back_since, com.ruwano.launcher.ui.launcher.journalWhen(it))
        } ?: stringResource(R.string.activity_filter_back)
        ActivityKind.FilterTurnedOff -> stringResource(R.string.activity_filter_turned_off)
        ActivityKind.GuardOff -> stringResource(R.string.activity_guard_off)
        ActivityKind.GuardOn -> stringResource(R.string.activity_guard_on)
        ActivityKind.WatcherLost -> stringResource(R.string.activity_watcher_lost)
        ActivityKind.AlertsOff -> stringResource(R.string.activity_alerts_off)
        ActivityKind.CoverEnded -> stringResource(R.string.activity_cover_ended)
        ActivityKind.PinWrong -> stringResource(R.string.activity_pin_wrong)
        ActivityKind.ForgotPin -> stringResource(R.string.activity_forgot_pin)
        ActivityKind.RemovalStarted -> stringResource(R.string.activity_removal_started)
        ActivityKind.RemovalCancelled -> stringResource(R.string.activity_removal_cancelled)
        ActivityKind.DateChanged -> stringResource(R.string.activity_date_changed)
        ActivityKind.ListsReset -> stringResource(R.string.activity_lists_reset)
    }
    // One line for TalkBack: the time, then the words.
    Row(
        Modifier.fillMaxWidth().padding(horizontal = com.ruwano.launcher.ui.LocalRowInset.current, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            timeFormat.format(Date(e.atMs)),
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoTextSecondary,
            modifier = Modifier.widthIn(min = 64.dp),
        )
        Spacer(Modifier.width(12.dp))
        if (e.kind.needsLook) {
            com.ruwano.launcher.ui.StatusNote(words, StatusKind.Warning, style = MaterialTheme.typography.bodyLarge)
        } else {
            Text(words, style = MaterialTheme.typography.bodyLarge, color = RuwanoTextPrimary)
        }
    }
}
