package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted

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
    /** Guardian mode: opens Just for today, as from the same page over another app. */
    onSupport: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize()) {
        // Consumes every touch, so nothing behind the cover can be tapped. A layer under the page, hidden from
        // TalkBack: as the page's clickable parent it merged the title and the reason into one unnamed button.
        Box(
            Modifier
                .matchParentSize()
                .clearAndSetSemantics {}
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) {},
        )
        com.ruwano.launcher.ui.UnavailablePage(
            packageName = app.packageName,
            title = stringResource(R.string.paused_title, app.label),
            body = stringResource(
                if (guardian) R.string.paused_body_guardian else R.string.paused_body_self,
                timeLeftText(untilMs - nowMs),
            ),
            primaryLabel = stringResource(R.string.paused_back),
            onPrimary = onDismiss,
            pinned = {
                if (guardian) {
                    com.ruwano.launcher.ui.TonalButton(stringResource(R.string.settings_support), onSupport)
                    androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                }
            },
            onGuardian = if (guardian) onAskParent else null,
        )
    }
}

/**
 * An app tapped while the Guardian gate keeps apps closed. Turning the filter on adds protection, so it is one tap and
 * needs no PIN, as from the "filter is OFF" notice: a child who had swiped that notice away needed the parent to get the
 * phone back (council, 2026-12-23). When the filter runs and Private DNS goes around it ([bypassed]), turning it on again
 * changes nothing: the text says what does, and the button opens the Protection page.
 */
@Composable
fun GateClosedDialog(bypassed: Boolean, onTurnOn: () -> Unit, onProtection: () -> Unit, onDismiss: () -> Unit) {
    com.ruwano.launcher.ui.DecisionDialog(
        title = null,
        confirmLabel = stringResource(if (bypassed) R.string.gate_open_protection else R.string.fix_vpn),
        onConfirm = if (bypassed) onProtection else onTurnOn,
        dismissLabel = stringResource(R.string.menu_close),
        onDismiss = onDismiss,
    ) { com.ruwano.launcher.ui.DialogText(stringResource(if (bypassed) R.string.blocked_gate_body_dns else R.string.blocked_gate_body)) }
}

/**
 * What Ruwano will be able to see and what it does with it, shown before Android's own prompt or settings
 * screen for a sensitive permission. Going on needs the explicit button; tapping outside only closes it.
 */
@Composable
fun DisclosureDialog(
    title: String,
    body: String,
    continueLabel: String,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    /** Under the text: a line that belongs to this decision, like [ReachNote]. */
    note: @Composable () -> Unit = {},
) {
    // Stacked, full width (DialogActions): coral for a step that turns protection down, the accent otherwise.
    com.ruwano.launcher.ui.DecisionDialog(
        title = title,
        confirmLabel = continueLabel,
        onConfirm = onContinue,
        dismissLabel = stringResource(R.string.vpn_disclosure_cancel),
        onDismiss = onDismiss,
        danger = danger,
    ) {
        com.ruwano.launcher.ui.DialogText(body)
        note()
    }
}

/** Shown before Android's own VPN consent dialog, naming the filtering service (Play policy requires this disclosure). */
@Composable
fun VpnDisclosureDialog(onContinue: () -> Unit, onDismiss: () -> Unit) = DisclosureDialog(
    title = stringResource(R.string.vpn_disclosure_title),
    body = stringResource(R.string.vpn_disclosure_body),
    continueLabel = stringResource(R.string.vpn_disclosure_continue),
    onContinue = onContinue,
    onDismiss = onDismiss,
)

/** "30 min" or "2 h", for daily limits. */
fun minutesText(context: android.content.Context, minutes: Int): String =
    com.ruwano.launcher.ui.durationText(context.resources, com.ruwano.launcher.core.DurationParts.limit(minutes), standalone = true)

