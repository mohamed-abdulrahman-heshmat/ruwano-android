package com.ruwano.launcher.ui.launcher

import android.text.format.DateFormat
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.quantityString
import java.util.Date

/** Shared frame for the secondary pages: back arrow + title, then the scrolling body. */
@Composable
fun PageFrame(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        com.ruwano.launcher.ui.PageHeader(title, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
    }
}

/** Page frame without inner vertical scroll, suitable for LazyColumn children. */
@Composable
fun PageFrameWithoutScroll(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        com.ruwano.launcher.ui.PageHeader(title, onBack)
        Column(Modifier.weight(1f), content = content)
    }
}

@Composable
fun MenuRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 20.sp,
        color = Color.White,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
    )
}

// The status ring and the "Protection status" page were removed (user test 2, P5 and P6). The ring was an
// unexplained shape beside the clock; the page repeated the Protection page and contradicted Settings.
// What needs attention is now a plain sentence on the home page, and each state is shown where it is changed.

@Composable
private fun FixButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = 8.dp)) {
        Text(text, color = Color.White)
    }
}

@Composable
fun SettingsPage(
    mode: Mode,
    dnsEnabled: Boolean,
    dnsRunning: Boolean,
    /** `false` when the last lookup could not reach the filtering service (usually no internet). */
    dnsReachable: Boolean?,
    onTurnOnDns: () -> Unit,
    onSupport: () -> Unit,
    onHidden: () -> Unit,
    onHelp: () -> Unit,
    onLanguage: () -> Unit,
    onPrivacy: () -> Unit,
    onProtection: () -> Unit,
    onReplayTutorial: () -> Unit,
    onBack: () -> Unit,
) {
    PageFrame(stringResource(R.string.settings_title), onBack) {
        SectionLabel(stringResource(R.string.settings_group_protection), first = true)
        MenuRow(stringResource(R.string.settings_protection), onProtection)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.dns_filter_title), fontSize = 20.sp, color = Color.White)
                Text(stringResource(R.string.dns_filter_subtitle), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
                if (dnsEnabled) {
                    // One line, one truth: "Running" is not shown beside a service that cannot be reached (P6).
                    val unreachable = dnsRunning && dnsReachable == false
                    Text(
                        stringResource(
                            when {
                                unreachable -> R.string.dns_filter_unreachable
                                dnsRunning -> R.string.dns_filter_running
                                else -> R.string.dns_filter_not_running
                            },
                        ),
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = if (dnsRunning && !unreachable) RuwanoAccent else RuwanoAmber,
                    )
                    // One place switches the filter off: the Protection page (user test 3, item 5).
                    Text(stringResource(R.string.dns_filter_off_where), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
                }
            }
            if (!dnsEnabled) {
                TextButton(onClick = onTurnOnDns, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.dns_turn_on_short), color = RuwanoAccent)
                }
            }
        }

        if (mode == Mode.Guardian) {
            // Child mode: the cover's switch and choices are the guardian's, behind the PIN.
            CoverGuardianRow(onProtection)
        } else {
            CoverSection()
        }

        SectionLabel(stringResource(R.string.settings_group_general))
        if (mode == Mode.SelfLock) MenuRow(stringResource(R.string.settings_hidden), onHidden)
        MenuRow(stringResource(R.string.settings_language), onLanguage)
        MenuRow(stringResource(R.string.settings_privacy), onPrivacy)

        SectionLabel(stringResource(R.string.settings_group_help))
        MenuRow(stringResource(R.string.settings_support), onSupport)
        MenuRow(stringResource(R.string.settings_help), onHelp)
        MenuRow(stringResource(R.string.settings_replay_tutorial), onReplayTutorial)
    }
}

/**
 * "Cover people on screen" (from Satr). Android asks before sharing the screen each time it starts, and shows
 * its own mark while it runs. Needs "display over other apps" for the covers. Turning it on goes to
 * [onTurnOn], which asks for the apps first when none are chosen; [disclose] shows the notice before Android's
 * screen-sharing question.
 */
