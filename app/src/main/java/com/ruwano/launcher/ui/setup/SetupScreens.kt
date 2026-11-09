package com.ruwano.launcher.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.SetupError
import com.ruwano.launcher.core.SetupEvent
import com.ruwano.launcher.core.SetupFlow
import com.ruwano.launcher.core.SetupState
import com.ruwano.launcher.core.SetupStep
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.pin.DigitPad
import com.ruwano.launcher.ui.pin.PinDots
import com.ruwano.launcher.ui.pin.SecureWindow

/** First-run setup. An opaque full-screen surface: nothing underneath can be touched or read by TalkBack. */
@Composable
fun SetupScreen(ui: ProtectionUi, onEvent: (SetupEvent) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        when (ui.setup.step) {
            SetupStep.Picker -> PickerStep(ui.setup, onEvent)
            SetupStep.Recap -> RecapStep(ui.setup, onEvent)
            SetupStep.CreatePin, SetupStep.ConfirmPin -> PinStep(ui, onEvent)
        }
    }
}

@Composable
private fun ColumnScope.PickerStep(state: SetupState, onEvent: (SetupEvent) -> Unit) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.setup_title), fontSize = 28.sp, color = Color.White)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.setup_handover), fontSize = 15.sp, color = Color.Gray)
        Spacer(Modifier.height(24.dp))
        ModeCard(
            selected = state.mode == Mode.Guardian,
            title = stringResource(R.string.setup_child),
            description = stringResource(R.string.setup_child_desc),
            onClick = { onEvent(SetupEvent.Choose(Mode.Guardian)) },
        )
        Spacer(Modifier.height(12.dp))
        ModeCard(
            selected = state.mode == Mode.SelfLock,
            title = stringResource(R.string.setup_me),
            description = stringResource(R.string.setup_me_desc),
            onClick = { onEvent(SetupEvent.Choose(Mode.SelfLock)) },
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.setup_hint), fontSize = 14.sp, color = Color.Gray)
    }
    Buttons(
        backEnabled = false,
        nextLabel = stringResource(R.string.setup_next),
        nextEnabled = state.mode != null,
        onBack = { onEvent(SetupEvent.Back) },
        onNext = { onEvent(SetupEvent.Next) },
    )
}

@Composable
private fun ModeCard(selected: Boolean, title: String, description: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, if (selected) RuwanoAccent else Color.DarkGray, RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(16.dp),
    ) {
        Text(title, fontSize = 22.sp, color = if (selected) RuwanoAccent else Color.White)
        Spacer(Modifier.height(4.dp))
        Text(description, fontSize = 15.sp, color = Color.LightGray)
    }
}

@Composable
private fun ColumnScope.RecapStep(state: SetupState, onEvent: (SetupEvent) -> Unit) {
    val child = state.mode == Mode.Guardian
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.setup_recap_title), fontSize = 28.sp, color = Color.White)
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(if (child) R.string.setup_recap_child else R.string.setup_recap_me),
            fontSize = 18.sp,
            color = Color.LightGray,
        )
        if (!child) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.delay_title), fontSize = 20.sp, color = Color.White)
            Text(stringResource(R.string.delay_body), fontSize = 14.sp, color = Color.Gray)
            Spacer(Modifier.height(8.dp))
            SetupFlow.DELAY_HOURS.forEach { h ->
                ModeCard(
                    selected = state.delayHours == h,
                    title = stringResource(
                        when (h) {
                            24 -> R.string.delay_24h
                            168 -> R.string.delay_7d
                            else -> R.string.delay_48h
                        },
                    ),
                    description = "",
                    onClick = { onEvent(SetupEvent.ChooseDelay(h)) },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.privacy_short), fontSize = 14.sp, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.limits_short), fontSize = 14.sp, color = Color.Gray)
    }
    Buttons(
        backEnabled = true,
        nextLabel = stringResource(if (child) R.string.setup_next else R.string.setup_finish),
        nextEnabled = true,
        onBack = { onEvent(SetupEvent.Back) },
        onNext = { onEvent(SetupEvent.Next) },
    )
}

@Composable
private fun ColumnScope.PinStep(ui: ProtectionUi, onEvent: (SetupEvent) -> Unit) {
    val state = ui.setup
    val confirming = state.step == SetupStep.ConfirmPin
    val entry = if (confirming) state.second else state.first
    SecureWindow()
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Text(
            stringResource(if (confirming) R.string.pin_confirm else R.string.pin_create),
            fontSize = 28.sp,
            color = Color.White,
        )
        Spacer(Modifier.height(8.dp))
        PinDots(count = entry.length)
        val message = when {
            ui.saveFailed -> R.string.save_failed
            state.error == SetupError.TooShort -> R.string.pin_too_short
            state.error == SetupError.Mismatch -> R.string.pin_mismatch
            else -> null
        }
        Text(
            if (message != null) stringResource(message) else "",
            fontSize = 15.sp,
            color = RuwanoCoral,
            modifier = Modifier.height(24.dp),
        )
        Spacer(Modifier.height(8.dp))
        DigitPad(
            onDigit = { onEvent(SetupEvent.Press(it)) },
            onDelete = { onEvent(SetupEvent.Delete) },
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.pin_keep), fontSize = 14.sp, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.limits_short), fontSize = 14.sp, color = Color.Gray)
    }
    Buttons(
        backEnabled = !ui.saving,
        nextLabel = stringResource(if (confirming) R.string.setup_finish else R.string.setup_next),
        nextEnabled = entry.isNotEmpty() && !ui.saving,
        onBack = { onEvent(SetupEvent.Back) },
        onNext = { onEvent(SetupEvent.Next) },
    )
}

@Composable
private fun Buttons(
    backEnabled: Boolean,
    nextLabel: String,
    nextEnabled: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (backEnabled) {
            OutlinedButton(
                onClick = onBack,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Text(stringResource(R.string.setup_back))
            }
        } else {
            Spacer(Modifier.width(1.dp))
        }
        Button(
            onClick = onNext,
            enabled = nextEnabled,
            colors = ButtonDefaults.buttonColors(containerColor = RuwanoAccent, contentColor = Color.Black),
        ) {
            Text(nextLabel)
        }
    }
}