/** Choose a daily limit: the offered lengths, or no limit. [onProtection] and [onSystemScreen]: see [ReachNote]. */
@Composable
fun LimitDialog(
    appLabel: String,
    current: Int?,
    onPick: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onProtection: (() -> Unit)? = null,
    onSystemScreen: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotify = com.ruwano.launcher.ui.rememberNotificationAsk()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        title = { Text(stringResource(R.string.limit_pick_title, appLabel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.limit_pick_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                ReachNote(Modifier.padding(top = 8.dp), countsTime = true, onProtection = onProtection, onSystemScreen = onSystemScreen)
                Spacer(Modifier.height(8.dp))
                // The lengths and "No limit" are one radio group for TalkBack.
                Column(Modifier.selectableGroup()) {
                    AppPrefs.LIMIT_MINUTES.forEach { m ->
                        com.ruwano.launcher.ui.ChoiceRow(minutesText(context, m), m == current) { askNotify(); onPick(m) }
                    }
                    com.ruwano.launcher.ui.ChoiceRow(stringResource(R.string.limit_none), current == null) { onPick(null) }
                }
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
    /** Self-lock: showing a hidden app again waits, then asks for a yes. Said before hiding. */
    showingWaits: Boolean = false,
    /** Paused or out of time: Android's app page is not offered, its Open button would go around the pause. */
    closed: Boolean = false,
    /** The app opens after a short breath when tapped in Ruwano. Without [onBreatheFirst] the row is not offered. */
    breatheFirst: Boolean = false,
    onBreatheFirst: (() -> Unit)? = null,
    /** A longer limit waits until midnight (Delay lock). Test mode applies it at once, so the note is not shown. */
    onProtection: () -> Unit = {},
) {
    var pausing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    if (limiting) {
        LimitDialog(
            app.label, limitMin, onPick = { limiting = false; onLimit(it) }, onDismiss = { limiting = false },
            onProtection = onProtection,
        )
        return
    }
    // A pause of a week or more, and hiding, are not one tap away (audit U10): Self-lock cannot undo them at once.
    var longPause by remember { mutableStateOf<Long?>(null) }
    var hiding by remember { mutableStateOf(false) }
    longPause?.let { ms ->
        DisclosureDialog(
            title = stringResource(R.string.confirm_long_pause_title, app.label),
            body = stringResource(R.string.pause_no_early_end),
            continueLabel = stringResource(if (ms >= 30 * DAY_MS) R.string.pause_30d else R.string.pause_7d),
            onContinue = { longPause = null; onPause(ms) },
            onDismiss = { longPause = null },
        )
        return
    }
    if (hiding) {
        DisclosureDialog(
            title = stringResource(R.string.confirm_hide_title, app.label),
            body = stringResource(if (showingWaits) R.string.confirm_hide_body_wait else R.string.confirm_hide_body),
            continueLabel = stringResource(R.string.menu_hide),
            onContinue = { hiding = false; onHide() },
            onDismiss = { hiding = false },
            note = { ReachNote(Modifier.padding(top = 12.dp), onProtection = onProtection) },
        )
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        // The pause lengths can be left for the rest of the menu, not only closed (user control and freedom).
        dismissButton = if (pausing) {
            { TextButton(onClick = { pausing = false }) { Text(stringResource(R.string.setup_back)) } }
        } else {
            null
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, app.label)
                Text(app.label)
            }
        },
        text = {
            // Scrolls with a large font or on a small screen instead of cutting off the last rows.
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (pausing) {
                    // Self-lock has no way to end a pause early: said before a slip onto "30 days" closes the app
                    // for a month (council review of 0.6.12).
                    com.ruwano.launcher.ui.StatusNote(stringResource(R.string.pause_no_early_end), RuwanoAmber, Modifier.padding(bottom = 4.dp))
                    ReachNote(onProtection = onProtection)
                    val hour = 3_600_000L
                    MenuRow(stringResource(R.string.pause_1h)) { onPause(hour) }
                    MenuRow(stringResource(R.string.pause_1d)) { onPause(24 * hour) }
                    MenuRow(stringResource(R.string.pause_7d)) { longPause = 7 * DAY_MS }
                    MenuRow(stringResource(R.string.pause_30d)) { longPause = 30 * DAY_MS }
                } else {
                    if (isFavorite || !favoritesFull) {
                        MenuRow(stringResource(if (isFavorite) R.string.menu_unfavorite else R.string.menu_favorite), onFavorite)
                    } else {
                        // Said, instead of a row that does nothing when tapped.
                        Text(
                            stringResource(R.string.menu_favorites_full, AppPrefs.MAX_FAVORITES),
                            style = MaterialTheme.typography.bodyMedium,
                            color = RuwanoMuted,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    if (canMoveUp) MenuRow(stringResource(R.string.menu_move_up), onMoveUp)
                    if (!guardian) {
                        MenuRow(stringResource(R.string.menu_pause)) { pausing = true }
                        if (onBreatheFirst != null) {
                            MenuRow(stringResource(if (breatheFirst) R.string.menu_breathe_first_off else R.string.menu_breathe_first), onBreatheFirst)
                        }
                        MenuRow(stringResource(R.string.menu_hide)) { hiding = true }
                        MenuRow(
                            if (limitMin == null) {
                                stringResource(R.string.menu_limit)
                            } else {
                                stringResource(R.string.menu_limit_set, minutesText(context, limitMin))
                            },
                        ) { limiting = true }
                        if (limitWaiting != null) {
                            com.ruwano.launcher.ui.StatusNote(
                                stringResource(
                                    R.string.limit_waiting,
                                    if (limitWaiting.minutes > 0) minutesText(context, limitWaiting.minutes) else stringResource(R.string.limit_none),
                                ),
                                RuwanoAmber,
                                Modifier.padding(vertical = 6.dp),
                            )
                        }
                    }
                    if (guardian) {
                        // A breath the person chose before Guardian mode can still be removed: it is their own choice.
                        if (breatheFirst && onBreatheFirst != null) MenuRow(stringResource(R.string.menu_breathe_first_off), onBreatheFirst)
                        MenuRow(stringResource(R.string.menu_guardian_options), onGuardianOptions)
                    } else {
                        if (app.packageName in openContentPackages) {
                            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.menu_open_content), RuwanoAmber, Modifier.padding(vertical = 6.dp))
                        }
                        if (canUninstall) MenuRow(stringResource(R.string.menu_uninstall), null, danger = true, onClick = onUninstall)
                        if (!closed) MenuRow(stringResource(R.string.menu_info), onInfo)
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
    onSystemScreen: () -> Unit = {},
) {
    var removing by remember { mutableStateOf(false) }
    var pausing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    if (limiting) {
        LimitDialog(
            app.label, limitMin, onPick = { limiting = false; onLimit(it) }, onDismiss = { limiting = false },
            onSystemScreen = onSystemScreen,
        )
        return
    }
    if (removing) {
        // One tap next to Pause used to take the app away at once (audit G21).
        DisclosureDialog(
            title = stringResource(R.string.confirm_remove_child_title, app.label),
            body = stringResource(R.string.confirm_remove_child_body),
            continueLabel = stringResource(R.string.menu_remove_child),
            danger = true,
            onContinue = { removing = false; onRemoveFromChild() },
            onDismiss = { removing = false },
        )
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        // The pause lengths can be left for the rest of the menu, not only closed (user control and freedom).
        dismissButton = if (pausing) {
            { TextButton(onClick = { pausing = false }) { Text(stringResource(R.string.setup_back)) } }
        } else {
            null
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, app.label)
                Text(app.label)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.guardian_options_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                Spacer(Modifier.height(4.dp))
                if (pausing) {
                    val hour = 3_600_000L
                    MenuRow(stringResource(R.string.pause_1h)) { onPause(hour) }
                    MenuRow(stringResource(R.string.pause_1d)) { onPause(24 * hour) }
                    MenuRow(stringResource(R.string.pause_7d)) { onPause(7 * 24 * hour) }
                    MenuRow(stringResource(R.string.pause_30d)) { onPause(30 * 24 * hour) }
                } else {
                    MenuRow(stringResource(R.string.menu_pause)) { pausing = true }
                    MenuRow(
                        if (limitMin == null) {
                            stringResource(R.string.menu_limit)
                        } else {
                            stringResource(R.string.menu_limit_set, minutesText(context, limitMin))
                        },
                    ) { limiting = true }
                    MenuRow(stringResource(R.string.menu_remove_child), null, danger = true) { removing = true }
                    if (canUninstall) MenuRow(stringResource(R.string.menu_uninstall), null, danger = true, onClick = onUninstall)
                    MenuRow(stringResource(R.string.menu_info), onInfo)
                }
            }
        },
    )
}

private const val DAY_MS = 24 * 3_600_000L

/**
 * The screen cover's notice before Android's prompt: first what to tap on Android's own screen (it is in the phone's
 * language and warns about passwords and messages, which scared people off), then the full disclosure Play asks for.
 * On Android 9 and lower the prompt has a "Don't show again" box, and ticking it lets the cover start later without
 * the prompt (owner, 2026-12-13).
 */
@androidx.compose.runtime.Composable
fun coverDisclosureBody(): String {
    val help = androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.cover_prompt_help)
    val body = androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.cover_disclosure_body)
    val remember = androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.cover_prompt_remember)
    return if (android.os.Build.VERSION.SDK_INT <= 28) "$help\n\n$remember\n\n$body" else "$help\n\n$body"
}