@Composable
private fun ScreenCoverRow(disclose: Boolean, onDisclose: (Boolean) -> Unit, onTurnOn: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    val consent = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            com.ruwano.launcher.data.screen.ScreenCoverService.start(context, r.resultCode, data)
        }
    }
    val needsOverlay = !android.provider.Settings.canDrawOverlays(context)
    // Android's own screen-sharing prompt is reached only through this notice (Play: prominent disclosure
    // and consent before capture). It is shown every time, as Android asks every time.
    if (disclose) {
        DisclosureDialog(
            title = stringResource(R.string.cover_disclosure_title),
            body = stringResource(R.string.cover_disclosure_body),
            continueLabel = stringResource(R.string.cover_disclosure_continue),
            onContinue = {
                onDisclose(false)
                val mpm = context.getSystemService(android.media.projection.MediaProjectionManager::class.java)
                // Android 14 and later offer to share one app instead of the screen. The cover needs the whole
                // screen (it chooses the apps itself, see "Apps to cover"), so that choice is not offered.
                val ask = if (android.os.Build.VERSION.SDK_INT >= 34) {
                    mpm.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay())
                } else {
                    mpm.createScreenCaptureIntent()
                }
                runCatching { consent.launch(ask) }
            },
            onDismiss = { onDisclose(false) },
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.cover_title), fontSize = 20.sp, color = Color.White)
            Text(stringResource(R.string.cover_subtitle), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
            if (needsOverlay) {
                Text(stringResource(R.string.cover_needs_overlay), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoAmber)
            }
        }
        Switch(
            checked = running,
            onCheckedChange = { on ->
                when {
                    !on -> com.ruwano.launcher.data.screen.ScreenCoverService.stop(context)
                    needsOverlay -> runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + context.packageName),
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                    else -> onTurnOn()
                }
            },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = RuwanoAccent,
                uncheckedThumbColor = Color.Gray,
                uncheckedTrackColor = Color(0xFF222222),
            ),
        )
    }
}

/**
 * The switch and its choices, together. In Guardian mode this lives on the Protection page only.
 * [onSystemScreen]: an Android settings screen is about to open from here (the Protection page keeps its PIN).
 */
@Composable
internal fun CoverSection(onSystemScreen: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s by remember(context) { com.ruwano.launcher.data.screen.CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    var picking by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PICK_NONE) }
    var disclose by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The person chooses the apps before the cover first works (owner, 2026-11-17): a cover in every app was the
    // default before, and most people want it where they meet pictures, not in their bank or calendar.
    ScreenCoverRow(disclose, { disclose = it }) { if (s.apps.isEmpty()) picking = PICK_TO_START else disclose = true }
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    CoverAppsBlock(s, running, onChoose = { picking = PICK_TO_CHANGE }, onSystemScreen = onSystemScreen)
    CoverOptions()
    if (picking != PICK_NONE) {
        val starting = picking == PICK_TO_START
        CoverAppsDialog(starting) { done ->
            picking = PICK_NONE
            if (starting && done) disclose = true
        }
    }
}

private const val PICK_NONE = 0
private const val PICK_TO_CHANGE = 1
private const val PICK_TO_START = 2

/** Child mode, in Settings: whether the cover runs, and where the guardian changes it. */
@Composable
private fun CoverGuardianRow(onProtection: () -> Unit) {
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(stringResource(R.string.cover_title), fontSize = 20.sp, color = Color.White)
        Text(
            stringResource(if (running) R.string.cover_state_on else R.string.cover_state_off),
            fontSize = 14.sp, lineHeight = 20.sp, color = if (running) RuwanoAccent else RuwanoMuted,
        )
        Text(stringResource(R.string.cover_guardian_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
        // No inner padding: the link lines up with the text above it.
        TextButton(
            onClick = onProtection,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.cover_open_protection), color = RuwanoAccent)
        }
    }
}

