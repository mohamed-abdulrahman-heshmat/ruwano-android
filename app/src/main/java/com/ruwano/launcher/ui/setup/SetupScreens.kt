package com.ruwano.launcher.ui.setup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.SetupError
import com.ruwano.launcher.core.SetupEvent
import com.ruwano.launcher.core.SetupState
import com.ruwano.launcher.core.SetupStep
import com.ruwano.launcher.ui.BrandMark
import com.ruwano.launcher.ui.ProtectionUi
import com.ruwano.launcher.ui.RuwanoBorder
import com.ruwano.launcher.ui.RuwanoBorderSelected
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoLineDivider
import com.ruwano.launcher.ui.RuwanoProgressBar
import com.ruwano.launcher.ui.RuwanoProgressTrack
import com.ruwano.launcher.ui.RuwanoRadioBorderOff
import com.ruwano.launcher.ui.RuwanoRadioMarkOn
import com.ruwano.launcher.ui.RuwanoSelectionMark
import com.ruwano.launcher.ui.RuwanoStatusDanger
import com.ruwano.launcher.ui.RuwanoSurfaceRaised
import com.ruwano.launcher.ui.RuwanoSurfaceScreen
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.pin.DigitPad
import com.ruwano.launcher.ui.pin.PinDots
import com.ruwano.launcher.ui.pin.SecureWindow
import com.ruwano.launcher.ui.spokenWhenShown

/** First-run setup. An opaque full-screen surface: nothing underneath can be touched or read by TalkBack. */
@Composable
fun SetupScreen(ui: ProtectionUi, onEvent: (SetupEvent) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(RuwanoSurfaceScreen)
            .safeDrawingPadding()
            .pageBody(),
    ) {
        when (ui.setup.step) {
            SetupStep.Picker -> PickerStep(ui.setup, onEvent, canGoBack = ui.off)
            SetupStep.Recap -> RecapStep(ui.setup, ui.saving, ui.saveFailed, onEvent)
            SetupStep.CreatePin, SetupStep.ConfirmPin -> PinStep(ui, onEvent)
        }
    }
}

@Composable
private fun ColumnScope.PickerStep(
    state: SetupState,
    onEvent: (SetupEvent) -> Unit,
    /** Turning protection on again: Back keeps it off. A first setup has nothing to go back to. */
    canGoBack: Boolean = false,
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(16.dp))
        LanguageChoice()
        Spacer(Modifier.height(24.dp))
        BrandMark(56.dp)
        Spacer(Modifier.height(24.dp))
        Title(stringResource(R.string.setup_title))
        Spacer(Modifier.height(10.dp))
        // An instruction, so it reads as body text, not a faded hint (P10, P11).
        Text(stringResource(R.string.setup_handover), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
        Spacer(Modifier.height(28.dp))
        // The trial first: it is the choice most people start with and the one that can be changed later. Guardian
        // mode cannot go back to the trial, so it is not the first card a reflex tap lands on (owner's UX review).
        // The same card as the other: drawn lighter (no fill, gray type) it looked disabled, not like a choice
        // (owner's review of 0.6.14). Its words say it is a trial.
        // The two cards are one radio group for TalkBack ("1 of 2").
        Column(Modifier.selectableGroup()) {
            ChoiceCard(
                selected = state.mode == Mode.Test,
                title = stringResource(R.string.setup_test),
                description = stringResource(R.string.setup_test_desc),
                onClick = { onEvent(SetupEvent.Choose(Mode.Test)) },
            )
            Spacer(Modifier.height(12.dp))
            ChoiceCard(
                selected = state.mode == Mode.Guardian,
                title = stringResource(R.string.setup_child),
                description = stringResource(R.string.setup_child_desc),
                onClick = { onEvent(SetupEvent.Choose(Mode.Guardian)) },
            )
        }
        // No "Use another Home app" link here (owner's choice): Android's own Home settings do that.
    }
    Buttons(
        backEnabled = canGoBack,
        nextLabel = stringResource(R.string.setup_next),
        nextEnabled = state.mode != null,
        onBack = { onEvent(SetupEvent.Back) },
        onNext = { onEvent(SetupEvent.Next) },
    )
}

/**
 * The app's language, before the first text that has to be understood (owner, 2026-12-23): it was in Settings only, after
 * the whole setup. Two names in their own scripts; the phone's own language stays the default until one is tapped.
 */
@Composable
private fun LanguageChoice() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shown = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    com.ruwano.launcher.ui.SegmentedChoice(listOf("العربية", "English"), if (shown == "ar") 0 else 1, { i ->
        val tag = if (i == 0) "ar" else "en"
        // The choices made on this page are in the view model: they stay through the new start of the screen.
        if (tag != shown && com.ruwano.launcher.data.AppLanguage.set(context, tag)) (context as? android.app.Activity)?.recreate()
    })
}

