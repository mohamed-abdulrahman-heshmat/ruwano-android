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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.pin.DigitPad
import com.ruwano.launcher.ui.pin.PinDots
import com.ruwano.launcher.ui.pin.SecureWindow
import com.ruwano.launcher.ui.ruwanoAccentButtonColors
import com.ruwano.launcher.ui.spokenWhenShown

/** First-run setup. An opaque full-screen surface: nothing underneath can be touched or read by TalkBack. */
@Composable
fun SetupScreen(ui: ProtectionUi, onEvent: (SetupEvent) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(RuwanoBlack)
            .safeDrawingPadding()
            .pageBody(),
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
        Title(stringResource(R.string.setup_title))
        Spacer(Modifier.height(8.dp))
        // An instruction, so it reads as body text, not a faded hint (P10, P11).
        Text(stringResource(R.string.setup_handover), fontSize = 16.sp, lineHeight = 22.sp, color = RuwanoWhite)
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
    }
    Buttons(
        backEnabled = false,
        nextLabel = stringResource(R.string.setup_next),
        nextEnabled = state.mode != null,
        onBack = { onEvent(SetupEvent.Back) },
        onNext = { onEvent(SetupEvent.Next) },
    )
}

/** Screen titles: one size everywhere, tight line height so a wrapped title still reads as one block (P11). */
@Composable
private fun Title(text: String) {
    Text(text, fontSize = 26.sp, lineHeight = 31.sp, color = RuwanoWhite)
}

/** The selected card is filled, has a thicker border and a check mark, so the choice is clear without color alone (P11). */
@Composable
private fun ModeCard(selected: Boolean, title: String, description: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) RuwanoAccent.copy(alpha = 0.14f) else Color.Transparent, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) RuwanoAccent else RuwanoOutline, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 22.sp, color = if (selected) RuwanoAccent else RuwanoWhite, modifier = Modifier.weight(1f))
            // Drawn only: the card already tells TalkBack it is selected, so "check mark" was said twice.
            if (selected) Text("✓", fontSize = 20.sp, color = RuwanoAccent, modifier = Modifier.clearAndSetSemantics {})
        }
        if (description.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(description, fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoLightGray)
        }
    }
}

@Composable
private fun ColumnScope.RecapStep(state: SetupState, onEvent: (SetupEvent) -> Unit) {
    val child = state.mode == Mode.Guardian
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Title(stringResource(R.string.setup_recap_title))
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(if (child) R.string.setup_recap_child else R.string.setup_recap_me),
            fontSize = 17.sp,
            lineHeight = 24.sp,
            color = RuwanoWhite,
        )
        if (!child) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.delay_title), fontSize = 19.sp, lineHeight = 25.sp, color = RuwanoWhite)
            Text(stringResource(R.string.delay_body), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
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
        Spacer(Modifier.height(20.dp))
        // Privacy as its own titled block instead of a gray footnote (P10). Flat, per DESIGN.md: no card.
        Column(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.privacy_title), fontSize = 22.sp, color = RuwanoWhite)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.privacy_short), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoLightGray)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.privacy_dns), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoLightGray)
        }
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
        Title(stringResource(if (confirming) R.string.pin_confirm else R.string.pin_create))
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
            modifier = Modifier.heightIn(min = 24.dp).spokenWhenShown(),
        )
        Spacer(Modifier.height(8.dp))
        DigitPad(
            onDigit = { onEvent(SetupEvent.Press(it)) },
            onDelete = { onEvent(SetupEvent.Delete) },
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.pin_keep), fontSize = 15.sp, lineHeight = 21.sp, color = RuwanoMuted)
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
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RuwanoWhite),
            ) {
                Text(stringResource(R.string.setup_back))
            }
        } else {
            Spacer(Modifier.width(1.dp))
        }
        Button(
            onClick = onNext,
            enabled = nextEnabled,
            modifier = Modifier.heightIn(min = 48.dp),
            colors = ruwanoAccentButtonColors(),
        ) {
            Text(nextLabel)
        }
    }
}