/**
 * The cover's other choices, most important first: the reminder, whose pictures, explicit pictures, faces or
 * whole people, how strict, then how the cover looks. A change shows on the running cover at once.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CoverOptions() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    MenuRow(stringResource(if (open) R.string.cover_options_hide else R.string.cover_options)) { open = !open }
    if (!open) return
    val s by remember(context) { com.ruwano.launcher.data.screen.CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    fun change(f: (com.ruwano.launcher.core.CoverSettings) -> com.ruwano.launcher.core.CoverSettings) =
        com.ruwano.launcher.data.screen.CoverSettingsStore.update(context, f)

    @Composable
    fun Group(title: String, hint: String? = null) {
        Text(title, fontSize = 17.sp, color = Color.White, modifier = Modifier.padding(top = 20.dp))
        if (hint != null) Text(hint, fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
    }

    @Composable
    fun Chips(labels: List<Int>, selected: Int, onPick: (Int) -> Unit) {
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 4.dp)) {
            labels.forEachIndexed { i, label ->
                androidx.compose.material3.FilterChip(
                    selected = i == selected,
                    onClick = { onPick(i) },
                    label = { Text(stringResource(label), fontSize = 15.sp) },
                    modifier = Modifier.padding(end = 8.dp).heightIn(min = 40.dp),
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RuwanoAccent, selectedLabelColor = Color.Black, labelColor = Color.White,
                    ),
                )
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp)) {
        CoverRemindRow(s) { f -> change(f) }

        Group(stringResource(R.string.cover_gender), stringResource(R.string.cover_gender_note))
        Chips(listOf(R.string.cover_gender_all, R.string.cover_gender_women, R.string.cover_gender_men), s.gender.ordinal) { i ->
            change { it.copy(gender = com.ruwano.launcher.core.CoverGender.entries[i]) }
        }

        // One switch for a screen reader: the label, its explanation and the state are read together.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .toggleable(
                    value = s.adult,
                    role = androidx.compose.ui.semantics.Role.Switch,
                    onValueChange = { on -> change { it.copy(adult = on) } },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.cover_adult), fontSize = 17.sp, color = Color.White)
                Text(stringResource(R.string.cover_adult_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
            }
            Switch(
                checked = s.adult,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black, checkedTrackColor = RuwanoAccent,
                    uncheckedThumbColor = Color.Gray, uncheckedTrackColor = Color(0xFF222222),
                ),
            )
        }

        Group(stringResource(R.string.cover_who))
        Chips(listOf(R.string.cover_who_both, R.string.cover_who_faces, R.string.cover_who_people), s.who.ordinal) { i ->
            change { it.copy(who = com.ruwano.launcher.core.CoverWho.entries[i]) }
        }

        Group(stringResource(R.string.cover_sens), stringResource(R.string.cover_sens_hint))
        Chips(
            listOf(R.string.cover_sens_highest, R.string.cover_sens_high, R.string.cover_sens_medium, R.string.cover_sens_low),
            s.sensitivity.ordinal,
        ) { i -> change { it.copy(sensitivity = com.ruwano.launcher.core.CoverSensitivity.entries[i]) } }

        Group(stringResource(R.string.cover_style))
        Chips(
            listOf(R.string.cover_style_pixelate, R.string.cover_style_blur, R.string.cover_style_black, R.string.cover_style_gray),
            s.style.ordinal,
        ) { i -> change { it.copy(style = com.ruwano.launcher.core.CoverStyle.entries[i]) } }
        val pictured = s.style == com.ruwano.launcher.core.CoverStyle.Pixelate || s.style == com.ruwano.launcher.core.CoverStyle.Blur
        if (pictured) {
            val strengthLabel = stringResource(R.string.cover_strength, s.strength)
            Text(
                strengthLabel,
                fontSize = 15.sp, color = Color.LightGray, modifier = Modifier.padding(top = 12.dp),
            )
            androidx.compose.material3.Slider(
                value = s.strength.toFloat(),
                onValueChange = { v -> change { it.copy(strength = kotlin.math.round(v).toInt().coerceIn(1, 10)) } },
                modifier = Modifier.semantics { contentDescription = strengthLabel },
                valueRange = 1f..10f,
                steps = 8,
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = RuwanoAccent, activeTrackColor = RuwanoAccent),
            )
            Chips(listOf(R.string.cover_colors_keep, R.string.cover_colors_none), if (s.gray) 1 else 0) { i ->
                change { it.copy(gray = i == 1) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, first: Boolean = false) {
    Text(text, fontSize = 14.sp, color = RuwanoMuted, modifier = Modifier.padding(top = if (first) 0.dp else 24.dp, bottom = 4.dp))
}

@Composable
fun HiddenAppsPage(apps: List<AppInfo>, prefs: AppPrefs, onShow: (AppInfo) -> Unit, onBack: () -> Unit) {
    val hidden = apps.filter { it.packageName in prefs.hidden }
    PageFrame(stringResource(R.string.hidden_title), onBack) {
        if (hidden.isEmpty()) Text(stringResource(R.string.hidden_empty), color = RuwanoMuted)
        hidden.forEach { app ->
            val icon = com.ruwano.launcher.data.rememberAppIcon(app.packageName)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                ) {
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(app.label, fontSize = 19.sp, color = Color.White)
                }
                TextButton(onClick = { onShow(app) }) { Text(stringResource(R.string.hidden_show), color = RuwanoAccent) }
            }
        }
    }
}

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
        Text(stringResource(R.string.tips_title), fontSize = 22.sp, color = Color.White)
        Text(stringResource(R.string.tips_body), fontSize = 16.sp, lineHeight = 23.sp, color = Color.LightGray)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.breathe_title), fontSize = 22.sp, color = Color.White)
        Text(stringResource(R.string.breathe_intro), fontSize = 15.sp, color = Color.LightGray)
        FixButton(stringResource(R.string.breathe_open)) { breathing = true }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.away_title), fontSize = 22.sp, color = Color.White)
        Text(stringResource(R.string.away_body), fontSize = 15.sp, color = Color.LightGray)
        Spacer(Modifier.height(8.dp))
        AppPrefs.STEP_AWAY_MINUTES.forEach { m ->
            FixButton(quantityString(R.plurals.away_minutes, m.toLong())) { onStepAway(m) }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.counter_title), fontSize = 22.sp, color = Color.White)
        val days = prefs.counterDays(nowMs)
        Text(
            if (days == null) stringResource(R.string.counter_none) else quantityString(R.plurals.counter_days, days),
            fontSize = 17.sp,
            color = RuwanoAccent,
        )
        val best = prefs.bestDays(nowMs)
        if (best > 0) {
            Text(stringResource(R.string.counter_best, quantityString(R.plurals.counter_days, best)), fontSize = 15.sp, color = Color.LightGray)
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
            Text(stringResource(R.string.counter_reset_confirm), fontSize = 15.sp, color = Color.LightGray)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.counter_reset_no), color = Color.White) }
                Button(
                    onClick = { confirmReset = false; restarted = true; onResetCounter() },
                    colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
                ) { Text(stringResource(R.string.counter_reset_yes)) }
            }
        }
        Spacer(Modifier.height(16.dp))
        val stats = remember { com.ruwano.launcher.data.ClosedStats.read(context) }
        Text(stringResource(R.string.stats_title), fontSize = 22.sp, color = Color.White)
        if (stats.sinceMs == 0L) {
            Text(stringResource(R.string.stats_none), fontSize = 15.sp, color = Color.LightGray)
        } else {
            val since = android.text.format.DateFormat.getMediumDateFormat(context).format(java.util.Date(stats.sinceMs))
            Text(stringResource(R.string.stats_sites, stats.sites), fontSize = 17.sp, color = RuwanoAccent)
            Text(stringResource(R.string.stats_apps, stats.apps), fontSize = 17.sp, color = RuwanoAccent)
            Text(stringResource(R.string.stats_since, since), fontSize = 14.sp, color = RuwanoMuted)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.journal_title), fontSize = 22.sp, color = Color.White)
        Text(stringResource(R.string.journal_note), fontSize = 14.sp, color = RuwanoMuted)
        FixButton(stringResource(R.string.journal_open), onJournal)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(stringResource(R.string.remind_title), fontSize = 20.sp, color = Color.White)
                Text(stringResource(R.string.remind_subtitle), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
            }
            Switch(
                checked = prefs.dailyReminder,
                onCheckedChange = { on ->
                    if (on) askNotify()
                    onReminder(on)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.Black, checkedTrackColor = RuwanoAccent,
                    uncheckedThumbColor = Color.Gray, uncheckedTrackColor = Color(0xFF222222),
                ),
            )
        }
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
        Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 24.dp, vertical = 24.dp),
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
                color = Color.White,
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
                    color = Color.LightGray,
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
            AwayShortcut(Icons.Outlined.CameraAlt, stringResource(R.string.home_camera), onCamera)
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
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 14.sp, color = Color.White)
    }
}

/**
 * The privacy policy, inside the app (user test 2, P3). The Settings row used to open a web page that was
 * empty, and a child phone may have no approved browser at all. Every sentence here describes what the
 * code does; change the text whenever that changes.
 */
