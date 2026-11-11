package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.ruwano.launcher.data.DeviceProtection
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import com.ruwano.launcher.ui.RuwanoSurface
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
import androidx.compose.material3.AlertDialog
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
            Text(stringResource(R.string.prompt_title), fontSize = 26.sp, lineHeight = 31.sp, color = Color.White)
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
            com.ruwano.launcher.ui.BackButton(onClick = onBack)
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
            Text(stringResource(R.string.forgot_title), fontSize = 26.sp, lineHeight = 31.sp, color = Color.White)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.forgot_body), fontSize = 17.sp, color = Color.LightGray)
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.forgot_limits), fontSize = 14.sp, color = RuwanoMuted)
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.save_failed), fontSize = 15.sp, color = RuwanoCoral)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            com.ruwano.launcher.ui.BackButton(onClick = onBack, enabled = !ui.saving)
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
            Text(stringResource(R.string.finish_title), fontSize = 26.sp, lineHeight = 31.sp, color = Color.White)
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

/**
 * The Protection screen (finding P7). Grouped: the mode as a status line, the child's apps, extra
 * protection (each feature a card with its real state and one next step), and last, in coral, the actions
 * that weaken protection. Destructive actions still ask for one more tap before they run.
 */
@Composable
fun ProtectionScreen(ui: ProtectionUi, actions: ProtectionActions) {
    var pending by rememberSaveable { mutableStateOf<Pending?>(null) }
    val guardian = ui.mode == Mode.Guardian
    val removal = ui.removal
    ScreenFrame {
        com.ruwano.launcher.ui.PageHeader(stringResource(R.string.protection_title), actions.onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            StatusLine(
                label = stringResource(if (guardian) R.string.protection_mode_guardian else R.string.protection_mode_self),
                ok = true,
            )

            when (removal) {
                RemovalStatus.NotStarted -> Unit
                is RemovalStatus.Counting -> {
                    val t = RemainingTime.of(removal.remainingMs)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.protection_counting, t.hours, t.minutes), fontSize = 17.sp, color = RuwanoAmber)
                    ActionButton(stringResource(R.string.protection_cancel_off), enabled = !ui.saving, onClick = actions.onCancelTurnOff)
                }
                RemovalStatus.Eligible -> {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.protection_eligible), fontSize = 17.sp, color = RuwanoAmber)
                    ActionButton(stringResource(R.string.finish_confirm), enabled = !ui.saving, onClick = actions.onFinish)
                }
            }

            StatusLine(
                label = stringResource(
                    when (actions.guard) {
                        UninstallGuard.Off -> R.string.guard_status_off
                        UninstallGuard.Admin -> R.string.guard_status_admin
                        UninstallGuard.Owner -> R.string.guard_status_owner
                    },
                ),
                ok = actions.guard != UninstallGuard.Off,
            )
            if (actions.guard == UninstallGuard.Off) {
                ActionButton(stringResource(R.string.guard_enable), enabled = true, primary = true, onClick = actions.onEnableGuard)
            }

            val removalFree = removal == RemovalStatus.NotStarted
            if (guardian) {
                SectionTitle(stringResource(R.string.protection_group_child))
                ActionButton(stringResource(R.string.protection_approved), enabled = !ui.saving, onClick = actions.onApproved)
                ActionButton(stringResource(R.string.protection_change_pin), enabled = !ui.saving, onClick = actions.onChangePin)
            }

            StrongLayerSection(guardian = guardian)

            if (removalFree) {
                SectionTitle(stringResource(R.string.protection_group_danger))
                if (guardian) {
                    ActionButton(stringResource(R.string.protection_to_self), enabled = !ui.saving, danger = true) { pending = Pending.SelfLock }
                } else {
                    ActionButton(stringResource(R.string.protection_to_guardian), enabled = !ui.saving, onClick = actions.onSwitchToGuardian)
                }
                ActionButton(stringResource(R.string.protection_turn_off), enabled = !ui.saving, danger = true) { pending = Pending.TurnOff }
            }

            pending?.let { which ->
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(if (which == Pending.SelfLock) R.string.confirm_to_self else R.string.confirm_turn_off),
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = Color.White,
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { pending = null }, modifier = Modifier.heightIn(min = 48.dp)) {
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
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RuwanoCoral, contentColor = Color.Black),
                    ) { Text(stringResource(if (which == Pending.SelfLock) R.string.confirm_switch else R.string.confirm_start_wait)) }
                }
            }
            if (ui.saveFailed) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.save_failed), fontSize = 15.sp, color = RuwanoCoral)
            }
            if (guardian) {
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.limits_short), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 22.sp,
        color = Color.White,
        modifier = Modifier.padding(top = 32.dp, bottom = 8.dp),
    )
}

/** A state, not a button: a fixed-width mark, then the text (P7, P11). */
@Composable
private fun StatusLine(label: String, ok: Boolean?) {
    // One spoken line for TalkBack: the label carries the state, the mark is visual only.
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
        Text(
            when (ok) {
                true -> "✓"
                false -> "!"
                null -> "–"
            },
            fontSize = 16.sp,
            color = when (ok) {
                true -> RuwanoAccent
                false -> RuwanoAmber
                null -> RuwanoMuted
            },
            modifier = Modifier.width(24.dp).clearAndSetSemantics {},
        )
        Text(label, fontSize = 16.sp, lineHeight = 22.sp, color = if (ok == false) RuwanoAmber else Color.White)
    }
}

