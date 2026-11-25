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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.TonalButton
import com.ruwano.launcher.ui.quantityString
import java.util.Date

@Composable
fun SupportPage(
    prefs: AppPrefs,
    nowMs: Long,
    onStepAway: (Int) -> Unit,
    onStartCounter: () -> Unit,
    onResetCounter: () -> Unit,
    onBack: () -> Unit,
    onJournal: () -> Unit = {},
    onReminder: (Boolean) -> Unit = {},
) {
    var confirmReset by remember { mutableStateOf(false) }
    var restarted by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var breathing by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val askNotify = com.ruwano.launcher.ui.rememberNotificationAsk()
    var notifyCheck by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { notifyCheck++ }
    val notifyAllowed = remember(notifyCheck) { androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() }
    if (breathing) com.ruwano.launcher.ui.BreathingDialog(onDismiss = { breathing = false })
    // SU-04: a break cannot be ended early, so it is confirmed first, with its length and what still opens.
    var awayAsk by remember { mutableStateOf<Int?>(null) }
    awayAsk?.let { m ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { awayAsk = null },
            title = { Text(stringResource(R.string.away_confirm_title, quantityString(R.plurals.away_minutes, m.toLong())), color = RuwanoWhite) },
            text = { Text(stringResource(R.string.away_confirm_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    awayAsk = null
                    onStepAway(m)
                }) { Text(stringResource(R.string.away_confirm_start), color = com.ruwano.launcher.ui.RuwanoAccent) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { awayAsk = null }) { Text(stringResource(R.string.cancel), color = RuwanoWhite) }
            },
            containerColor = com.ruwano.launcher.ui.RuwanoSurface,
        )
    }
    PageFrame(stringResource(R.string.settings_support), onBack) {
        // What helps in a hard moment comes first; the counter, the numbers and the journal follow.
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.tips_title))
            Text(stringResource(R.string.tips_body), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
        }
        Gap()
        // SU-03: the tip "contact someone you trust" as a button.
        TrustedContactCard()
        Gap()
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.breathe_title))
            Text(stringResource(R.string.breathe_intro), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            Spacer(Modifier.height(12.dp))
            PrimaryButton(stringResource(R.string.breathe_open), { breathing = true })
        }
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
        Gap()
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
            if (restarted) {
                Text(stringResource(R.string.counter_restarted), style = MaterialTheme.typography.bodyMedium, color = RuwanoAccent)
            }
            Text(
                stringResource(R.string.counter_note),
                style = MaterialTheme.typography.bodySmall,
                color = RuwanoMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(12.dp))
            if (days == null) {
                TonalButton(stringResource(R.string.counter_start), onStartCounter)
            } else if (!confirmReset) {
                TonalButton(stringResource(R.string.counter_reset), { confirmReset = true })
            } else {
                Text(stringResource(R.string.counter_reset_confirm), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TonalButton(stringResource(R.string.counter_reset_no), { confirmReset = false }, Modifier.weight(1f), compact = true)
                    PrimaryButton(
                        stringResource(R.string.counter_reset_yes),
                        { confirmReset = false; restarted = true; onResetCounter() },
                        Modifier.weight(1f),
                        compact = true,
                    )
                }
            }
        }
        Gap()
        val stats = remember(notifyCheck) { com.ruwano.launcher.data.ClosedStats.read(context) }
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.stats_title))
            if (stats.sinceMs == 0L) {
                Text(stringResource(R.string.stats_none), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
            } else {
                val since = android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(stats.sinceMs))
                Text(stringResource(R.string.stats_sites, stats.sites), style = MaterialTheme.typography.titleMedium, color = RuwanoAccent)
                Text(stringResource(R.string.stats_apps, stats.apps), style = MaterialTheme.typography.titleMedium, color = RuwanoAccent)
                Text(stringResource(R.string.stats_since, since), style = MaterialTheme.typography.bodySmall, color = RuwanoMuted)
            }
        }
        Gap()
        RuwanoCard(padded = true) {
            CardTitle(stringResource(R.string.journal_title))
            Text(stringResource(R.string.journal_note), style = MaterialTheme.typography.bodySmall, color = RuwanoMuted)
            // SU-07: an optional phone-lock check before the journal opens, only on a phone that has a screen lock.
            if (JournalLock.available(context)) {
                var locked by remember { mutableStateOf(JournalLock.on(context)) }
                SwitchRow(
                    label = stringResource(R.string.journal_lock),
                    checked = locked,
                    onCheckedChange = { on ->
                        JournalLock.set(context, on)
                        locked = on
                    },
                    hint = stringResource(R.string.journal_lock_hint),
                )
            }
            Spacer(Modifier.height(12.dp))
            TonalButton(stringResource(R.string.journal_open), rememberJournalOpener(onJournal))
        }
        Gap()
        RuwanoCard {
            SwitchRow(
                label = stringResource(R.string.remind_title),
                // SU-08: on only when Android will really show it. Read again on every return to this page.
                checked = prefs.dailyReminder && notifyAllowed,
                onCheckedChange = { on ->
                    if (on) askNotify()
                    onReminder(on)
                },
                hint = stringResource(R.string.remind_subtitle),
            ) {
                if (prefs.dailyReminder && !notifyAllowed) {
                    com.ruwano.launcher.ui.StatusNote(stringResource(R.string.remind_blocked), com.ruwano.launcher.ui.RuwanoAmber)
                    androidx.compose.material3.TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text(stringResource(R.string.remind_allow), color = com.ruwano.launcher.ui.RuwanoAccent) }
                }
                if (prefs.dailyReminder && notifyAllowed) {
                    var hour by remember { mutableStateOf(com.ruwano.launcher.data.DailyReminderWorker.hour(context)) }
                    val hours = com.ruwano.launcher.data.DailyReminderWorker.HOURS
                    com.ruwano.launcher.ui.SegmentedChoice(
                        listOf(R.string.remind_morning, R.string.remind_afternoon, R.string.remind_evening).map { stringResource(it) },
                        hours.indexOf(hour).coerceAtLeast(0),
                        { i ->
                            hour = hours[i]
                            com.ruwano.launcher.data.DailyReminderWorker.setHour(context, hours[i], on = true)
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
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
    // A no-break space keeps "4:12 AM" together on one line.
    val time = DateFormat.getTimeFormat(context).format(Date(untilMs)).replace(' ', NO_BREAK_SPACE)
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
                fontSize = 16.sp,
                lineHeight = 22.sp,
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
            fontSize = 14.sp,
            lineHeight = 20.sp,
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
        Text(label, fontSize = 14.sp, color = RuwanoWhite)
    }
}

/** "2 h 5 min", "3 d 4 h" or "12 min", rounded up so a running pause never reads zero. */
@Composable
fun timeLeftText(ms: Long, standalone: Boolean = false): String =
    com.ruwano.launcher.ui.durationText(com.ruwano.launcher.core.DurationParts.timeLeft(ms), standalone)