@Composable
fun PrivacyPage(onBack: () -> Unit) {
    val sections = listOf(
        R.string.privacy_h_phone to R.string.privacy_p_phone,
        R.string.privacy_h_filter to R.string.privacy_p_filter,
        R.string.privacy_h_check to R.string.privacy_p_check,
        R.string.privacy_h_cover to R.string.privacy_p_cover,
        R.string.privacy_h_guard to R.string.privacy_p_guard,
        R.string.privacy_h_permissions to R.string.privacy_p_permissions,
        R.string.privacy_h_child to R.string.privacy_p_child,
        R.string.privacy_h_delete to R.string.privacy_p_delete,
    )
    PageFrame(stringResource(R.string.settings_privacy), onBack) {
        Text(stringResource(R.string.privacy_intro), fontSize = 17.sp, lineHeight = 24.sp, color = Color.White)
        sections.forEach { (heading, body) ->
            Text(
                stringResource(heading),
                fontSize = 19.sp,
                lineHeight = 25.sp,
                color = Color.White,
                modifier = Modifier.padding(top = 24.dp, bottom = 6.dp),
            )
            Text(stringResource(body), fontSize = 16.sp, lineHeight = 23.sp, color = Color.LightGray)
        }
        Text(
            stringResource(R.string.privacy_updated),
            fontSize = 14.sp,
            color = RuwanoMuted,
            modifier = Modifier.padding(top = 24.dp, bottom = 16.dp),
        )
    }
}

