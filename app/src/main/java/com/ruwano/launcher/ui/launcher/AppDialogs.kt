package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.CoverAppIcon
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.ruwanoAccentButtonColors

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
            .background(RuwanoBlack)
            // Consumes every touch, so nothing behind the cover can be tapped.
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) {}
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        CoverAppIcon(app.packageName)
        Text(stringResource(R.string.paused_title, app.label), fontSize = 26.sp, lineHeight = 32.sp, color = RuwanoWhite)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(
                if (guardian) R.string.paused_body_guardian else R.string.paused_body_self,
                timeLeftText(untilMs - nowMs),
            ),
            fontSize = 18.sp,
            lineHeight = 26.sp,
            color = RuwanoLightGray,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            colors = ruwanoAccentButtonColors(),
        ) { Text(stringResource(R.string.paused_back)) }
        if (guardian && onAskParent != null) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.paused_ask_hint), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
            OutlinedButton(
                onClick = onAskParent,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, com.ruwano.launcher.ui.RuwanoOutline),
            ) { Text(stringResource(R.string.paused_ask), color = RuwanoWhite) }
        }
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
        title = { Text(title, color = RuwanoWhite) },
        text = { Text(body, color = RuwanoLightGray) },
        confirmButton = { TextButton(onClick = onContinue) { Text(continueLabel, color = RuwanoWhite) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.vpn_disclosure_cancel), color = RuwanoLightGray) } },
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
    com.ruwano.launcher.ui.durationText(context.resources, com.ruwano.launcher.core.DurationParts.limit(minutes), standalone = true)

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
                Text(stringResource(R.string.limit_pick_hint), fontSize = 15.sp, color = RuwanoLightGray)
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
                    Text(stringResource(R.string.pause_no_early_end), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoAmber)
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
                Text(stringResource(R.string.guardian_options_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoLightGray)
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