/** Screen titles: one size everywhere, tight line height so a wrapped title still reads as one block (P11). */
@Composable
private fun Title(text: String) {
    com.ruwano.launcher.ui.ScreenTitle(text)
}

/**
 * One choice of a set (the mode here, whom the screen cover covers): a lifted card with a radio mark. The
 * selected card gets a yellow border and a filled mark, so the choice is clear without color alone (P11).
 */
@Composable
internal fun ChoiceCard(selected: Boolean, title: String, description: String, onClick: () -> Unit) {
    val titleStyle = MaterialTheme.typography.titleLarge
    // A choice you tap is a control, so it shares the buttons' 12dp corner, not the 22dp of a resting card.
    val shape = com.ruwano.launcher.ui.RuwanoButtonShape
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RuwanoSurfaceRaised)
            .border(
                if (selected) RuwanoBorderSelected else RuwanoBorder,
                if (selected) RuwanoSelectionMark else RuwanoLineDivider,
                shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        // Top, not centre: with a multi-line description the mark sits on the title's line, where the eye starts
        // (Material's rule for list items of three lines or more).
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = titleStyle, color = RuwanoTextPrimary)
            if (description.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
            }
        }
        Spacer(Modifier.width(14.dp))
        // Drawn only: the card already tells TalkBack it is selected.
        val markTop = with(androidx.compose.ui.platform.LocalDensity.current) {
            ((titleStyle.lineHeight.toDp() - 24.dp) / 2).coerceAtLeast(0.dp)
        }
        Box(
            Modifier
                .padding(top = markTop)
                .size(24.dp)
                .clip(CircleShape)
                .border(RuwanoBorderSelected, if (selected) RuwanoRadioMarkOn else RuwanoRadioBorderOff, CircleShape)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(RuwanoRadioMarkOn))
        }
    }
}

@Composable
private fun ColumnScope.RecapStep(state: SetupState, saving: Boolean, saveFailed: Boolean, onEvent: (SetupEvent) -> Unit) {
    val child = state.mode == Mode.Guardian
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        Title(stringResource(if (child) R.string.setup_recap_title_child else R.string.setup_recap_title))
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(
                if (child) R.string.setup_recap_child else R.string.setup_recap_test,
            ),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp),
            color = RuwanoTextSecondary,
        )
        Spacer(Modifier.height(20.dp))
        // Privacy as its own titled block instead of a gray footnote (P10). Flat, per DESIGN.md: no card.
        RuwanoCard(padded = true) {
            Text(
                stringResource(R.string.privacy_title),
                style = MaterialTheme.typography.titleLarge,
                color = RuwanoTextPrimary,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.privacy_short), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
        }
        // Finishing could not be saved: said here, where the button is (audit U4); before, nothing showed.
        if (saveFailed) {
            Spacer(Modifier.height(12.dp))
            com.ruwano.launcher.ui.protection.SaveFailedNote()
        }
    }
    Buttons(
        backEnabled = true,
        // "Start" under "Ready to start": the trial's last step begins it, it does not end anything.
        nextLabel = stringResource(if (child) R.string.setup_next else R.string.setup_start),
        nextEnabled = !saving,
        saving = saving,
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
            style = MaterialTheme.typography.bodyMedium,
            color = RuwanoStatusDanger,
            modifier = Modifier.heightIn(min = 24.dp).spokenWhenShown(),
        )
        Spacer(Modifier.height(8.dp))
        DigitPad(
            onDigit = { onEvent(SetupEvent.Press(it)) },
            onDelete = { onEvent(SetupEvent.Delete) },
            // The same rule as Next below.
            onEnter = { if (entry.isNotEmpty() && !ui.saving) onEvent(SetupEvent.Next) },
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.pin_keep), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
    }
    Buttons(
        backEnabled = !ui.saving,
        nextLabel = stringResource(if (confirming) R.string.setup_finish else R.string.setup_next),
        nextEnabled = entry.isNotEmpty() && !ui.saving,
        saving = ui.saving,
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
    saving: Boolean = false,
) {
    // Saving the PIN or the mode takes a moment: a thin bar says the tap was heard, instead of a silent wait.
    if (saving) {
        androidx.compose.material3.LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            color = RuwanoProgressBar,
            trackColor = RuwanoProgressTrack,
        )
    }
    com.ruwano.launcher.ui.FooterButtons(
        primaryLabel = nextLabel,
        onPrimary = onNext,
        onBack = if (backEnabled) onBack else null,
        primaryEnabled = nextEnabled,
    )
}