@Composable
fun HelpPage(onBack: () -> Unit) {
    val items = listOf(
        R.string.help_q1 to R.string.help_a1,
        R.string.help_q2 to R.string.help_a2,
        R.string.help_q3 to R.string.help_a3,
        R.string.help_q4 to R.string.help_a4,
        R.string.help_q5 to R.string.help_a5,
        R.string.help_q6 to R.string.help_a6,
        R.string.help_q7 to R.string.help_a7,
        R.string.help_q8 to R.string.help_a8,
    )
    val context = LocalContext.current
    PageFrame(stringResource(R.string.settings_help), onBack) {
        items.forEach { (q, a) ->
            Text(stringResource(q), fontSize = 18.sp, color = Color.White)
            Text(stringResource(a), fontSize = 15.sp, color = Color.LightGray, modifier = Modifier.padding(bottom = 16.dp))
        }
        // Phone makers stop background apps to save battery; this opens Android's own page for Ruwano.
        FixButton(stringResource(R.string.help_battery_button)) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(android.net.Uri.parse("package:" + context.packageName))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
        // Android's own page for Ruwano's notices, where the one protection notice can be minimised.
        FixButton(stringResource(R.string.help_notice_button)) {
            runCatching {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}

/**
 * Finding P9: an opaque full-screen cover (nothing behind it shows), the time left instead of a date, and
 * who paused the app, without blaming the child.
 */
@Composable
fun PausedCover(
    app: AppInfo,
    untilMs: Long,
    nowMs: Long,
    guardian: Boolean,
    /** Guardian mode: opens the PIN screen, so a parent holding the phone can resume the app. */
    onAskParent: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Consumes every touch, so nothing behind the cover can be tapped.
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        val icon = com.ruwano.launcher.data.rememberAppIcon(app.packageName)
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
            Spacer(Modifier.height(16.dp))
        }
        Text(stringResource(R.string.paused_title, app.label), fontSize = 26.sp, lineHeight = 32.sp, color = Color.White)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(
                if (guardian) R.string.paused_body_guardian else R.string.paused_body_self,
                timeLeftText(untilMs - nowMs),
            ),
            fontSize = 18.sp,
            lineHeight = 26.sp,
            color = Color.LightGray,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
        ) { Text(stringResource(R.string.paused_back)) }
        if (guardian && onAskParent != null) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.paused_ask_hint), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
            OutlinedButton(
                onClick = onAskParent,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, com.ruwano.launcher.ui.RuwanoOutline),
            ) { Text(stringResource(R.string.paused_ask), color = Color.White) }
        }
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

@Composable
fun GateClosedDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.prompt_ok)) } },
        text = { Text(stringResource(R.string.gate_closed)) },
    )
}

/**
 * What Ruwano will be able to see and what it does with it, shown before Android's own prompt or settings
 * screen for a sensitive permission. Going on needs the explicit button; tapping outside only closes it.
 */
@Composable
fun DisclosureDialog(title: String, body: String, continueLabel: String, onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = Color.White) },
        text = { Text(body, color = Color.LightGray) },
        confirmButton = { TextButton(onClick = onContinue) { Text(continueLabel, color = Color.White) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.vpn_disclosure_cancel), color = Color.LightGray) } },
        containerColor = com.ruwano.launcher.ui.RuwanoSurface,
    )
}

/** Shown before Android's own VPN consent dialog, naming the filtering service (Play policy requires this disclosure). */
@Composable
fun VpnDisclosureDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onContinue) { Text(stringResource(R.string.vpn_disclosure_continue)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.vpn_disclosure_cancel)) } },
        title = { Text(stringResource(R.string.vpn_disclosure_title)) },
        text = { Text(stringResource(R.string.vpn_disclosure_body)) },
    )
}

/** "30 min" or "2 h", for daily limits. */
fun minutesText(context: android.content.Context, minutes: Int): String =
    if (minutes >= 60 && minutes % 60 == 0) {
        context.getString(R.string.limit_hours, minutes / 60)
    } else {
        context.getString(R.string.limit_minutes, minutes)
    }

/** Choose a daily limit: the offered lengths, or no limit. */
@Composable
fun LimitDialog(appLabel: String, current: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit, selfLock: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotify = com.ruwano.launcher.ui.rememberNotificationAsk()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        title = { Text(stringResource(R.string.limit_pick_title, appLabel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.limit_pick_hint), fontSize = 15.sp, color = Color.LightGray)
                if (selfLock && current != null) {
                    Text(stringResource(R.string.limit_looser_tomorrow), fontSize = 14.sp, color = RuwanoAmber)
                }
                Spacer(Modifier.height(8.dp))
                AppPrefs.LIMIT_MINUTES.forEach { m ->
                    val text = minutesText(context, m) + if (m == current) "  ✓" else ""
                    MenuRow(text) { askNotify(); onPick(m) }
                }
                MenuRow(stringResource(R.string.limit_none) + if (current == null) "  ✓" else "") { onPick(null) }
            }
        },
    )
}

/**
 * Long-press menu. With [guardian] the child gets favorites only: hide, pause, limits and removing apps are the
 * guardian's, behind the PIN, and Android's app page (Force stop, Disable) is not offered (user test 3, item 1).
 */
