package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite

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
    Box(
        Modifier
            .fillMaxSize()
            // Consumes every touch, so nothing behind the cover can be tapped.
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) {},
    ) {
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
                if (guardian && onAskParent != null) {
                    Text(stringResource(R.string.paused_ask_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted)
                    com.ruwano.launcher.ui.TonalButton(stringResource(R.string.paused_ask), onAskParent, Modifier.padding(vertical = 8.dp))
                }
            },
        )
    }
}

/**
 * An app tapped while the Guardian gate keeps apps closed. Points to where the filter really is turned on (the
 * Protection page, behind the PIN; audit U7) and opens it.
 */
@Composable
fun GateClosedDialog(onProtection: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onProtection) { Text(stringResource(R.string.gate_open_protection)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.prompt_ok)) } },
        text = { Text(stringResource(R.string.blocked_gate_body_guardian)) },
    )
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
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, color = RuwanoWhite) },
        // A long disclosure scrolls on a small screen instead of pushing the buttons off it.
        text = { Text(body, color = RuwanoLightGray, modifier = Modifier.verticalScroll(rememberScrollState())) },
        // Stacked, full width: the way on is a real button, "Not now" sits under it. Side by side, a long label
        // wrapped and looked like plain text, and the two actions drifted apart (phone test of 0.6.14).
        confirmButton = {
            Column(Modifier.fillMaxWidth()) {
                Button(
                    onClick = onContinue,
                    shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    // Coral for a step that turns protection down, as on the Protection page; the accent otherwise.
                    colors = if (danger) {
                        ButtonDefaults.buttonColors(containerColor = RuwanoCoral, contentColor = RuwanoBlack)
                    } else {
                        com.ruwano.launcher.ui.ruwanoAccentButtonColors()
                    },
                ) { Text(continueLabel, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.vpn_disclosure_cancel), color = RuwanoWhite)
                }
            }
        },
        containerColor = com.ruwano.launcher.ui.RuwanoSurface,
    )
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

/** Choose a daily limit: the offered lengths, or no limit. */
@Composable
fun LimitDialog(appLabel: String, current: Int?, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val askNotify = com.ruwano.launcher.ui.rememberNotificationAsk()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        title = { Text(stringResource(R.string.limit_pick_title, appLabel)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.limit_pick_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
                Spacer(Modifier.height(8.dp))
                AppPrefs.LIMIT_MINUTES.forEach { m ->
                    com.ruwano.launcher.ui.ChoiceRow(minutesText(context, m), m == current) { askNotify(); onPick(m) }
                }
                com.ruwano.launcher.ui.ChoiceRow(stringResource(R.string.limit_none), current == null) { onPick(null) }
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
    /** A longer limit waits until midnight (Delay lock). Test mode applies it at once, so the note is not shown. */
) {
    var pausing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    if (limiting) {
        LimitDialog(app.label, limitMin, onPick = { limiting = false; onLimit(it) }, onDismiss = { limiting = false })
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
            body = stringResource(R.string.confirm_hide_body),
            continueLabel = stringResource(R.string.menu_hide),
            onContinue = { hiding = false; onHide() },
            onDismiss = { hiding = false },
        )
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.menu_close)) } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName)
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
                        MenuRow(stringResource(R.string.menu_guardian_options), onGuardianOptions)
                    } else {
                        if (app.packageName in openContentPackages) {
                            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.menu_open_content), RuwanoAmber, Modifier.padding(vertical = 6.dp))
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
    var removing by remember { mutableStateOf(false) }
    var pausing by remember { mutableStateOf(false) }
    var limiting by remember { mutableStateOf(false) }
    if (limiting) {
        LimitDialog(app.label, limitMin, onPick = { limiting = false; onLimit(it) }, onDismiss = { limiting = false })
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
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName)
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
                    MenuRow(stringResource(R.string.menu_remove_child)) { removing = true }
                    if (canUninstall) MenuRow(stringResource(R.string.menu_uninstall), onUninstall)
                    MenuRow(stringResource(R.string.menu_info), onInfo)
                }
            }
        },
    )
}

private const val DAY_MS = 24 * 3_600_000L
