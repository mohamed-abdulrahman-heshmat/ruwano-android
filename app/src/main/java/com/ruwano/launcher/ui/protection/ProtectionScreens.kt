package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.ruwano.launcher.data.StrongLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemainingTime
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.PinError
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.pin.DigitPad
import com.ruwano.launcher.ui.pin.PinDots
import com.ruwano.launcher.ui.pin.SecureWindow


@Composable
private fun ScreenFrame(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        content = content,
    )
}

/** Guardian mode: the PIN is asked before Protection opens. Wrong tries and the wait are shown here. */
@Composable
fun PinPromptScreen(
    ui: ProtectionUi,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    onForgot: () -> Unit,
    onBack: () -> Unit,
) {
    SecureWindow()
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.prompt_title), fontSize = 28.sp, color = Color.White)
            Spacer(Modifier.height(8.dp))
            PinDots(count = ui.pinEntry.length)
            val message = when {
                ui.lockSeconds > 0 -> quantityString(R.plurals.prompt_locked, ui.lockSeconds)
                ui.pinError == PinError.Wrong -> stringResource(R.string.prompt_wrong)
                else -> ""
            }
            Text(message, fontSize = 15.sp, color = RuwanoCoral, modifier = Modifier.height(24.dp))
            Spacer(Modifier.height(8.dp))
            DigitPad(onDigit = onDigit, onDelete = onDelete)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.setup_back), color = Color.White) }
            TextButton(onClick = onForgot, enabled = !ui.saving) {
                Text(stringResource(R.string.prompt_forgot), color = Color.LightGray)
            }
            Button(
                onClick = onSubmit,
                enabled = ui.pinEntry.isNotEmpty() && !ui.saving && ui.lockSeconds <= 0,
                colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
            ) { Text(stringResource(R.string.prompt_ok)) }
        }
    }
}

@Composable
fun ForgotPinScreen(ui: ProtectionUi, onConfirm: () -> Unit, onBack: () -> Unit) {
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.forgot_title), fontSize = 28.sp, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.forgot_body), fontSize = 17.sp, color = Color.LightGray)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.forgot_limits), fontSize = 14.sp, color = Color.Gray)
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.save_failed), fontSize = 15.sp, color = RuwanoCoral)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack, enabled = !ui.saving) { Text(stringResource(R.string.setup_back), color = Color.White) }
            Button(
                onClick = onConfirm,
                enabled = !ui.saving,
                colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
            ) { Text(stringResource(R.string.forgot_start)) }
        }
    }
}

/** Shown once the 48-hour wait is complete. Finishing returns the app to first-run setup. */
@Composable
fun FinishRemovalScreen(ui: ProtectionUi, onFinish: () -> Unit, onBack: () -> Unit) {
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.finish_title), fontSize = 28.sp, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.finish_body), fontSize = 17.sp, color = Color.LightGray)
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.save_failed), fontSize = 15.sp, color = RuwanoCoral)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onBack, enabled = !ui.saving) { Text(stringResource(R.string.finish_not_now), color = Color.White) }
            Button(
                onClick = onFinish,
                enabled = !ui.saving,
                colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
            ) { Text(stringResource(R.string.finish_confirm)) }
        }
    }
}

private enum class Pending { SelfLock, TurnOff }

class ProtectionActions(
    val onSwitchToGuardian: () -> Unit,
    val onSwitchToSelfLock: () -> Unit,
    val onChangePin: () -> Unit,
    val onTurnOff: () -> Unit,
    val onCancelTurnOff: () -> Unit,
    val onFinish: () -> Unit,
    val onApproved: () -> Unit,
    val onBack: () -> Unit,
    val guard: UninstallGuard,
    val onEnableGuard: () -> Unit,
)