@Composable
fun AppMenuDialog(
    app: AppInfo,
    isFavorite: Boolean,
    guardian: Boolean,
    /** Home holds [AppPrefs.MAX_FAVORITES]: an app that is not one of them cannot be added. */
    favoritesFull: Boolean = false,
    /** A favorite with another one above it on Home. */
    canMoveUp: Boolean = false,
    onMoveUp: () -> Unit = {},
    onFavorite: () -> Unit,
    onPause: (durationMs: Long) -> Unit,
    onHide: () -> Unit,
    onUninstall: () -> Unit,
    onInfo: () -> Unit,
    onDismiss: () -> Unit,
    limitMin: Int? = null,
    onLimit: (Int?) -> Unit = {},
    limitWaiting: com.ruwano.launcher.core.PendingLimit? = null,
    canUninstall: Boolean = true,
    onGuardianOptions: () -> Unit = {},
) {
    var pausing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    if (limiting) {
        LimitDialog(app.label, limitMin, onPick = { limiting = false; onLimit(it) }, onDismiss = { limiting = false }, selfLock = true)
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val icon = com.ruwano.launcher.data.rememberAppIcon(app.packageName)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Text(app.label)
            }
        },
        text = {
            // Scrolls with a large font or on a small screen instead of cutting off the last rows.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (pausing) {
                    val hour = 3_600_000L
                    MenuRow(stringResource(R.string.pause_1h)) { onPause(hour) }
                    MenuRow(stringResource(R.string.pause_1d)) { onPause(24 * hour) }
                    MenuRow(stringResource(R.string.pause_7d)) { onPause(7 * 24 * hour) }
                    MenuRow(stringResource(R.string.pause_30d)) { onPause(30 * 24 * hour) }
                } else {
                    if (isFavorite || !favoritesFull) {
                        MenuRow(stringResource(if (isFavorite) R.string.menu_unfavorite else R.string.menu_favorite), onFavorite)
                    } else {
                        // Said, instead of a row that does nothing when tapped.
                        Text(
                            stringResource(R.string.menu_favorites_full, AppPrefs.MAX_FAVORITES),
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                            color = RuwanoMuted,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    if (canMoveUp) MenuRow(stringResource(R.string.menu_move_up), onMoveUp)
                    if (!guardian && !app.essential) {
                        MenuRow(stringResource(R.string.menu_pause)) { pausing = true }
                        MenuRow(stringResource(R.string.menu_hide), onHide)
                        MenuRow(
                            if (limitMin == null) {
                                stringResource(R.string.menu_limit)
                            } else {
                                stringResource(R.string.menu_limit_set, minutesText(context, limitMin))
                            },
                        ) { limiting = true }
                        if (limitWaiting != null) {
                            Text(
                                stringResource(
                                    R.string.limit_waiting,
                                    if (limitWaiting.minutes > 0) minutesText(context, limitWaiting.minutes) else stringResource(R.string.limit_none),
                                ),
                                fontSize = 14.sp,
                                color = RuwanoAmber,
                            )
                        }
                    }
                    if (guardian) {
                        MenuRow(stringResource(R.string.menu_guardian_options), onGuardianOptions)
                    } else {
                        if (app.packageName in openContentPackages) {
                            Text(stringResource(R.string.menu_open_content), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoAmber)
                        }
                        if (canUninstall) MenuRow(stringResource(R.string.menu_uninstall), onUninstall)
                        MenuRow(stringResource(R.string.menu_info), onInfo)
                    }
                }
            }
        },
    )
}

/**
 * Guardian, after the PIN was entered from an app's long-press menu: everything the guardian can do with this
 * one app. Closes when an option is used, on Close, and when the person leaves Ruwano.
 */
@Composable
fun GuardianAppOptionsDialog(
    app: AppInfo,
    limitMin: Int?,
    canUninstall: Boolean,
    onPause: (durationMs: Long) -> Unit,
    onLimit: (Int?) -> Unit,
    onRemoveFromChild: () -> Unit,
    onUninstall: () -> Unit,
    onInfo: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pausing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    if (limiting) {
        LimitDialog(app.label, limitMin, onPick = { limiting = false; onLimit(it) }, onDismiss = { limiting = false })
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val icon = com.ruwano.launcher.data.rememberAppIcon(app.packageName)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)))
                    Spacer(Modifier.width(12.dp))
                }
                Text(app.label)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.guardian_options_hint), fontSize = 14.sp, lineHeight = 20.sp, color = Color.LightGray)
                Spacer(Modifier.height(4.dp))
                if (pausing) {
                    val hour = 3_600_000L
                    MenuRow(stringResource(R.string.pause_1h)) { onPause(hour) }
                    MenuRow(stringResource(R.string.pause_1d)) { onPause(24 * hour) }
                    MenuRow(stringResource(R.string.pause_7d)) { onPause(7 * 24 * hour) }
                    MenuRow(stringResource(R.string.pause_30d)) { onPause(30 * 24 * hour) }
                } else {
                    if (!app.essential) {
                        MenuRow(stringResource(R.string.menu_pause)) { pausing = true }
                        MenuRow(
                            if (limitMin == null) {
                                stringResource(R.string.menu_limit)
                            } else {
                                stringResource(R.string.menu_limit_set, minutesText(context, limitMin))
                            },
                        ) { limiting = true }
                        MenuRow(stringResource(R.string.menu_remove_child), onRemoveFromChild)
                    }
                    if (canUninstall) MenuRow(stringResource(R.string.menu_uninstall), onUninstall)
                    MenuRow(stringResource(R.string.menu_info), onInfo)
                }
            }
        },
    )
}

