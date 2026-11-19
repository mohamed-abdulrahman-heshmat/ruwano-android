package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.CameraOutlined
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.ruwanoAccentButtonColors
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
    if (breathing) com.ruwano.launcher.ui.BreathingDialog(onDismiss = { breathing = false })
    PageFrame(stringResource(R.string.settings_support), onBack) {
        // What helps in a hard moment comes first; the counter, the numbers and the journal follow.
        Text(stringResource(R.string.tips_title), fontSize = 22.sp, color = RuwanoWhite)
        Text(stringResource(R.string.tips_body), fontSize = 16.sp, lineHeight = 23.sp, color = RuwanoLightGray)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.breathe_title), fontSize = 22.sp, color = RuwanoWhite)
        Text(stringResource(R.string.breathe_intro), fontSize = 15.sp, color = RuwanoLightGray)
        FixButton(stringResource(R.string.breathe_open)) { breathing = true }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.away_title), fontSize = 22.sp, color = RuwanoWhite)
        Text(stringResource(R.string.away_body), fontSize = 15.sp, color = RuwanoLightGray)
        Spacer(Modifier.height(8.dp))
        AppPrefs.STEP_AWAY_MINUTES.forEach { m ->
            FixButton(quantityString(R.plurals.away_minutes, m.toLong())) { onStepAway(m) }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.counter_title), fontSize = 22.sp, color = RuwanoWhite)
        val days = prefs.counterDays(nowMs)
        Text(
            if (days == null) stringResource(R.string.counter_none) else quantityString(R.plurals.counter_days, days),
            fontSize = 17.sp,
            color = RuwanoAccent,
        )
        val best = prefs.bestDays(nowMs)
        if (best > 0) {
            Text(stringResource(R.string.counter_best, quantityString(R.plurals.counter_days, best)), fontSize = 15.sp, color = RuwanoLightGray)
        }
        if (restarted) {
            Text(stringResource(R.string.counter_restarted), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoAccent)
        }
        Text(stringResource(R.string.counter_note), fontSize = 14.sp, color = RuwanoMuted)
        Spacer(Modifier.height(8.dp))
        if (days == null) {
            FixButton(stringResource(R.string.counter_start), onStartCounter)
        } else if (!confirmReset) {
            FixButton(stringResource(R.string.counter_reset)) { confirmReset = true }
        } else {
            Text(stringResource(R.string.counter_reset_confirm), fontSize = 15.sp, color = RuwanoLightGray)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.counter_reset_no), color = RuwanoWhite) }
                Button(
                    onClick = { confirmReset = false; restarted = true; onResetCounter() },
                    colors = ruwanoAccentButtonColors(),
                ) { Text(stringResource(R.string.counter_reset_yes)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        val stats = remember { com.ruwano.launcher.data.ClosedStats.read(context) }
        Text(stringResource(R.string.stats_title), fontSize = 22.sp, color = RuwanoWhite)
        if (stats.sinceMs == 0L) {
            Text(stringResource(R.string.stats_none), fontSize = 15.sp, color = RuwanoLightGray)
        } else {
            val since = android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(stats.sinceMs))
            Text(stringResource(R.string.stats_sites, stats.sites), fontSize = 17.sp, color = RuwanoAccent)
            Text(stringResource(R.string.stats_apps, stats.apps), fontSize = 17.sp, color = RuwanoAccent)
            Text(stringResource(R.string.stats_since, since), fontSize = 14.sp, color = RuwanoMuted)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.journal_title), fontSize = 22.sp, color = RuwanoWhite)
        Text(stringResource(R.string.journal_note), fontSize = 14.sp, color = RuwanoMuted)
        FixButton(stringResource(R.string.journal_open), onJournal)
        Spacer(Modifier.height(16.dp))
        SwitchRow(
            label = stringResource(R.string.remind_title),
            checked = prefs.dailyReminder,
            onCheckedChange = { on ->
                if (on) askNotify()
                onReminder(on)
            },
            hint = stringResource(R.string.remind_subtitle),
        )
    }
}

/**
 * Shown while a step-away is running (user test 2, P8). One message, centered: you are away from the
 * phone, and for how long. The time left is the large element; the end time is one short line that cannot
 * break between the time and AM/PM. Phone and Camera stay, because a call or a photo may be needed, and
 * they are real icon buttons with labels instead of two small words on the bottom edge.
 */
@Composable
fun StepAwayPage(untilMs: Long, nowMs: Long, onPhone: () -> Unit, onCamera: () -> Unit) {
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
                timeLeftText(untilMs - nowMs),
                fontSize = 56.sp,
                lineHeight = 64.sp,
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
            horizontalArrangement = Arrangement.spacedBy(48.dp, Alignment.CenterHorizontally),
        ) {
            AwayShortcut(Icons.Outlined.Call, stringResource(R.string.home_phone), onPhone)
            AwayShortcut(CameraOutlined, stringResource(R.string.home_camera), onCamera)
        }
    }
}

/** U+00A0, written as a number so no invisible character sits in the source. */
private val NO_BREAK_SPACE: Char = 0x00A0.toChar()

/** A round outlined icon button with its label underneath; the whole column is the touch target. */
@Composable
private fun AwayShortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).border(1.dp, RuwanoOutline, CircleShape),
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
fun timeLeftText(ms: Long): String {
    val t = com.ruwano.launcher.core.RemainingTime.of(ms)
    return when {
        t.hours >= 24 -> stringResource(R.string.time_days_hours, (t.hours / 24).toInt(), (t.hours % 24).toInt())
        t.hours > 0 -> stringResource(R.string.time_hours_minutes, t.hours.toInt(), t.minutes.toInt())
        else -> stringResource(R.string.time_minutes, t.minutes.coerceAtLeast(1).toInt())
    }
}