/**
 * A short breath before an app the person marked "Breathe before it opens" ([com.ruwano.launcher.core.BreatheFirst]).
 * Open waits until the seconds are over, longer late at night; Not now goes back. The app is never closed by this.
 */
@Composable
fun BreatheFirstDialog(app: AppInfo, seconds: Int, onOpen: () -> Unit, onDismiss: () -> Unit) {
    // Keyed by the app: if the dialog is shown for another app without closing first, its wait starts again in full
    // instead of carrying over what was left of the first one.
    var left by remember(app.packageName) { androidx.compose.runtime.mutableIntStateOf(seconds) }
    androidx.compose.runtime.LaunchedEffect(app.packageName) {
        while (left > 0) {
            kotlinx.coroutines.delay(1000)
            left--
        }
    }
    com.ruwano.launcher.ui.DecisionDialog(
        title = stringResource(R.string.breathe_first_title, app.label),
        confirmLabel = stringResource(R.string.breathe_first_open, app.label),
        onConfirm = onOpen,
        dismissLabel = stringResource(R.string.finish_not_now),
        onDismiss = onDismiss,
        confirmEnabled = left == 0,
    ) {
        com.ruwano.launcher.ui.DialogText(stringResource(R.string.breathe_first_body))
        Spacer(Modifier.height(12.dp))
        Text(
            if (left > 0) {
                androidx.compose.ui.res.pluralStringResource(R.plurals.breathe_first_wait, left, left)
            } else {
                stringResource(R.string.breathe_first_ready)
            },
            style = MaterialTheme.typography.headlineSmall,
            color = com.ruwano.launcher.ui.RuwanoWhite,
        )
    }
}