/** The Protection screen. Destructive actions ask for one more tap before they run. */
@Composable
fun ProtectionScreen(ui: ProtectionUi, actions: ProtectionActions) {
    var pending by rememberSaveable { mutableStateOf<Pending?>(null) }
    val guardian = ui.mode == Mode.Guardian
    val removal = ui.removal
    ScreenFrame {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.protection_title), fontSize = 28.sp, color = Color.White)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (guardian) R.string.protection_mode_guardian else R.string.protection_mode_self),
                fontSize = 17.sp,
                color = RuwanoAccent,
            )
            Spacer(Modifier.height(16.dp))

            when (removal) {
                RemovalStatus.NotStarted -> Unit
                is RemovalStatus.Counting -> {
                    val t = RemainingTime.of(removal.remainingMs)
                    Text(stringResource(R.string.protection_counting, t.hours, t.minutes), fontSize = 17.sp, color = RuwanoAmber)
                    Spacer(Modifier.height(8.dp))
                    ActionButton(stringResource(R.string.protection_cancel_off), enabled = !ui.saving, onClick = actions.onCancelTurnOff)
                }
                RemovalStatus.Eligible -> {
                    Text(stringResource(R.string.protection_eligible), fontSize = 17.sp, color = RuwanoAmber)
                    Spacer(Modifier.height(8.dp))
                    ActionButton(stringResource(R.string.finish_confirm), enabled = !ui.saving, onClick = actions.onFinish)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(
                    when (actions.guard) {
                        UninstallGuard.Off -> R.string.guard_status_off
                        UninstallGuard.Admin -> R.string.guard_status_admin
                        UninstallGuard.Owner -> R.string.guard_status_owner
                    },
                ),
                fontSize = 15.sp,
                color = if (actions.guard == UninstallGuard.Off) RuwanoAmber else Color.LightGray,
            )
            if (actions.guard == UninstallGuard.Off) {
                ActionButton(stringResource(R.string.guard_enable), enabled = true, onClick = actions.onEnableGuard)
            }
            Spacer(Modifier.height(8.dp))

            val removalFree = removal == RemovalStatus.NotStarted
            if (guardian) {
                ActionButton(stringResource(R.string.protection_approved), enabled = !ui.saving, onClick = actions.onApproved)
                ActionButton(stringResource(R.string.protection_change_pin), enabled = !ui.saving, onClick = actions.onChangePin)
                if (removalFree) {
                    ActionButton(stringResource(R.string.protection_to_self), enabled = !ui.saving) { pending = Pending.SelfLock }
                }
            } else if (removalFree) {
                ActionButton(stringResource(R.string.protection_to_guardian), enabled = !ui.saving, onClick = actions.onSwitchToGuardian)
            }
            if (removalFree) {
                ActionButton(stringResource(R.string.protection_turn_off), enabled = !ui.saving) { pending = Pending.TurnOff }
            }

            pending?.let { which ->
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(if (which == Pending.SelfLock) R.string.confirm_to_self else R.string.confirm_turn_off),
                    fontSize = 16.sp,
                    color = Color.LightGray,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { pending = null }) {
                        Text(
                            stringResource(if (which == Pending.SelfLock) R.string.confirm_dont_switch else R.string.confirm_keep_on),
                            color = Color.White,
                        )
                    }
                    Button(
                        onClick = {
                            pending = null
                            if (which == Pending.SelfLock) actions.onSwitchToSelfLock() else actions.onTurnOff()
                        },
                        enabled = !ui.saving,
                        colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
                    ) { Text(stringResource(if (which == Pending.SelfLock) R.string.confirm_switch else R.string.confirm_start_wait)) }
                }
            }
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.save_failed), fontSize = 15.sp, color = RuwanoCoral)
            }
            if (guardian) NoteEditor()
            StrongLayerSection()
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.limits_short), fontSize = 14.sp, color = Color.Gray)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            TextButton(onClick = actions.onBack) { Text(stringResource(R.string.setup_back), color = Color.White) }
        }
    }
}

@Composable
private fun ActionButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(text, color = if (enabled) Color.White else Color.DarkGray)
    }
}

/** Opt-in strong layer (brief 9): a prominent disclosure, then one switch per feature. */
@Composable
private fun StrongLayerSection() {
    val context = LocalContext.current
    var refresh by androidx.compose.runtime.remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    // Re-read the system state whenever the person comes back from an Android settings screen.
    val usage = androidx.compose.runtime.remember(refresh) { StrongLayer.hasUsageAccess(context) }
    val overlay = androidx.compose.runtime.remember(refresh) { StrongLayer.hasOverlay(context) }
    val watcherOn = androidx.compose.runtime.remember(refresh) { StrongLayer.watcherRunning(context) }
    val guardOn = androidx.compose.runtime.remember(refresh) { StrongLayer.guardEnabled(context) }
    val on = stringResource(R.string.strong_on)
    val off = stringResource(R.string.strong_off)

    Spacer(Modifier.height(24.dp))
    Text(stringResource(R.string.strong_title), fontSize = 20.sp, color = Color.White)
    Text(stringResource(R.string.strong_disclosure), fontSize = 14.sp, color = Color.Gray)
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.strong_watcher) + ": " + (if (watcherOn) on else off), fontSize = 16.sp, color = Color.LightGray)
    if (!usage) ActionButton(stringResource(R.string.strong_need_usage), true) { context.startActivity(StrongLayer.usageAccessIntent(context)) }
    if (!overlay) ActionButton(stringResource(R.string.strong_need_overlay), true) { context.startActivity(StrongLayer.overlayIntent(context)) }
    if (usage && overlay) {
        if (watcherOn) {
            ActionButton(stringResource(R.string.strong_turn_off_watcher), true) { StrongLayer.stopWatcher(context); refresh++ }
        } else {
            ActionButton(stringResource(R.string.strong_turn_on_watcher), true) { StrongLayer.startWatcher(context); refresh++ }
        }
    }
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.strong_guard) + ": " + (if (guardOn) on else off), fontSize = 16.sp, color = Color.LightGray)
    if (!guardOn) ActionButton(stringResource(R.string.strong_turn_on_guard), true) { context.startActivity(StrongLayer.accessibilityIntent()) }
}

/** The guardian's short personal note shown on the browser's filter page (max 280 characters). */
@Composable
private fun NoteEditor() {
    val context = LocalContext.current
    var note by androidx.compose.runtime.remember { mutableStateOf(com.ruwano.launcher.BrowserStore.note(context)) }
    var saved by androidx.compose.runtime.remember { mutableStateOf(false) }
    Spacer(Modifier.height(24.dp))
    Text(stringResource(R.string.note_title), fontSize = 20.sp, color = Color.White)
    TextField(
        value = note,
        onValueChange = { note = it.take(com.ruwano.launcher.core.BrowserRules.MAX_NOTE); saved = false },
        placeholder = { Text(stringResource(R.string.note_hint)) },
        modifier = Modifier.fillMaxWidth(),
    )
    ActionButton(stringResource(R.string.note_save), true) {
        com.ruwano.launcher.BrowserStore.setNote(context, note)
        saved = true
    }
    if (saved) Text("✓", color = RuwanoAccent)
}