/** Safe actions are outlined, the next recommended step is filled, actions that weaken protection are coral. */
@Composable
private fun ActionButton(
    text: String,
    enabled: Boolean,
    primary: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 4.dp)
    if (primary) {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
        ) { Text(text) }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            border = BorderStroke(1.dp, if (danger) RuwanoCoral else RuwanoOutline),
        ) {
            Text(text, color = if (!enabled) Color.DarkGray else if (danger) RuwanoCoral else Color.White)
        }
    }
}

/**
 * A feature block: title, its real state, a short plain description, then its steps. Flat (DESIGN.md: no
 * cards, no elevation): blocks are separated by space only.
 */
@Composable
private fun FeatureCard(title: String, state: String, ok: Boolean?, description: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 19.sp, color = Color.White, modifier = Modifier.weight(1f))
            Text(
                state,
                fontSize = 16.sp,
                color = when (ok) {
                    true -> RuwanoAccent
                    false -> RuwanoAmber
                    null -> RuwanoMuted
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(description, fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/**
 * Opt-in strong layer (brief 9). Settings guard first, because it is the feature that closes the "opens
 * from inside another app" and "installs from outside Play Store" routes (P2, P3). Every Android screen is
 * opened through [SystemScreens], so a phone without that screen gets a message instead of a crash (P1).
 */
@Composable
private fun StrongLayerSection(guardian: Boolean) {
    val context = LocalContext.current
    var showGuardDisclosure by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    // Re-read the system state whenever the person comes back from an Android settings screen.
    val usage = remember(refresh) { StrongLayer.hasUsageAccess(context) }
    val overlay = remember(refresh) { StrongLayer.hasOverlay(context) }
    val watcherOn = remember(refresh) { StrongLayer.watcherRunning(context) }
    val guardOn = remember(refresh) { StrongLayer.guardEnabled(context) }
    val watcherSupported = remember { SystemScreens.watcherSupported(context) }
    val on = stringResource(R.string.strong_on)
    val off = stringResource(R.string.strong_off)
    val notAvailable = stringResource(R.string.screen_not_available)
    fun open(intents: List<android.content.Intent>) {
        if (!SystemScreens.open(context, intents)) {
            android.widget.Toast.makeText(context, notAvailable, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    SectionTitle(stringResource(R.string.strong_title))

    FeatureCard(
        title = stringResource(R.string.strong_guard),
        state = if (guardOn) on else off,
        ok = if (guardOn) true else if (guardian) false else null,
        description = stringResource(R.string.strong_guard_desc),
    ) {
        if (!guardOn) {
            ActionButton(stringResource(R.string.strong_turn_on_guard), true, primary = guardian) { showGuardDisclosure = true }
        }
    }
    if (guardian) {
        val ownerBlocks = remember(refresh) { DeviceProtection.blocksUnknownSources(context) }
        StatusLine(
            label = stringResource(R.string.install_status_title) + ": " + stringResource(
                when {
                    ownerBlocks -> R.string.install_blocked_owner
                    guardOn -> R.string.install_blocked
                    else -> R.string.install_not_blocked
                },
            ),
            ok = ownerBlocks || guardOn,
        )
        if (!guardOn) {
            Text(stringResource(R.string.lock_partial), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoAmber)
        }
    }

    FeatureCard(
        title = stringResource(R.string.strong_watcher),
        state = if (watcherOn) on else off,
        ok = if (watcherOn) true else null,
        description = stringResource(if (watcherSupported) R.string.strong_disclosure else R.string.strong_not_available),
    ) {
        if (watcherSupported) {
            StepButton(stringResource(R.string.strong_need_usage), done = usage) { open(SystemScreens.usageAccess(context)) }
            StepButton(stringResource(R.string.strong_need_overlay), done = overlay) { open(SystemScreens.overlay(context)) }
            if (usage && overlay) {
                if (watcherOn) {
                    ActionButton(stringResource(R.string.strong_turn_off_watcher), true) { StrongLayer.stopWatcher(context); refresh++ }
                } else {
                    ActionButton(stringResource(R.string.strong_turn_on_watcher), true, primary = true) { StrongLayer.startWatcher(context); refresh++ }
                }
            }
        }
    }

    if (showGuardDisclosure) {
        AlertDialog(
            onDismissRequest = { showGuardDisclosure = false },
            title = { Text(stringResource(R.string.strong_guard_disclosure_title), color = Color.White) },
            text = { Text(stringResource(R.string.strong_guard_disclosure), color = Color.LightGray) },
            confirmButton = {
                TextButton(onClick = {
                    showGuardDisclosure = false
                    open(SystemScreens.accessibility())
                }) {
                    Text(stringResource(R.string.strong_guard_continue), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGuardDisclosure = false }) {
                    Text(stringResource(R.string.strong_guard_cancel), color = Color.LightGray)
                }
            },
            containerColor = RuwanoSurface,
        )
    }
}

/** A numbered permission step: a button until granted, then a ✓ line (P7: confirmation after each grant). */
@Composable
private fun StepButton(text: String, done: Boolean, onClick: () -> Unit) {
    if (done) {
        StatusLine(label = text + " · " + stringResource(R.string.strong_step_done), ok = true)
    } else {
        ActionButton(text, true, onClick = onClick)
    }
}
