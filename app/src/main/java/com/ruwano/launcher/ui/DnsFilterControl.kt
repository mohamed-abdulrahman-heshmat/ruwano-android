package com.ruwano.launcher.ui

import android.content.Context
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.VpnController
import com.ruwano.launcher.ui.launcher.VpnDisclosureDialog

/**
 * Turning the website filter on: Ruwano's disclosure first, then Android's own VPN consent. The switch is
 * saved as on only once Android really granted the VPN, so no screen claims a filter that is not running.
 *
 * Turning it on is free in both modes (it adds protection). Turning it off is [turnOffDnsFilter], which
 * Guardian mode offers only on the PIN-protected Protection screen (user test 2, P12).
 *
 * @return call it to start the flow. The disclosure dialog is drawn by this composable.
 */
@Composable
fun rememberDnsEnabler(): () -> Unit {
    val context = LocalContext.current
    var showDisclosure by rememberSaveable { mutableStateOf(false) }
    // Android 13 and later drop notifications until the person allows them, and the "filter is off" alert is how
    // the phone says the filter stopped: ask once the filter is on (council review of 0.6.12).
    val askNotifications = rememberNotificationAsk()
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (VpnService.prepare(context) == null) {
            AppPrefsStore.update { p -> p.setDnsEnabled(true) }
            VpnController.start(context)
            com.ruwano.launcher.data.DeviceProtection.lockVpn(context, on = true)
            askNotifications()
        }
        // A refusal changes nothing. The filter is saved as on only after Android grants it, so a new opt-in that
        // is declined stays off by itself. A filter that was already on stays wanted: Cancel on Android's dialog
        // used to save it as off, with no PIN or wait, which opened every app in child mode and ended the "filter
        // is off" notice (council review of 0.6.12).
    }
    if (showDisclosure) {
        VpnDisclosureDialog(
            onContinue = {
                showDisclosure = false
                val ask = VpnService.prepare(context)
                if (ask == null) {
                    AppPrefsStore.update { p -> p.setDnsEnabled(true) }
                    VpnController.start(context)
                    com.ruwano.launcher.data.DeviceProtection.lockVpn(context, on = true)
                    askNotifications()
                } else {
                    // A phone without Android's VPN dialog must not crash the home screen.
                    runCatching { consent.launch(ask) }.onFailure {
                        android.widget.Toast.makeText(context, com.ruwano.launcher.R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { showDisclosure = false },
        )
    }
    return remember { { showDisclosure = true } }
}

fun turnOffDnsFilter(context: Context) {
    AppPrefsStore.update { it.setDnsEnabled(false) }
    com.ruwano.launcher.data.DeviceProtection.lockVpn(context, on = false)
    VpnController.stop(context)
}

/**
 * Delay lock: the filter keeps working for a day after "turn off", so a hard moment cannot end it. Test mode:
 * it goes off at once ([com.ruwano.launcher.core.FrictionPolicy]). The wait runs on the guarded clock
 * ([com.ruwano.launcher.data.WaitClock]): changing the phone's date does not end it.
 */
fun requestDnsOff(context: Context) {
    val mode = com.ruwano.launcher.data.LockEngineProvider.get(context).mode
    val wait = com.ruwano.launcher.core.FrictionPolicy.waitMs(com.ruwano.launcher.core.Change.Loosen, mode)
    if (wait == 0L) return turnOffDnsFilter(context)
    val now = com.ruwano.launcher.data.WaitClock.now(context)
    AppPrefsStore.update { it.requestDnsOff(now + wait) }
}

/** Ends a wait that is over. Called while Ruwano's screens are open. */
fun settleDnsOff(context: Context) {
    val prefs = AppPrefsStore.prefs.value
    val at = prefs.dnsOffAtMs ?: return
    if (!prefs.dnsEnabled) return
    when (com.ruwano.launcher.data.LooseningConfirm.state(context, at)) {
        com.ruwano.launcher.data.LooseningConfirm.State.Waiting, com.ruwano.launcher.data.LooseningConfirm.State.NeedsConfirm -> return
        // Not confirmed in time: the filter stays on.
        com.ruwano.launcher.data.LooseningConfirm.State.Missed -> return AppPrefsStore.update { it.cancelDnsOff() }
        com.ruwano.launcher.data.LooseningConfirm.State.Confirmed -> Unit
    }
    // A Self-lock wait left over in Guardian mode is called off, never carried out.
    if (com.ruwano.launcher.data.LooseningWaits.dropInGuardian(context)) return
    turnOffDnsFilter(context)
}