/** Packages that can bring in new apps or contact strangers; the guardian sees a one-line warning (P8). */
private val storePackages = setOf(
    "com.android.vending", "com.huawei.appmarket", "com.sec.android.app.samsungapps",
    "com.xiaomi.market", "com.heytap.market", "com.oppo.market",
)
private val chatPackages = setOf(
    "com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging",
    "org.telegram.messenger", "com.facebook.orca", "com.instagram.android", "com.snapchat.android", "com.zhiliaoapp.musically",
    "com.discord", "com.viber.voip", "jp.naver.line.android", "com.imo.android.imoim", "org.thoughtcrime.securesms",
)

/**
 * Apps that show other people's posts, channels and searches inside themselves. The website filter cannot see
 * inside an app, and Ruwano never reads the screen (D-14), so the guardian and the self-locker are told plainly
 * (user test 3, items 3 and 4).
 */
internal val openContentPackages = setOf(
    "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
    "com.twitter.android", "com.reddit.frontpage", "com.discord", "com.tumblr", "com.vkontakte.android",
)

/** Guardian only: the apps the child sees (finding P8). */
@Composable
fun ApprovedAppsPage(
    apps: List<AppInfo>,
    prefs: AppPrefs,
    onToggle: (AppInfo, Boolean) -> Unit,
    onSetAll: (List<AppInfo>, Boolean) -> Unit,
    onResume: (AppInfo) -> Unit,
    onBack: () -> Unit,
    onLimit: (AppInfo, Int?) -> Unit = { _, _ -> },
) {
    val nowMs = remember(prefs) { System.currentTimeMillis() }
    var query by remember { mutableStateOf("") }
    var limitApp by remember { mutableStateOf<AppInfo?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    limitApp?.let { a ->
        LimitDialog(
            a.label, prefs.limitFor(a.packageName, nowMs),
            onPick = { onLimit(a, it); limitApp = null },
            onDismiss = { limitApp = null },
        )
    }
    val candidates = remember(apps) {
        com.ruwano.launcher.core.AppListModel.sorted(apps.filter { !it.essential })
    }
    val shown = remember(candidates, query) { com.ruwano.launcher.core.AppListModel.search(candidates, query) }
    val approvedCount = candidates.count { it.packageName in prefs.allowed }
    PageFrameWithoutScroll(stringResource(R.string.approved_title), onBack) {
        Text(stringResource(R.string.approved_hint), fontSize = 15.sp, lineHeight = 21.sp, color = Color.LightGray)
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_apps)) },
            singleLine = true,
            colors = androidx.compose.material3.TextFieldDefaults.colors(
                focusedContainerColor = com.ruwano.launcher.ui.RuwanoSurface,
                unfocusedContainerColor = com.ruwano.launcher.ui.RuwanoSurface,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.approved_count, approvedCount, candidates.size),
                fontSize = 15.sp,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { onSetAll(shown, true) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.approved_all), color = RuwanoAccent)
            }
            TextButton(onClick = { onSetAll(shown, false) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.approved_none), color = Color.White)
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.packageName }) { app ->
                val checked = app.packageName in prefs.allowed
                val icon = com.ruwano.launcher.data.rememberAppIcon(app.packageName)
                val warning = when (app.packageName) {
                    in storePackages -> R.string.approved_warn_store
                    in openContentPackages -> R.string.approved_warn_open
                    in chatPackages -> R.string.approved_warn_chat
                    else -> null
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(
                            value = checked,
                            role = androidx.compose.ui.semantics.Role.Checkbox,
                            onValueChange = { onToggle(app, it) },
                        )
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                        colors = androidx.compose.material3.CheckboxDefaults.colors(
                            checkedColor = RuwanoAccent,
                            uncheckedColor = Color.LightGray,
                            checkmarkColor = Color.Black,
                        ),
                    )
                    Spacer(Modifier.width(12.dp))
                    if (icon != null) {
                        Image(
                            bitmap = icon,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
                        )
                    } else {
                        // A plain tile with the first letter instead of an empty space or a spinner-like glyph.
                        Column(
                            Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(com.ruwano.launcher.ui.RuwanoSurface),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) { Text(app.label.take(1).uppercase(), fontSize = 16.sp, color = Color.White) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, fontSize = 18.sp, color = Color.White)
                        if (app.packageName !in prefs.seen) {
                            Text(stringResource(R.string.approved_new), fontSize = 13.sp, color = RuwanoAccent)
                        }
                        if (warning != null) {
                            Text(stringResource(warning), fontSize = 13.sp, color = RuwanoAmber)
                        }
                    }
                    if (checked) {
                        val limit = prefs.limitFor(app.packageName, nowMs)
                        TextButton(onClick = { limitApp = app }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(
                                if (limit == null) stringResource(R.string.limit_add) else minutesText(context, limit),
                                color = if (limit == null) Color.LightGray else RuwanoAccent,
                            )
                        }
                    }
                    val pausedUntil = prefs.pausedUntil(app.packageName, nowMs)
                    if (pausedUntil != null) {
                        TextButton(onClick = { onResume(app) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(R.string.approved_resume), color = RuwanoAmber)
                        }
                    }
                }
            }
        }
    }
}

