package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.ui.CardDivider
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoBrand
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoDarkGray
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMagenta
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.SwitchRow

@Composable
fun SettingsPage(
    mode: Mode,
    protectionOff: Boolean = false,
    showIcons: Boolean,
    onShowIcons: (Boolean) -> Unit,
    showAllApps: Boolean = false,
    onShowAllApps: (Boolean) -> Unit = {},
    showSupport: Boolean = false,
    onShowSupport: (Boolean) -> Unit = {},
    ownReminders: Boolean = true,
    onOwnReminders: (Boolean) -> Unit = {},
    onSupport: () -> Unit,
    onHidden: () -> Unit,
    onHelp: () -> Unit,
    onLanguage: () -> Unit,
    onPrivacy: () -> Unit,
    onProtection: () -> Unit,
    onReplayTutorial: () -> Unit,
    onBack: () -> Unit,
    /** Ruwano's WhatsApp channel, or null while there is no link ([com.ruwano.launcher.core.ChannelLink]). */
    channelAddress: String? = com.ruwano.launcher.core.ChannelLink.address(),
    onChannel: (android.content.Intent) -> Unit = {},
) {
    PageFrame(stringResource(R.string.settings_title), onBack) {
        // One row: everything that protects the phone (filter, list, cover, guard) lives on Protection, with its
        // state, so Settings does not repeat half of it (owner's review). The row names the mode in use.
        val modeName = stringResource(
            when {
                protectionOff -> R.string.protection_off_short
                mode == Mode.Guardian -> R.string.protection_mode_guardian
                else -> R.string.protection_mode_test
            },
        )
        // First: the page that helps in a hard moment is the one to find fastest (Home shows it only when asked to, below).
        RuwanoCard {
            // Its name alone does not say that this is the help: the row does (council, 2026-12-23).
            MenuRow(stringResource(R.string.settings_support), stringResource(R.string.settings_support_value), onSupport)
            CardDivider()
            MenuRow(stringResource(R.string.settings_protection), modeName, onProtection)
        }

        SectionLabel(stringResource(R.string.settings_group_general))
        RuwanoCard {
            ShowIconsRow(showIcons, onShowIcons)
            CardDivider()
            SwitchRow(stringResource(R.string.settings_show_all_apps), showAllApps, onShowAllApps)
            CardDivider()
            SwitchRow(
                stringResource(R.string.settings_show_support),
                showSupport,
                onShowSupport,
                hint = stringResource(R.string.settings_show_support_desc),
            )
            CardDivider()
            SwitchRow(
                stringResource(R.string.settings_own_reminders),
                ownReminders,
                onOwnReminders,
                hint = stringResource(R.string.settings_own_reminders_desc),
            )
            CardDivider()
            // The current language, like Protection names its mode: a row that opens a choice shows the choice.
            val language = when (com.ruwano.launcher.data.AppLanguage.current(androidx.compose.ui.platform.LocalContext.current)) {
                null -> stringResource(R.string.language_system)
                "ar" -> "العربية"
                else -> "English"
            }
            MenuRow(stringResource(R.string.settings_language), language, onLanguage)
            CardDivider()
            MenuRow(stringResource(R.string.settings_privacy), onPrivacy)
            // Rows of the trial only, last: every row both modes share keeps its place when the mode changes (owner's
            // phone test, 2026-12-16). Guardian mode: the switch lives on Protection only, behind the PIN, with the
            // other protections. Here it was a switch the child could not use: tapping it asked for the PIN (owner's
            // UX review, 2026-12-15).
            if (mode != Mode.Guardian) {
                CardDivider()
                QuietNotificationsRow(onProtection = onProtection)
                CardDivider()
                MenuRow(stringResource(R.string.settings_hidden), onHidden)
            }
        }

        SectionLabel(stringResource(R.string.settings_group_help))
        RuwanoCard {
            MenuRow(stringResource(R.string.settings_help), onHelp)
            CardDivider()
            MenuRow(stringResource(R.string.settings_replay_tutorial), onReplayTutorial)
            // Not with a Guardian: the phone may be a child's, and the channel is for adults.
            if (mode != Mode.Guardian) {
                CardDivider()
                ChannelRow(channelAddress, onChannel)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Ruwano's channel on WhatsApp: posts, and the dates of the 3-month groups. What others may see is said before WhatsApp opens. With no
 * [address] yet the row is there all the same (owner, 2026-12-24) and says that the channel is not open.
 */
@Composable
private fun ChannelRow(address: String?, onOpen: (android.content.Intent) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var ask by remember { mutableStateOf(false) }
    if (ask && address == null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text(stringResource(R.string.channel_title), color = RuwanoWhite) },
            text = { com.ruwano.launcher.ui.DialogText(stringResource(R.string.channel_none)) },
            confirmButton = { com.ruwano.launcher.ui.TextAction(stringResource(R.string.breathe_done)) { ask = false } },
            containerColor = com.ruwano.launcher.ui.RuwanoSurface,
        )
    } else if (ask && address != null) {
        DisclosureDialog(
            title = stringResource(R.string.channel_title),
            body = stringResource(R.string.channel_body),
            continueLabel = stringResource(R.string.channel_open),
            onContinue = {
                ask = false
                val view = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(address))
                onOpen(view.setPackage(whatsAppPackage(context) ?: WHATSAPP_PACKAGES.first()))
            },
            onDismiss = { ask = false },
        )
    }
    MenuRow(stringResource(R.string.channel_title)) { ask = true }
}

/**
 * Quiet notifications. On only while Android really lets Ruwano see notifications (read again on every return), so
 * the switch never claims more than it does. Turning it on shows the disclosure first, then Android's own screen.
 */
@Composable
internal fun QuietNotificationsRow(offNeedsPin: Boolean = false, onProtection: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs by com.ruwano.launcher.data.AppPrefsStore.prefs.collectAsStateWithLifecycle()
    var check by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { check++ }
    val access = remember(check) { com.ruwano.launcher.data.QuietNotificationService.hasAccess(context) }
    var disclose by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    if (confirmOff) {
        // Not one tap: notices of apps that are not available would show again (audit G21).
        if (offNeedsPin) {
            // Without the PIN a child turned it off in one tap, and notices of closed apps reached them again.
            DisclosureDialog(
                title = stringResource(R.string.confirm_quiet_off_title),
                body = stringResource(R.string.quiet_off_guardian_body),
                continueLabel = stringResource(R.string.settings_protection),
                onContinue = {
                    confirmOff = false
                    onProtection()
                },
                onDismiss = { confirmOff = false },
            )
        } else {
            DisclosureDialog(
                title = stringResource(R.string.confirm_quiet_off_title),
                body = stringResource(R.string.confirm_quiet_off_body),
                continueLabel = stringResource(R.string.quiet_turn_off),
                danger = true,
                onContinue = {
                    confirmOff = false
                    com.ruwano.launcher.data.AppPrefsStore.update { it.setQuietNotifications(false) }
                },
                onDismiss = { confirmOff = false },
            )
        }
    }
    if (disclose) {
        DisclosureDialog(
            title = stringResource(R.string.quiet_disclosure_title),
            body = stringResource(R.string.quiet_disclosure_body),
            continueLabel = stringResource(R.string.quiet_disclosure_continue),
            onContinue = {
                disclose = false
                com.ruwano.launcher.data.AppPrefsStore.update { it.setQuietNotifications(true) }
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            onDismiss = { disclose = false },
        )
    }
    SwitchRow(
        stringResource(R.string.settings_quiet),
        prefs.quietNotifications && access,
        { on ->
            when {
                !on -> confirmOff = true
                access -> com.ruwano.launcher.data.AppPrefsStore.update { it.setQuietNotifications(true) }
                else -> disclose = true
            }
        },
        hint = stringResource(R.string.settings_quiet_hint),
    )
}

/** Opt-in app icons (off by default: DESIGN.md's text-only launcher). */
@Composable
private fun ShowIconsRow(on: Boolean, onChange: (Boolean) -> Unit) {
    SwitchRow(stringResource(R.string.settings_show_icons), on, onChange)
}

/**
 * "Cover people on screen" (from Satr). Android asks before sharing the screen each time it starts, and shows
 * its own mark while it runs. Needs "display over other apps" for the covers. Turning it on goes to
 * [onTurnOn], which asks for the apps first when none are chosen; [disclose] shows the notice before Android's
 * screen-sharing question.
 */
@Composable
private fun ScreenCoverRow(
    disclose: Boolean,
    onDisclose: (Boolean) -> Unit,
    label: String,
    onSystemScreen: () -> Unit,
    onTurnOn: () -> Unit,
) {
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
    // Read again on every return from Android's settings screen, or a granted permission still looks missing.
    var overlayCheck by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { overlayCheck++ }
    val needsOverlay = remember(overlayCheck) { !android.provider.Settings.canDrawOverlays(context) }
    // Android's own screen-sharing prompt is reached only through this notice (Play: prominent disclosure
    // and consent before capture). It is shown every time, as Android asks every time.
    if (disclose) {
        DisclosureDialog(
            title = stringResource(R.string.cover_disclosure_title),
            body = coverDisclosureBody(),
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
                    // An Android screen opened from Protection: coming back stays there (P2), no new PIN.
                    onSystemScreen()
                    // In Guardian mode this row is on the PIN-protected Protection page only, and the Settings guard
                    // covers "Display over other apps": the guardian gets the same short window as from Protection.
                    com.ruwano.launcher.data.GuardState.pass.grant(
                        com.ruwano.launcher.core.GuardPass.Kind.Overlay,
                        com.ruwano.launcher.core.GuardPass.OVERLAY_MS,
                    )
                    context.startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + context.packageName),
                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    com.ruwano.launcher.data.SystemScreens.noteOpened()
                }
                else -> onTurnOn()
            }
        },
        hint = stringResource(R.string.cover_subtitle),
    ) {
        if (needsOverlay) {
            Text(stringResource(R.string.cover_needs_overlay), style = MaterialTheme.typography.bodyMedium, color = RuwanoAmber)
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

/** The cover on the Protection page: one row with its real state and what is chosen, which opens [CoverPage]. */
@Composable
internal fun CoverRow(onOpen: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s by remember(context) { com.ruwano.launcher.data.screen.CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    val state = stringResource(if (running) R.string.cover_state_on else R.string.cover_state_off)
    com.ruwano.launcher.ui.protection.PageRow(
        stringResource(R.string.cover_title),
        if (running) state + " · " + coverSummary(s) else state,
        ok = if (running) true else null,
        state = true,
        onOpen = onOpen,
    )
}

/**
 * The cover's page, opened from Protection only (behind the PIN in Guardian mode). First whom it covers: that choice sat
 * under "Cover options" after four lines of text (owner, 2026-12-23). Then the switch and the apps, then the rest.
 * [onSystemScreen]: an Android settings screen is about to open from here (the Protection page keeps its PIN).
 */
@Composable
internal fun CoverPage(onSystemScreen: () -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val s by remember(context) { com.ruwano.launcher.data.screen.CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    // C-02: a choice that covers less waits in Delay lock (X-01); the rest apply at once.
    // Read again when the choices change (a waiting change applied) and every half minute (cancelled or missed
    // elsewhere), so a change that no longer waits does not stay on this screen.
    val tick = com.ruwano.launcher.ui.rememberTick()
    var pendingAt by remember(s, tick) { mutableStateOf(com.ruwano.launcher.data.screen.CoverSettingsStore.pendingAt(context)) }
    fun change(f: (com.ruwano.launcher.core.CoverSettings) -> com.ruwano.launcher.core.CoverSettings) {
        pendingAt = com.ruwano.launcher.data.screen.CoverSettingsStore.request(context, f)
    }
    val title = stringResource(R.string.cover_title)
    val scroll = androidx.compose.foundation.rememberScrollState()
    com.ruwano.launcher.ui.PageBackBar(onBack, title, com.ruwano.launcher.ui.titleScrolledAway(scroll))
    Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
        com.ruwano.launcher.ui.PageTitle(title)
        // A choice that waits is said on top: the old one alone looked as if the tap was lost.
        pendingAt?.let { at ->
            PendingNote(stringResource(R.string.pending_cover_options, pendingLeft(at)), R.string.pending_cancel_options) {
                com.ruwano.launcher.data.screen.CoverSettingsStore.cancelPending(context)
                pendingAt = null
            }
        }
        SectionLabel(stringResource(R.string.cover_gender), first = pendingAt == null)
        CoverWhom(s.gender) { g -> change { it.copy(gender = g) } }
        Spacer(Modifier.height(24.dp))
        RuwanoCard { CoverSwitchAndApps(s, title, onSystemScreen, ::change) }
        SectionLabel(stringResource(R.string.cover_options))
        RuwanoCard(padded = true) { CoverOptions(s, ::change) }
        Spacer(Modifier.height(24.dp))
    }
}

/** Everyone, Women or Men, as three cards in words. No figures: Ruwano is a text launcher. */
@Composable
private fun CoverWhom(gender: com.ruwano.launcher.core.CoverGender, onPick: (com.ruwano.launcher.core.CoverGender) -> Unit) {
    Column(Modifier.selectableGroup(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        com.ruwano.launcher.core.CoverGender.entries.forEach { g ->
            com.ruwano.launcher.ui.setup.ChoiceCard(
                selected = g == gender,
                title = stringResource(GENDER_LABELS[g.ordinal]),
                description = "",
                onClick = { onPick(g) },
            )
        }
    }
    Text(
        stringResource(R.string.cover_gender_note),
        style = MaterialTheme.typography.bodyMedium,
        color = RuwanoMuted,
        modifier = Modifier.padding(top = 10.dp),
    )
}

/** The switch, the apps it works in, its reminder and its helper: one card. */
@Composable
private fun CoverSwitchAndApps(
    s: com.ruwano.launcher.core.CoverSettings,
    label: String,
    onSystemScreen: () -> Unit,
    change: ((com.ruwano.launcher.core.CoverSettings) -> com.ruwano.launcher.core.CoverSettings) -> Unit,
) {
    var picking by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PICK_NONE) }
    var disclose by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // The person chooses the apps before the cover first works (owner, 2026-11-17): a cover in every app was the
    // default before, and most people want it where they meet pictures, not in their bank or calendar.
    ScreenCoverRow(disclose, { disclose = it }, label, onSystemScreen) { if (s.apps.isEmpty()) picking = PICK_TO_START else disclose = true }
    val running by com.ruwano.launcher.data.screen.ScreenCoverService.running.collectAsStateWithLifecycle()
    CoverAppsBlock(s, running, onChoose = { picking = PICK_TO_CHANGE }, onSystemScreen = onSystemScreen)
    // C-10: turning the reminder off covers less, so it waits like the rest (C-02).
    CoverRemindRow(s, change)
    CoverScrollRow(onSystemScreen)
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

/**
 * The cover's other choices (C-03): what to catch on a person and how easily, what is always covered (explicit
 * pictures), and how the cover looks. A change shows on the running cover at once; one that covers less waits in Delay
 * lock (C-02): [change] asks for it.
 */
@Composable
private fun CoverOptions(
    s: com.ruwano.launcher.core.CoverSettings,
    change: ((com.ruwano.launcher.core.CoverSettings) -> com.ruwano.launcher.core.CoverSettings) -> Unit,
) {
    OptionLabel(R.string.cover_who)
    // C-04: three long answers read better as radio rows than as squeezed segments.
    Column(Modifier.selectableGroup()) {
        WHO_LABELS.forEachIndexed { i, label ->
            RadioLine(stringResource(label), s.who.ordinal == i) {
                change { it.copy(who = com.ruwano.launcher.core.CoverWho.entries[i]) }
            }
        }
    }
    OptionLabel(R.string.cover_sens, sensitivityHint(s.gender))
    Segments(
        listOf(R.string.cover_sens_highest, R.string.cover_sens_high, R.string.cover_sens_low),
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
    Segments(STYLE_LABELS, s.style.ordinal) { i -> change { it.copy(style = com.ruwano.launcher.core.CoverStyle.entries[i]) } }
    val pictured = s.style == com.ruwano.launcher.core.CoverStyle.Pixelate || s.style == com.ruwano.launcher.core.CoverStyle.Blur
    if (pictured) {
        CoverStrength(s.strength) { v -> change { it.copy(strength = v) } }
        OptionLabel(R.string.cover_colors)
        Segments(listOf(R.string.cover_colors_keep, R.string.cover_colors_none), if (s.gray) 1 else 0) { i ->
            change { it.copy(gray = i == 1) }
        }
    }
}

/** The names of the choices, in the order of their enums. */
private val GENDER_LABELS = listOf(R.string.cover_gender_all, R.string.cover_gender_women, R.string.cover_gender_men)
private val WHO_LABELS = listOf(R.string.cover_who_both, R.string.cover_who_faces, R.string.cover_who_people)
private val STYLE_LABELS =
    listOf(R.string.cover_style_pixelate, R.string.cover_style_blur, R.string.cover_style_black, R.string.cover_style_gray)

/** What is chosen, for the closed row: "Women · Faces and people · Blur". */
@Composable
private fun coverSummary(s: com.ruwano.launcher.core.CoverSettings): String = stringResource(
    R.string.cover_options_summary,
    stringResource(GENDER_LABELS[s.gender.ordinal]),
    stringResource(WHO_LABELS[s.who.ordinal]),
    stringResource(STYLE_LABELS[s.style.ordinal]),
)

/** With women or men chosen, a higher sensitivity trades one mistake for the other, and says which. */
private fun sensitivityHint(g: com.ruwano.launcher.core.CoverGender): Int = when (g) {
    com.ruwano.launcher.core.CoverGender.All -> R.string.cover_sens_hint
    com.ruwano.launcher.core.CoverGender.Women -> R.string.cover_sens_hint_women
    com.ruwano.launcher.core.CoverGender.Men -> R.string.cover_sens_hint_men
}

/**
 * A row that opens and closes a part of this page in place: an arrow that points down (up when open), never the
 * side chevron, which means "opens another page". TalkBack hears whether it is open.
 */
@Composable
internal fun ExpandRow(
    text: String,
    open: Boolean,
    summary: String? = null,
    summaryColor: androidx.compose.ui.graphics.Color = RuwanoMuted,
    /** The row is also the title of what it opens (a question on Help): TalkBack can jump from one to the next. */
    heading: Boolean = false,
    onClick: () -> Unit,
) {
    val inset = com.ruwano.launcher.ui.LocalRowInset.current
    val state = stringResource(if (open) R.string.state_expanded else R.string.state_collapsed)
    androidx.compose.foundation.layout.Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .semantics {
                stateDescription = state
                if (heading) heading()
            }
            .padding(horizontal = inset, vertical = 10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
            if (summary != null) Text(summary, style = MaterialTheme.typography.bodyMedium, color = summaryColor)
        }
        androidx.compose.material3.Icon(
            if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = RuwanoMuted,
            modifier = Modifier.padding(start = 8.dp).size(22.dp),
        )
    }
}

/**
 * A group title inside the cover options (C-03): what to catch, always cover, how it looks. Muted like every section
 * label: violet text is what can be tapped.
 */
@Composable
private fun OptionsGroup(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelLarge,
        color = RuwanoMuted,
        modifier = Modifier.padding(top = 24.dp).semantics { heading() },
    )
}

@Composable
private fun OptionLabel(title: Int, hint: Int? = null) {
    // A heading: TalkBack's radio buttons under it ("Women", "Faces only") do not say which question they answer.
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = RuwanoWhite,
        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
    )
    if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted)
}

