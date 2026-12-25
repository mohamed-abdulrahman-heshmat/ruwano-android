package com.ruwano.launcher.ui.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.NoticeAccess
import com.ruwano.launcher.core.NoticeRules
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.OwnNotices
import com.ruwano.launcher.data.QuietNotificationService
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.ui.ArrowAction
import com.ruwano.launcher.ui.DecisionDialog
import com.ruwano.launcher.ui.DialogText
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.SmallButton
import com.ruwano.launcher.ui.StatusKind
import com.ruwano.launcher.ui.StatusNote
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.rememberNotificationAsk

/** What Android lets Ruwano show, read again on every return to the page. */
@Composable
internal fun rememberNoticeAccess(): NoticeAccess {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    return remember(refresh) { OwnNotices.access(context) }
}

/** Whether Android lets Ruwano see notifications, read again on every return. */
@Composable
internal fun rememberListenerAccess(): Boolean {
    val context = LocalContext.current
    var check by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check++ }
    return remember(check) { QuietNotificationService.hasAccess(context) }
}

/** The dialog before the alerts stop: protection could stop and nothing would say so. */
@Composable
internal fun NoticesOffDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = DecisionDialog(
    title = stringResource(R.string.notices_alerts_off_title),
    confirmLabel = stringResource(R.string.notices_alerts_off_confirm),
    onConfirm = onConfirm,
    dismissLabel = stringResource(R.string.notices_alerts_keep),
    onDismiss = onDismiss,
    kind = com.ruwano.launcher.ui.DecisionKind.Protect,
) { DialogText(stringResource(R.string.notices_alerts_off_body)) }

/**
 * "Ruwano's notifications": one switch for its reminders and its protection alerts.
 *
 * @param onPin with a Guardian: asks for the PIN, then [NoticesOffDialog] follows. Null: the dialog shows here.
 * @param onPagePin with a Guardian: asks for the PIN, then Android's page of the protection notice opens. Null: it opens
 * at once.
 * @param noticeHeld a protection service is running, so its notice is up.
 */
@Composable
internal fun OwnNoticesSwitch(
    onPin: (() -> Unit)?,
    access: NoticeAccess = rememberNoticeAccess(),
    onPagePin: (() -> Unit)? = null,
    noticeHeld: Boolean = com.ruwano.launcher.data.protectionNoticeHeld(),
) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    LaunchedEffect(access) { OwnNotices.noteAndroidState(context) }
    val askPermission = rememberNotificationAsk()
    var ask by rememberSaveable { mutableStateOf(false) }
    if (ask) {
        NoticesOffDialog(
            onConfirm = {
                ask = false
                OwnNotices.setOn(context, false)
            },
            onDismiss = { ask = false },
        )
    }
    val on = NoticeRules.ownOn(prefs.ownNotices, access)
    SwitchRow(
        stringResource(R.string.notices_title),
        on,
        { turnOn ->
            if (!turnOn) {
                if (onPin != null) onPin() else ask = true
            } else {
                OwnNotices.setOn(context, true)
                // Android 13 and newer: its own question first, when it can still be asked.
                val mayAsk = !access.app && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                when {
                    mayAsk -> askPermission()
                    !access.app || !access.reminders -> open(context, OwnNotices.appPage(context))
                    !access.alerts -> open(context, OwnNotices.alertsPage(context))
                }
            }
        },
        hint = stringResource(if (onPin != null) R.string.notices_hint_pin else R.string.notices_hint),
    ) {
        // Wanted, and off in Android: why the switch is off.
        if (prefs.ownNotices && !on) {
            StatusNote(stringResource(R.string.notices_off_in_android), StatusKind.Warning, style = MaterialTheme.typography.bodySmall)
        }
        // Off, and one notice still shows: said here, with the way to Android's switch for it. Without this the switch
        // seemed to do nothing (owner's phone test, 2026-12-25).
        if (!on && noticeHeld && access.app && OwnNotices.protectionNoticeAllowed(context)) {
            StatusNote(stringResource(R.string.notices_protection_stays), StatusKind.Neutral, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(RuwanoSpace12))
            ArrowAction(stringResource(R.string.notices_protection_settings), {
                if (onPagePin != null) onPagePin() else open(context, OwnNotices.protectionPage(context))
            })
            if (onPagePin != null) {
                Text(stringResource(R.string.asks_for_pin), style = MaterialTheme.typography.bodySmall, color = RuwanoTextSecondary)
            }
        }
    }
}

/**
 * "Other apps' notifications": on, they come through. Off only while Android really gives the access, so the switch never claims
 * more than it does; until then the choice is kept and the row says what is missing.
 *
 * @param mayBeGreyedOut Android may refuse the access until it is allowed on Ruwano's App info page.
 */
@Composable
internal fun OtherNoticesSwitch(
    access: Boolean = rememberListenerAccess(),
    mayBeGreyedOut: Boolean = SystemScreens.mayBeRestricted(LocalContext.current),
) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    var disclose by rememberSaveable { mutableStateOf(false) }
    val waiting = !prefs.otherNotices && !access
    if (disclose) {
        DisclosureDialog(
            title = stringResource(R.string.quiet_disclosure_title),
            body = stringResource(R.string.silenced_disclosure_body),
            continueLabel = stringResource(R.string.quiet_disclosure_continue),
            onContinue = {
                disclose = false
                AppPrefsStore.update { it.setOtherNotices(false) }
                open(context, SystemScreens.notificationAccess())
            },
            onDismiss = {
                disclose = false
                AppPrefsStore.update { it.setOtherNotices(true) }
            },
        )
    }
    SwitchRow(
        stringResource(R.string.silenced_title),
        prefs.otherNotices || !access,
        { turnOn ->
            if (turnOn || access) {
                AppPrefsStore.update { it.setOtherNotices(turnOn) }
                QuietNotificationService.refresh(context)
            } else {
                disclose = true
            }
        },
        hint = stringResource(R.string.silenced_hint),
    ) {
        if (waiting) {
            StatusNote(stringResource(R.string.silenced_no_access), StatusKind.Warning, style = MaterialTheme.typography.bodySmall)
            if (mayBeGreyedOut) {
                Spacer(Modifier.height(RuwanoSpace12))
                Text(stringResource(R.string.silenced_greyed_out), style = MaterialTheme.typography.bodySmall, color = RuwanoTextSecondary)
                Spacer(Modifier.height(RuwanoSpace12))
                SmallButton(stringResource(R.string.silenced_app_info), { open(context, SystemScreens.ownAppInfo(context)) })
            }
        }
    }
}

private fun open(context: android.content.Context, pages: List<Intent>) {
    if (!SystemScreens.open(context, pages)) Toast.makeText(context, R.string.screen_not_available, Toast.LENGTH_LONG).show()
}