/** Loads the installed apps and the saved choices for [ApprovedAppsPage]. */
@Composable
fun ApprovedAppsRoute(onBack: () -> Unit) {
    val apps by com.ruwano.launcher.data.AppCatalog.apps.collectAsStateWithLifecycle()
    val prefs by com.ruwano.launcher.data.AppPrefsStore.prefs.collectAsStateWithLifecycle()
    // Pressing Back means the guardian has reviewed the list: "New" marks and the Home notice clear.
    // (Not on dispose: a rotation or an incoming call would then count as a review.)
    val reviewedThenBack = {
        val all = apps.map { it.packageName }
        if (all.isNotEmpty()) com.ruwano.launcher.data.AppPrefsStore.update { it.markSeen(all) }
        onBack()
    }
    androidx.activity.compose.BackHandler(onBack = reviewedThenBack)
    // This route is drawn outside the launcher's frame, so it applies the system-bar and keyboard insets
    // itself; without them the first and last rows sat under the bars (P8).
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
    ApprovedAppsPage(
        apps = apps,
        prefs = prefs,
        onToggle = { app, allow ->
            com.ruwano.launcher.data.AppPrefsStore.update { it.setAllowed(app.packageName, allow).markSeen(listOf(app.packageName)) }
        },
        onSetAll = { list, allow ->
            com.ruwano.launcher.data.AppPrefsStore.update { p ->
                list.fold(p) { acc, app -> acc.setAllowed(app.packageName, allow) }.markSeen(list.map { it.packageName })
            }
        },
        onResume = { app -> com.ruwano.launcher.data.AppPrefsStore.update { it.endPause(app.packageName) } },
        onLimit = { app, m ->
            com.ruwano.launcher.data.AppPrefsStore.update { it.setDailyLimit(app.packageName, m, immediate = true, nowMs = System.currentTimeMillis()) }
        },
        onBack = reviewedThenBack,
    )
    }
}

/**
 * One line of the Ready screen. [ok] is the observed state (never assumed). [optional] lines do not hold the
 * screen back from "All set" and use a neutral color when off.
 */
class ReadyItem(
    val okText: String,
    val offText: String,
    val ok: Boolean,
    val fix: (() -> Unit)?,
    val optional: Boolean = false,
    val fixLabel: Int = R.string.ready_fix,
)

/** Finding P6: the title follows the real state, every line says on or off, and Continue ends the page. */
@Composable
fun ReadyPage(items: List<ReadyItem>, extra: (@Composable () -> Unit)? = null, onDone: () -> Unit) {
    val allOk = items.all { it.ok || it.optional }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        com.ruwano.launcher.ui.PageHeader(stringResource(if (allOk) R.string.ready_title else R.string.ready_title_todo), onDone)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.ready_hint), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
            Spacer(Modifier.height(16.dp))
            items.forEach { item ->
                val color = when {
                    item.ok -> RuwanoAccent
                    item.optional -> Color.LightGray
                    else -> RuwanoAmber
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The mark is visual only; the label already says on or off for TalkBack.
                    // One fixed-width status column, so every label starts at the same x (P11).
                    Text(
                        if (item.ok) "✓" else "!",
                        fontSize = 18.sp,
                        color = color,
                        modifier = Modifier.width(28.dp).clearAndSetSemantics {},
                    )
                    Text(
                        if (item.ok) item.okText else item.offText,
                        fontSize = 17.sp,
                        lineHeight = 23.sp,
                        color = if (item.ok) Color.White else color,
                        modifier = Modifier.weight(1f),
                    )
                    if (!item.ok && item.fix != null) {
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = item.fix, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(stringResource(item.fixLabel), color = Color.White)
                        }
                    }
                }
            }
            extra?.invoke()
        }
        Button(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
        ) { Text(stringResource(R.string.ready_continue)) }
    }
}

/** Brief 7.5 step 10: coach marks, one at a time, over the real home screen. */
@Composable
fun TutorialDialog(step: Int, onNext: () -> Unit, onSkip: () -> Unit) {
    val texts = listOf(R.string.tutorial_1, R.string.tutorial_2, R.string.tutorial_3)
    val shown = step.coerceIn(0, texts.lastIndex)
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text(stringResource(R.string.tutorial_title, shown + 1, texts.size)) },
        text = { Text(stringResource(texts[shown])) },
        confirmButton = {
            TextButton(onClick = onNext) {
                Text(stringResource(if (step == texts.lastIndex) R.string.ready_done else R.string.setup_next))
            }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text(stringResource(R.string.tutorial_skip)) }
        },
    )
}