@Composable
private fun Segments(labels: List<Int>, selected: Int, onPick: (Int) -> Unit) =
    com.ruwano.launcher.ui.SegmentedChoice(labels.map { stringResource(it) }, selected, onPick)

/** One answer of a short list (C-04): the whole row is the touch target, and TalkBack reads it as a radio button. */
@Composable
private fun RadioLine(text: String, on: Boolean, onPick: () -> Unit) {
    com.ruwano.launcher.ui.ChoiceRow(text, on, onPick)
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
        // Every drag event lands here: only a new step is passed on (each one is a change of the saved settings).
        onValueChange = { v -> kotlin.math.round(v).toInt().coerceIn(1, 10).let { if (it != value) onChange(it) } },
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
        Text(stringResource(R.string.cover_strength_light), style = MaterialTheme.typography.bodySmall, color = RuwanoMuted, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.cover_strength_strong), style = MaterialTheme.typography.bodySmall, color = RuwanoMuted)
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
            .clip(com.ruwano.launcher.ui.RuwanoButtonShape)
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
    val tick = com.ruwano.launcher.ui.rememberTick()
    val left = androidx.compose.runtime.remember(tick, at) { at - com.ruwano.launcher.data.WaitClock.now(context) }
    return com.ruwano.launcher.ui.durationText(
        com.ruwano.launcher.core.DurationParts.waitLeft(left),
    )
}

/** One waiting change and its Cancel, the same look as the list on the Protection page (X-02). */
@Composable
private fun PendingNote(text: String, cancelLabel: Int = R.string.pending_cancel, onCancel: () -> Unit) {
    com.ruwano.launcher.ui.StatusNote(text, RuwanoAmber)
    com.ruwano.launcher.ui.TextAction(stringResource(cancelLabel), onClick = onCancel)
}
