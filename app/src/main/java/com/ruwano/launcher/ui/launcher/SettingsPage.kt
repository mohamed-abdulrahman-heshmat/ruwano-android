package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.ui.CardDivider
import com.ruwano.launcher.ui.LocalRowInset
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoBrand
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoDarkGray
import com.ruwano.launcher.ui.RuwanoGood
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMagenta
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.StatusDot
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.ruwanoAccentButtonColors

@Composable
fun SettingsPage(
    mode: Mode,
    dnsEnabled: Boolean,
    dnsRunning: Boolean,
    /** `false` when the last lookup could not reach the filtering service (usually no internet). */
    dnsReachable: Boolean?,
    /** The filter runs, but the last check found the phone's lookups going around it. */
    lookupsBypass: Boolean,
    showIcons: Boolean,
    onShowIcons: (Boolean) -> Unit,
    onTurnOnDns: () -> Unit,
    onSupport: () -> Unit,
    onHidden: () -> Unit,
    onHelp: () -> Unit,
    onLanguage: () -> Unit,
    onPrivacy: () -> Unit,
    onProtection: () -> Unit,
    onCover: () -> Unit = {},
    onReplayTutorial: () -> Unit,
    onBack: () -> Unit,
) {
    PageFrame(stringResource(R.string.settings_title), onBack) {
        // No "Protection" label over this card: its first row already says it, right under the page title.
        RuwanoCard {
            MenuRow(stringResource(R.string.settings_protection), onProtection)
            CardDivider()
            DnsRow(dnsEnabled, dnsRunning, dnsReachable, lookupsBypass, onTurnOnDns, onProtection)
            if (mode == Mode.Guardian) {
                // Child mode: the cover's switch and choices are the guardian's, behind the PIN. One row of the
                // protection card, like the filter, instead of a card of its own with a loose link.
                CardDivider()
                CoverGuardianRow(onProtection)
            } else {
                // S-02, C-01: one row with the cover's real state; its choices live on a page of their own.
                CardDivider()
                CoverGuardianRow(onCover, hint = false)
            }
        }

        SectionLabel(stringResource(R.string.settings_group_general))
        RuwanoCard {
            ShowIconsRow(showIcons, onShowIcons)
            CardDivider()
            if (mode != Mode.Guardian) {
                MenuRow(stringResource(R.string.settings_hidden), onHidden)
                CardDivider()
            }
            MenuRow(stringResource(R.string.settings_language), onLanguage)
            CardDivider()
            MenuRow(stringResource(R.string.settings_privacy), onPrivacy)
        }

        SectionLabel(stringResource(R.string.settings_group_help))
        RuwanoCard {
            MenuRow(stringResource(R.string.settings_support), onSupport)
            CardDivider()
            MenuRow(stringResource(R.string.settings_help), onHelp)
            CardDivider()
            MenuRow(stringResource(R.string.settings_replay_tutorial), onReplayTutorial)
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The website filter: what it does, whether it really runs (observed, never assumed), and a way to turn it on. */
@Composable
private fun DnsRow(
    dnsEnabled: Boolean,
    dnsRunning: Boolean,
    dnsReachable: Boolean?,
    lookupsBypass: Boolean,
    onTurnOnDns: () -> Unit,
    onProtection: () -> Unit,
) {
    // Once on, the whole row opens Protection, the one place it is switched off (user test 3, item 5): a row with a
    // chevron, like the others, instead of a line telling the way there.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (dnsEnabled) Modifier.clickable(onClick = onProtection) else Modifier)
            .padding(horizontal = LocalRowInset.current, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.dns_filter_title), style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
            Text(stringResource(R.string.dns_filter_subtitle), style = MaterialTheme.typography.bodySmall, color = RuwanoMuted)
            if (dnsEnabled) {
                // One line, one truth: "Running" is not shown beside a service that cannot be reached (P6).
                val unreachable = dnsRunning && dnsReachable == false
                val bypassed = dnsRunning && lookupsBypass
                val good = dnsRunning && !unreachable && !bypassed
                com.ruwano.launcher.ui.StatusNote(
                    stringResource(
                        when {
                            bypassed -> R.string.dns_filter_private_dns
                            unreachable -> R.string.dns_filter_unreachable
                            dnsRunning -> R.string.dns_filter_running
                            else -> R.string.dns_filter_not_running
                        },
                    ),
                    color = if (good) RuwanoGood else RuwanoAmber,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        if (dnsEnabled) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = RuwanoOutline,
                modifier = Modifier.size(22.dp),
            )
        } else {
            Button(onClick = onTurnOnDns, colors = ruwanoAccentButtonColors(), modifier = Modifier.heightIn(min = 44.dp)) {
                Text(stringResource(R.string.dns_turn_on_short), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Opt-in app icons (off by default: DESIGN.md's text-only launcher). */
@Composable
private fun ShowIconsRow(on: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(stringResource(R.string.settings_show_icons), on, onChange, hint = stringResource(R.string.settings_show_icons_hint))
}

/**
 * "Cover people on screen" (from Satr). Android asks before sharing the screen each time it starts, and shows
 * its own mark while it runs. Needs "display over other apps" for the covers. Turning it on goes to
 * [onTurnOn], which asks for the apps first when none are chosen; [disclose] shows the notice before Android's
 * screen-sharing question.
 */
@Composable
private fun ScreenCoverRow(disclose: Boolean, onDisclose: (Boolean) -> Unit, label: String, onTurnOn: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    // C-02: in Delay lock "off" waits; the cover keeps running until then, and Cancel keeps it on.
    var offAt by remember { mutableStateOf(com.ruwano.launcher.data.screen.CoverSettingsStore.offAt(context)) }
    val consent = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { r ->
        val data = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && data != null) {
            // Turning it on calls off an "off" wait left from an earlier run (the service does the same).
            com.ruwano.launcher.data.screen.CoverSettingsStore.cancelOff(context)
            offAt = null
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
    SwitchRow(
        label = label,
        checked = running,
        onCheckedChange = { on ->
            when {
                !on -> offAt = com.ruwano.launcher.data.screen.CoverSettingsStore.requestOff(context)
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
        hint = stringResource(R.string.cover_subtitle),
    ) {
        if (needsOverlay) {
            Text(stringResource(R.string.cover_needs_overlay), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoAmber)
        }
        val at = offAt
        if (running && at != null) {
            PendingNote(stringResource(R.string.pending_cover_off, pendingLeft(at))) {
                com.ruwano.launcher.data.screen.CoverSettingsStore.cancelOff(context)
                offAt = null
            }
        }
    }
}

/**
 * The switch and its choices, together. In Guardian mode this lives on the Protection page only.
 * [onSystemScreen]: an Android settings screen is about to open from here (the Protection page keeps its PIN).
 */
@Composable
internal fun CoverSection(onSystemScreen: () -> Unit = {}, onOwnPage: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s by remember(context) { com.ruwano.launcher.data.screen.CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    var picking by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PICK_NONE) }
    var disclose by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The person chooses the apps before the cover first works (owner, 2026-11-17): a cover in every app was the
    // default before, and most people want it where they meet pictures, not in their bank or calendar.
    // On its own page the title already names the feature, so the switch says what it does (phone test).
    val label = stringResource(if (onOwnPage) R.string.cover_switch else R.string.cover_title)
    ScreenCoverRow(disclose, { disclose = it }, label) { if (s.apps.isEmpty()) picking = PICK_TO_START else disclose = true }
    // C-10: the reminder sits with the switch it is about. Turning it off covers less, so it waits like the rest (C-02).
    CoverRemindRow(s) { f -> com.ruwano.launcher.data.screen.CoverSettingsStore.request(context, f) }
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

/** C-01: the screen cover's own page, opened from its row in Settings (Delay lock and Test mode). */
@Composable
fun CoverPage(onBack: () -> Unit) {
    PageFrame(stringResource(R.string.cover_title), onBack) {
        RuwanoCard(padded = true) { CoverSection(onOwnPage = true) }
        Spacer(Modifier.height(24.dp))
    }
}

private const val PICK_NONE = 0
private const val PICK_TO_CHANGE = 1
private const val PICK_TO_START = 2

/** Child mode, in Settings: whether the cover runs, as a row that opens Protection (where the guardian changes it). */
@Composable
private fun CoverGuardianRow(onProtection: () -> Unit, hint: Boolean = true) {
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    val inset = LocalRowInset.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onProtection)
            .padding(horizontal = inset, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.cover_title), style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                // A real state from the running service; the dot only repeats what the words say.
                StatusDot(if (running) RuwanoGood else RuwanoOutline)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (running) R.string.cover_state_on else R.string.cover_state_off),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (running) RuwanoGood else RuwanoLightGray,
                )
            }
            if (hint) {
                Text(
                    stringResource(R.string.cover_guardian_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = RuwanoMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = RuwanoOutline,
            modifier = Modifier.padding(start = 8.dp).size(22.dp),
        )
    }
}

/**
 * The cover's other choices (C-03), in three groups: what to catch (whose pictures, faces or whole people, how
 * easily), what is always covered (explicit pictures), and how the cover looks. A change shows on the running
 * cover at once; one that covers less waits in Delay lock (C-02).
 */
@Composable
private fun CoverOptions() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    MenuRow(stringResource(if (open) R.string.cover_options_hide else R.string.cover_options)) { open = !open }
    if (!open) return
    val s by remember(context) { com.ruwano.launcher.data.screen.CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    // C-02: a choice that covers less waits in Delay lock (X-01); the rest apply at once.
    var pendingAt by remember { mutableStateOf(com.ruwano.launcher.data.screen.CoverSettingsStore.pendingAt(context)) }
    fun change(f: (com.ruwano.launcher.core.CoverSettings) -> com.ruwano.launcher.core.CoverSettings) {
        pendingAt = com.ruwano.launcher.data.screen.CoverSettingsStore.request(context, f)
    }

    Column(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 8.dp)) {
        pendingAt?.let { at ->
            PendingNote(stringResource(R.string.pending_cover_options, pendingLeft(at)), R.string.pending_cancel_options) {
                com.ruwano.launcher.data.screen.CoverSettingsStore.cancelPending(context)
                pendingAt = null
            }
        }

        OptionsGroup(R.string.cover_group_catch)
        OptionLabel(R.string.cover_gender, R.string.cover_gender_note)
        Segments(listOf(R.string.cover_gender_all, R.string.cover_gender_women, R.string.cover_gender_men), s.gender.ordinal) { i ->
            change { it.copy(gender = com.ruwano.launcher.core.CoverGender.entries[i]) }
        }
        OptionLabel(R.string.cover_who)
        // C-04: three long answers read better as radio rows than as squeezed segments.
        listOf(R.string.cover_who_both, R.string.cover_who_faces, R.string.cover_who_people).forEachIndexed { i, label ->
            RadioLine(stringResource(label), s.who.ordinal == i) {
                change { it.copy(who = com.ruwano.launcher.core.CoverWho.entries[i]) }
            }
        }
        OptionLabel(R.string.cover_sens, R.string.cover_sens_hint)
        Segments(
            listOf(R.string.cover_sens_highest, R.string.cover_sens_high, R.string.cover_sens_medium, R.string.cover_sens_low),
            s.sensitivity.ordinal,
        ) { i -> change { it.copy(sensitivity = com.ruwano.launcher.core.CoverSensitivity.entries[i]) } }

        OptionsGroup(R.string.cover_group_always)
        SwitchRow(
            label = stringResource(R.string.cover_adult),
            checked = s.adult,
            onCheckedChange = { on -> change { it.copy(adult = on) } },
            modifier = Modifier.padding(top = 8.dp),
            hint = stringResource(R.string.cover_adult_hint),
        )

        OptionsGroup(R.string.cover_group_looks)
        CoverPreview(s)
        OptionLabel(R.string.cover_style)
        Segments(
            listOf(R.string.cover_style_pixelate, R.string.cover_style_blur, R.string.cover_style_black, R.string.cover_style_gray),
            s.style.ordinal,
        ) { i -> change { it.copy(style = com.ruwano.launcher.core.CoverStyle.entries[i]) } }
        val pictured = s.style == com.ruwano.launcher.core.CoverStyle.Pixelate || s.style == com.ruwano.launcher.core.CoverStyle.Blur
        if (pictured) {
            CoverStrength(s.strength) { v -> change { it.copy(strength = v) } }
            OptionLabel(R.string.cover_colors)
            Segments(listOf(R.string.cover_colors_keep, R.string.cover_colors_none), if (s.gray) 1 else 0) { i ->
                change { it.copy(gray = i == 1) }
            }
        }
    }
}

/** A group title inside the cover options (C-03): what to catch, always cover, how it looks. */
@Composable
private fun OptionsGroup(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = RuwanoAccent,
        modifier = Modifier.padding(top = 24.dp).semantics { heading() },
    )
}

@Composable
private fun OptionLabel(title: Int, hint: Int? = null) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = RuwanoWhite, modifier = Modifier.padding(top = 16.dp))
    if (hint != null) Text(stringResource(hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
}

@Composable
private fun Segments(labels: List<Int>, selected: Int, onPick: (Int) -> Unit) =
    com.ruwano.launcher.ui.SegmentedChoice(labels.map { stringResource(it) }, selected, onPick)

/** One answer of a short list (C-04): the whole row is the touch target, and TalkBack reads it as a radio button. */
@Composable
private fun RadioLine(text: String, on: Boolean, onPick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = on, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onPick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.RadioButton(
            selected = on,
            onClick = null,
            colors = androidx.compose.material3.RadioButtonDefaults.colors(selectedColor = RuwanoAccent, unselectedColor = RuwanoOutline),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 16.sp, color = RuwanoWhite)
    }
}

/** C-05, C-08: "Cover strength", with the ends of the scale named so the number means something. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CoverStrength(value: Int, onChange: (Int) -> Unit) {
    val label = stringResource(R.string.cover_strength, value)
    Text(label, style = MaterialTheme.typography.titleSmall, color = RuwanoWhite, modifier = Modifier.padding(top = 16.dp))
    val colors = androidx.compose.material3.SliderDefaults.colors(
        thumbColor = RuwanoAccent, activeTrackColor = RuwanoBrand, inactiveTrackColor = RuwanoSurfaceHigh,
        activeTickColor = androidx.compose.ui.graphics.Color.Transparent,
        inactiveTickColor = androidx.compose.ui.graphics.Color.Transparent,
    )
    androidx.compose.material3.Slider(
        value = value.toFloat(),
        onValueChange = { v -> onChange(kotlin.math.round(v).toInt().coerceIn(1, 10)) },
        modifier = Modifier.semantics { contentDescription = label },
        valueRange = 1f..10f,
        steps = 8,
        colors = colors,
        // Nine dots and an end mark looked like a broken track (phone test); the number above says the step.
        track = { state ->
            androidx.compose.material3.SliderDefaults.Track(sliderState = state, colors = colors, drawStopIndicator = null)
        },
    )
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.cover_strength_light), fontSize = 13.sp, color = RuwanoMuted, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.cover_strength_strong), fontSize = 13.sp, color = RuwanoMuted)
    }
}

/**
 * C-08: how the cover looks, on a plain drawn figure (never a photo of a person). It follows the style, the
 * strength and the colors choice. Decorative: the choices below it say the same in words.
 */
@Composable
private fun CoverPreview(s: com.ruwano.launcher.core.CoverSettings) {
    val figure = if (s.gray) RuwanoLightGray else RuwanoMagenta
    val back = RuwanoSurfaceHigh
    androidx.compose.foundation.Canvas(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .height(120.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
            .background(back),
    ) {
        val cx = size.width / 2
        val headR = size.height * 0.17f
        val headY = size.height * 0.34f
        val bodyTop = headY + headR * 1.15f
        val bodyW = headR * 3.6f
        val left = cx - bodyW / 2 - 8.dp.toPx()
        val boxW = bodyW + 16.dp.toPx()
        val top = headY - headR - 8.dp.toPx()
        fun inside(x: Float, y: Float): Boolean {
            val dx = x - cx
            val dy = y - headY
            return dx * dx + dy * dy <= headR * headR || (y >= bodyTop && kotlin.math.abs(dx) <= bodyW / 2)
        }
        fun figureAt(alpha: Float, dx: Float, dy: Float) {
            drawCircle(figure, headR, androidx.compose.ui.geometry.Offset(cx + dx, headY + dy), alpha)
            drawRoundRect(
                figure,
                androidx.compose.ui.geometry.Offset(cx - bodyW / 2 + dx, bodyTop + dy),
                androidx.compose.ui.geometry.Size(bodyW, size.height - bodyTop + headR),
                androidx.compose.ui.geometry.CornerRadius(headR, headR),
                alpha = alpha,
            )
        }
        when (s.style) {
            com.ruwano.launcher.core.CoverStyle.Pixelate -> {
                val cell = (3 + s.strength * 2.2f).dp.toPx()
                var y = top
                while (y < size.height) {
                    var x = left
                    while (x < left + boxW) {
                        val c = if (inside(x + cell / 2, y + cell / 2)) figure else back
                        drawRect(c, androidx.compose.ui.geometry.Offset(x, y), androidx.compose.ui.geometry.Size(cell - 1f, cell - 1f))
                        x += cell
                    }
                    y += cell
                }
            }
            // Spread copies at low alpha: a soft figure on every Android version, no RenderEffect needed.
            com.ruwano.launcher.core.CoverStyle.Blur -> {
                val spread = s.strength * 1.6f * density
                for (i in -BLUR_STEPS..BLUR_STEPS) {
                    for (j in -BLUR_STEPS..BLUR_STEPS) figureAt(BLUR_ALPHA, spread * i / BLUR_STEPS, spread * j / BLUR_STEPS)
                }
            }
            com.ruwano.launcher.core.CoverStyle.Black -> drawRect(
                RuwanoBlack, androidx.compose.ui.geometry.Offset(left, top), androidx.compose.ui.geometry.Size(boxW, size.height - top),
            )
            com.ruwano.launcher.core.CoverStyle.Gray -> drawRect(
                RuwanoDarkGray, androidx.compose.ui.geometry.Offset(left, top), androidx.compose.ui.geometry.Size(boxW, size.height - top),
            )
        }
    }
}

private const val BLUR_STEPS = 5
private const val BLUR_ALPHA = 0.05f

/** Time left on a wait, as "11 h 5 min" (X-02). */
@Composable
private fun pendingLeft(at: Long): String {
    val context = androidx.compose.ui.platform.LocalContext.current
    val left = at - com.ruwano.launcher.data.WaitClock.now(context)
    return com.ruwano.launcher.ui.durationText(
        com.ruwano.launcher.core.DurationParts.hoursMinutes(com.ruwano.launcher.core.RemainingTime.of(left)),
    )
}

/** One waiting change and its Cancel, the same look as the list on the Protection page (X-02). */
@Composable
private fun PendingNote(text: String, cancelLabel: Int = R.string.pending_cancel, onCancel: () -> Unit) {
    com.ruwano.launcher.ui.StatusNote(text, RuwanoAmber)
    androidx.compose.material3.TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(cancelLabel), color = RuwanoAccent)
    }
}
