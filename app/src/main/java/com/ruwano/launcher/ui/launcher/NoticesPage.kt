package com.ruwano.launcher.ui.launcher

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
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
import com.ruwano.launcher.core.NoticeTap
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.OwnNotices
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.ui.CardDivider
import com.ruwano.launcher.ui.DecisionDialog
import com.ruwano.launcher.ui.DialogText
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.StatusKind
import com.ruwano.launcher.ui.StatusNote
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.protection.PageRow
import com.ruwano.launcher.ui.rememberNotificationAsk

/** What Android lets Ruwano show, read again on every return to the page. */
@Composable
internal fun rememberNoticeAccess(): NoticeAccess {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    return remember(refresh) { OwnNotices.access(context) }
}

/** "Ruwano's notifications", opened from Settings in the trial. With a Guardian it is a page of Protection, behind the PIN. */
@Composable
internal fun NoticesPage(onBack: () -> Unit) = PageFrame(stringResource(R.string.notices_title), onBack) {
    NoticesContent(showReminders = true)
}

/**
 * @param showReminders false with a Guardian: the reminders are not protection, and their switch stays in Settings.
 * @param onSystemScreen Android's settings are about to open from here, so Protection is still open on return.
 */
@Composable
internal fun NoticesContent(showReminders: Boolean, onSystemScreen: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val access = rememberNoticeAccess()
    LaunchedEffect(access) { OwnNotices.noteAndroidState(context) }
    val askPermission = rememberNotificationAsk()
    fun open(pages: List<Intent>) {
        onSystemScreen()
        if (!SystemScreens.open(context, pages)) Toast.makeText(context, R.string.screen_not_available, Toast.LENGTH_LONG).show()
    }
    NoticesBody(
        access = access,
        reminders = prefs.ownReminders,
        alerts = prefs.protectionAlerts,
        showReminders = showReminders,
        onAllow = {
            // Android 13 and newer: its own question first, when it can still be asked.
            if (mayNeedPermission(context)) {
                onSystemScreen()
                askPermission()
            } else {
                open(OwnNotices.appPage(context))
            }
        },
        onReminders = { on, toAndroid ->
            OwnNotices.setReminders(context, on)
            // Several channels: the page that has them all.
            if (toAndroid) open(OwnNotices.appPage(context))
        },
        onAlerts = { on, toAndroid ->
            OwnNotices.setAlerts(context, on)
            if (toAndroid) open(OwnNotices.alertsPage(context))
        },
        onNotice = { open(OwnNotices.protectionPage(context)) },
    )
}

private fun mayNeedPermission(context: Context): Boolean = Build.VERSION.SDK_INT >= 33 &&
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

/** The page itself. The second value of [onReminders] and [onAlerts]: Android's page is needed too. */
@Composable
internal fun NoticesBody(
    access: NoticeAccess,
    reminders: Boolean,
    alerts: Boolean,
    showReminders: Boolean,
    onAllow: () -> Unit,
    onReminders: (Boolean, Boolean) -> Unit,
    onAlerts: (Boolean, Boolean) -> Unit,
    onNotice: () -> Unit,
) {
    var ask by rememberSaveable { mutableStateOf(false) }
    if (ask) {
        DecisionDialog(
            title = stringResource(R.string.notices_alerts_off_title),
            confirmLabel = stringResource(R.string.notices_alerts_off_confirm),
            onConfirm = {
                ask = false
                onAlerts(false, false)
            },
            dismissLabel = stringResource(R.string.notices_alerts_keep),
            onDismiss = { ask = false },
            kind = com.ruwano.launcher.ui.DecisionKind.Protect,
        ) { DialogText(stringResource(R.string.notices_alerts_off_body)) }
    }
    if (!access.app) {
        RuwanoCard(padded = true) {
            StatusNote(stringResource(R.string.notices_off_android), StatusKind.Warning)
            Spacer(Modifier.height(RuwanoSpace12))
            PrimaryButton(stringResource(R.string.help_notice_button), onAllow)
        }
        Spacer(Modifier.height(RuwanoSpace12))
    }
    RuwanoCard {
        if (showReminders) {
            NoticeSwitch(
                R.string.settings_own_reminders,
                R.string.settings_own_reminders_desc,
                saved = reminders,
                on = NoticeRules.remindersOn(reminders, access),
                access = access,
            ) { turnOn ->
                val tap = NoticeRules.tap(turnOn, access, access.reminders, guards = false)
                if (tap != NoticeTap.Nothing) onReminders(turnOn, tap == NoticeTap.SaveAndOpenAndroid)
            }
            CardDivider()
        }
        NoticeSwitch(
            R.string.alert_channel,
            R.string.alert_channel_desc,
            saved = alerts,
            on = NoticeRules.alertsOn(alerts, access),
            access = access,
        ) { turnOn ->
            when (val tap = NoticeRules.tap(turnOn, access, access.alerts, guards = true)) {
                NoticeTap.Nothing -> Unit
                NoticeTap.AskFirst -> ask = true
                else -> onAlerts(turnOn, tap == NoticeTap.SaveAndOpenAndroid)
            }
        }
        CardDivider()
        // A state and an arrow, never a switch: only Android can hide the notice of a running service. The state says
        // what Android lets through, not that protection runs.
        PageRow(
            stringResource(R.string.notices_protection),
            stringResource(if (NoticeRules.noticeShows(access)) R.string.notices_allowed else R.string.notices_off_in_android),
            onOpen = onNotice,
        )
    }
}

@Composable
private fun NoticeSwitch(label: Int, hint: Int, saved: Boolean, on: Boolean, access: NoticeAccess, onChange: (Boolean) -> Unit) = SwitchRow(
    stringResource(label),
    on,
    onChange,
    hint = stringResource(hint),
    enabled = access.app,
) {
    // Wanted, and only this kind is off in Android: why the switch is off. With all of them off the card above says it.
    if (saved && !on && access.app) {
        StatusNote(stringResource(R.string.notices_off_in_android), StatusKind.Neutral, style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * Settings with a Guardian: the reminders alone. When Android has them off there is no button: Android's page needs the
 * PIN from here, so the line says where the Guardian finds it.
 */
@Composable
internal fun GuardianRemindersRow(saved: Boolean, access: NoticeAccess, onChange: (Boolean) -> Unit) {
    val possible = access.app && access.reminders
    SwitchRow(
        stringResource(R.string.settings_own_reminders),
        NoticeRules.remindersOn(saved, access),
        onChange,
        hint = stringResource(R.string.settings_own_reminders_desc),
        enabled = possible,
    ) {
        if (!possible) {
            StatusNote(
                stringResource(if (access.app) R.string.notices_reminders_off_android else R.string.notices_off_ask_guardian),
                StatusKind.Warning,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
