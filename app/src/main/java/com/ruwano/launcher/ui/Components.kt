package com.ruwano.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R

/**
 * Inside a [RuwanoCard], rows pad their own sides by this much (so their touch ripple reaches the card's edges)
 * and show a chevron. Zero everywhere else, for example in dialogs.
 */
internal val LocalRowInset = compositionLocalOf { 0.dp }

/** Settings and support content sits in these: one lifted, rounded surface per group of related rows. */
@Composable
fun RuwanoCard(modifier: Modifier = Modifier, padded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(RuwanoSurfaceRaised)
            .padding(vertical = if (padded) RuwanoCardInset else RuwanoSpace4, horizontal = if (padded) RuwanoCardInset else 0.dp),
    ) {
        CompositionLocalProvider(LocalRowInset provides if (padded) 0.dp else RuwanoCardInset) { content() }
    }
}

/** The one separator of the app: a 1dp hairline. Between rows of a card use [CardDivider]; between list blocks, this. */
@Composable
fun RuwanoDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(RuwanoDividerWidth).background(RuwanoLineDivider).clearAndSetSemantics {})
}

/** A hairline between two rows of a card, inset like the rows' text. */
@Composable
fun CardDivider() {
    RuwanoDivider(Modifier.padding(horizontal = LocalRowInset.current))
}

/** A link to a website outside the app, and nothing else: yellow and underlined, so the color is not the only sign. */
@Composable
internal fun LinkText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.labelLarge,
        color = RuwanoTextLink,
        textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
    )
}

/**
 * Opens another page, or the choices of a row: words and an arrow, no underline. Its first letter is on the content edge.
 * A step that does something where it stands is a [SmallButton].
 */
@Composable
fun ArrowAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val color = if (enabled) RuwanoTextPrimary else RuwanoDisabledLabel
    androidx.compose.foundation.layout.Row(
        modifier
            .heightIn(min = RuwanoTouchTarget)
            .widthIn(min = RuwanoTouchTarget)
            .clip(RuwanoButtonShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Wraps at a large text size, and never pushes the arrow out.
        Text(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = color)
        androidx.compose.foundation.layout.Spacer(Modifier.size(RuwanoSpace4))
        // Turns with the direction of the page: it points left in Arabic.
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(RuwanoIconSizeButton),
        )
    }
}

/**
 * One answer of a short list: a radio mark and the words, the whole row is the touch target and TalkBack reads it as a
 * radio button. Language, daily limits and the cover's choices all use it, so every "pick one" looks the same.
 */
@Composable
fun ChoiceRow(text: String, selected: Boolean, onPick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onPick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioMark(selected)
        androidx.compose.foundation.layout.Spacer(Modifier.size(RuwanoSpace12))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = RuwanoTextPrimary)
    }
}

/** The round mark of a "pick one" answer, drawn only: its row or card tells TalkBack what is selected. */
@Composable
internal fun RadioMark(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(RuwanoWidthRadio)
            .border(RuwanoBorderSelected, if (selected) RuwanoRadioMarkOn else RuwanoRadioBorderOff, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(RuwanoWidthRadioMark).clip(CircleShape).background(RuwanoRadioMarkOn))
    }
}

/** The arrow at the end of a row that opens something: Material's chevron, mirrored in right-to-left, never drawn by hand. */
@Composable
fun RowChevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = RuwanoTextSecondary,
        modifier = Modifier.padding(start = RuwanoSpace8).size(RuwanoIconSizeRow),
    )
}

/**
 * A small label above a group of rows or a card, on the page's own edge: the same edge as the cards and as plain
 * text under it (a 4dp step left it on neither). Read by TalkBack as a heading.
 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, first: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = RuwanoTextSecondary,
        modifier = modifier
            .padding(top = if (first) RuwanoSpace4 else RuwanoSectionGap, bottom = RuwanoSpace12)
            .semantics { heading() },
    )
}

/** What a status line says. [Neutral]: off, not known, or only worth knowing. */
enum class StatusKind { Works, Warning, Problem, Neutral }

/** The title inside a card. A heading for TalkBack. */
@Composable
internal fun CardTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = RuwanoTextPrimary,
        modifier = Modifier.padding(bottom = RuwanoSpace8).semantics { heading() },
    )
}

/** The kind of a check's answer; null when it is off or not known. */
internal fun statusOf(ok: Boolean?): StatusKind = when (ok) {
    true -> StatusKind.Works
    false -> StatusKind.Warning
    null -> StatusKind.Neutral
}

/**
 * The mark of a state. The icon carries the state's color and its words stay in the text color, so a warning is never
 * mistaken for the pink words of a danger button (owner, 2026-12-25). Visual only: the words say the state.
 */
@Composable
internal fun StatusIcon(kind: StatusKind, size: Dp) {
    val (icon, color) = when (kind) {
        StatusKind.Works -> Icons.Filled.CheckCircle to RuwanoStatusSuccess
        StatusKind.Warning -> Icons.Filled.Warning to RuwanoStatusWarning
        StatusKind.Problem -> StatusProblem to RuwanoStatusDanger
        StatusKind.Neutral -> return StatusDot(RuwanoTextSecondary)
    }
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size))
}

/** The color of a state's words: quiet when there is nothing to look at. */
internal fun statusWords(kind: StatusKind): Color = if (kind == StatusKind.Neutral) RuwanoTextSecondary else RuwanoTextPrimary

/** A dot drawn beside words that already say the state (never the only signal). */
@Composable
fun StatusDot(color: Color) {
    Box(Modifier.size(RuwanoWidthStatusDot).clip(CircleShape).background(color).clearAndSetSemantics {})
}

/**
 * A state that takes a sentence: its mark, then the words. The mark sits on the first line, not in the middle of the
 * block: centred on four lines it pointed at nothing (phone test of the Nocturne build). Under the name of a row it
 * takes the size of any other line there: pass bodySmall.
 */
@Composable
fun StatusNote(
    text: String,
    kind: StatusKind,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    centered: Boolean = false,
) {
    val line = with(androidx.compose.ui.platform.LocalDensity.current) { style.lineHeight.toDp() }
    val small = style == MaterialTheme.typography.bodySmall
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        // No words yet (a line kept free for an error): no mark either.
        if (text.isNotEmpty()) {
            Box(Modifier.height(line), contentAlignment = Alignment.Center) {
                StatusIcon(kind, if (small) RuwanoIconSizeSmall else RuwanoIconSizeButton)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(RuwanoSpace8))
        }
        Text(text, Modifier.weight(1f, fill = false), style = style, color = statusWords(kind))
    }
}

/**
 * The mark before a line of a list of checks, in a space of its own so the words line up: the same icons as a
 * [StatusNote] when a check passed or something needs a look. Not known, and an [optional] step not taken, are a gray
 * dash and exclamation on a faint disc. Visual only: the line's words say the state.
 */
@Composable
fun StatusMark(ok: Boolean?, optional: Boolean = false) {
    val quiet = ok == null || (optional && !ok)
    Box(
        Modifier
            .size(RuwanoWidthStatusMark)
            .clip(CircleShape)
            .background(if (quiet) RuwanoTextSecondary.copy(alpha = STATUS_HALO) else Color.Transparent)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        if (quiet) {
            Icon(
                if (ok == null) MarkUnknown else MarkAttention,
                contentDescription = null,
                tint = RuwanoTextSecondary,
                modifier = Modifier.size(RuwanoIconSizeSmall),
            )
        } else {
            StatusIcon(statusOf(ok), RuwanoIconSizeButton)
        }
    }
}

/** The filled buttons, by what they do. [DangerOutline]: a danger step that must not be the loudest thing. */
internal enum class ButtonKind { Primary, Secondary, Danger, DangerOutline }

private class ButtonLook(val fill: Color, val pressed: Color, val label: Color, val border: Color?)

private fun lookOf(kind: ButtonKind) = when (kind) {
    ButtonKind.Primary -> ButtonLook(
        RuwanoActionPrimaryBackground,
        RuwanoActionPrimaryBackgroundPressed,
        RuwanoActionPrimaryLabel,
        RuwanoActionPrimaryBorder,
    )
    ButtonKind.Secondary -> ButtonLook(
        RuwanoActionSecondaryBackground,
        RuwanoActionSecondaryBackgroundPressed,
        RuwanoActionSecondaryLabel,
        RuwanoActionSecondaryBorder,
    )
    ButtonKind.Danger -> ButtonLook(RuwanoActionDangerBackground, RuwanoActionDangerBackgroundPressed, RuwanoActionDangerLabel, null)
    ButtonKind.DangerOutline -> ButtonLook(Color.Transparent, RuwanoSurfaceHighest, RuwanoStatusDanger, RuwanoStatusDanger)
}

/**
 * Every filled button of the app is drawn here: its colors at rest, pressed and disabled, its border, its height and the ring
 * a keyboard's focus draws around it. The pressed color is a token, so Material's ripple is off.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun RuwanoButton(
    kind: ButtonKind,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    minHeight: Dp = RuwanoControlHeight,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val look = lookOf(kind)
    val touches = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val focused by touches.collectIsFocusedAsState()
    CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = RuwanoButtonShape,
            interactionSource = touches,
            // Disabled keeps the button's shape and dims only its words: a fill like the card's own made it vanish there and
            // its label read as stray gray text (owner's review, 2026-12-04).
            colors = ButtonDefaults.buttonColors(
                containerColor = if (pressed) look.pressed else look.fill,
                contentColor = look.label,
                disabledContainerColor = RuwanoDisabledBackground,
                disabledContentColor = RuwanoDisabledLabel,
            ),
            border = look.border?.takeIf { enabled }?.let { androidx.compose.foundation.BorderStroke(RuwanoBorder, it) },
            contentPadding = contentPadding,
            modifier = modifier.heightIn(min = minHeight).focusRing(focused),
            content = content,
        )
    }
}

/** The one main action of a screen: full width, yellow with dark words. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, compact: Boolean = false) {
    RuwanoButton(
        ButtonKind.Primary,
        onClick,
        modifier.fillMaxWidth(),
        enabled,
        if (compact) PaddingValues(horizontal = RuwanoSpace8) else ButtonDefaults.ContentPadding,
    ) {
        // Centered when large text wraps it to two lines (phone test at 200%).
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** A secondary action: a dark fill inside a border. [compact] for several side by side. */
@Composable
fun TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    RuwanoButton(
        ButtonKind.Secondary,
        onClick,
        modifier.fillMaxWidth(),
        enabled,
        if (compact) PaddingValues(horizontal = RuwanoSpace8) else ButtonDefaults.ContentPadding,
    ) {
        // A drawn icon says what the button does before the words are read (the journal's microphone).
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(RuwanoIconSizeButton))
            androidx.compose.foundation.layout.Spacer(Modifier.size(RuwanoSpace8))
        }
        // Wraps, centered, instead of being cut off at large text sizes (phone test at 200%).
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/**
 * A quiet step on its own, or something done to one part of the page: the second button, only as wide as its words.
 * [danger]: it removes something, and asks before it does. What opens a page is an [ArrowAction].
 */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false, enabled: Boolean = true) {
    RuwanoButton(
        if (danger) ButtonKind.DangerOutline else ButtonKind.Secondary,
        onClick,
        modifier,
        enabled,
        PaddingValues(horizontal = RuwanoSpace24, vertical = RuwanoSpace8),
        minHeight = RuwanoTouchTarget,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
}

/** The last step before something is removed: filled pink with dark text, the same size as [PrimaryButton]. */
@Composable
fun DangerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    RuwanoButton(
        ButtonKind.Danger,
        onClick,
        modifier.fillMaxWidth(),
        enabled,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
}

/** A step that turns protection down, or one that asks before it removes: pink words in a pink border, never the loudest thing. */
@Composable
fun DangerOutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    RuwanoButton(
        ButtonKind.DangerOutline,
        onClick,
        modifier.fillMaxWidth(),
        enabled,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
}

/**
 * The bottom of a full screen with a way back and a way on: Back is the second button, the way on the yellow one
 * (a pink outline with [danger]: it turns protection down). Setup, the PIN pages and turning protection off all end the same way, so the way on is
 * always in the same place and always looks like a button (an arrow and a small "OK" before, a bare "Not now").
 * Null [primaryLabel] leaves Back alone across the width; null [onBack] leaves the way on alone.
 * [busy]: something is being saved or checked. A thin bar says the tap was heard, instead of a gray button and a silent wait.
 */
@Composable
fun FooterButtons(
    primaryLabel: String?,
    onPrimary: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    backLabel: String = androidx.compose.ui.res.stringResource(R.string.setup_back),
    primaryEnabled: Boolean = true,
    backEnabled: Boolean = true,
    danger: Boolean = false,
    busy: Boolean = false,
) {
    if (busy) {
        androidx.compose.material3.LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(top = RuwanoSpace12),
            color = RuwanoProgressBar,
            trackColor = RuwanoProgressTrack,
        )
    }
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth().padding(top = RuwanoSpace12),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(RuwanoSpace12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) TonalButton(backLabel, onBack, Modifier.weight(1f), enabled = backEnabled)
        if (primaryLabel != null) {
            val wide = Modifier.weight(if (onBack != null) FOOTER_PRIMARY_WEIGHT else 1f)
            if (danger) {
                DangerOutlineButton(primaryLabel, onPrimary, wide, primaryEnabled)
            } else {
                PrimaryButton(primaryLabel, onPrimary, wide, primaryEnabled)
            }
        }
    }
}

/**
 * What a decision does, which says how its two buttons look. [Danger] removes something: the way on is filled pink.
 * [Protect] turns protection down: the way out is the yellow button and comes first, and turning off is an outline under
 * it, so the easy tap is the one that keeps protection on (Figma "Ruwano Android", 2026-12-25).
 */
enum class DecisionKind { Normal, Danger, Protect }

/**
 * The actions of every dialog that asks for a decision, by its [kind]: the way on is a full-width filled button, the way
 * out is the second button under it; with [DecisionKind.Protect] the way out leads. Side by side, as plain text,
 * the two read alike and a long label wrapped into something that looked like body text (phone test of 0.6.14).
 */
@Composable
fun DialogActions(
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    kind: DecisionKind = DecisionKind.Normal,
    confirmEnabled: Boolean = true,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(RuwanoSpace12)) {
        when (kind) {
            DecisionKind.Normal -> PrimaryButton(confirmLabel, onConfirm, enabled = confirmEnabled)
            DecisionKind.Danger -> DangerButton(confirmLabel, onConfirm, enabled = confirmEnabled)
            DecisionKind.Protect -> PrimaryButton(dismissLabel, onDismiss)
        }
        if (kind == DecisionKind.Protect) {
            DangerOutlineButton(confirmLabel, onConfirm, enabled = confirmEnabled)
        } else {
            TonalButton(dismissLabel, onDismiss)
        }
    }
}

/**
 * Dims the page behind the dialog it is called in by [RuwanoSurfaceScrim]'s share. Only the share: Android draws this dim
 * itself, always in black.
 */
@Composable
internal fun DialogScrim() {
    val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    androidx.compose.runtime.SideEffect { window?.setDimAmount(RuwanoSurfaceScrim.alpha) }
}

/**
 * A dialog that asks for one decision, with [DialogActions]. [body] scrolls when it is long, so the buttons never
 * leave the screen. Tapping outside, or Back, is the way out.
 */
@Composable
fun DecisionDialog(
    title: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String,
    onDismiss: () -> Unit,
    kind: DecisionKind = DecisionKind.Normal,
    confirmEnabled: Boolean = true,
    body: @Composable () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = title?.let { { Text(it, color = RuwanoTextPrimary) } },
        text = {
            DialogScrim()
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { body() }
        },
        confirmButton = { DialogActions(confirmLabel, onConfirm, dismissLabel, onDismiss, kind, confirmEnabled) },
        containerColor = RuwanoSurfaceRaised,
    )
}

/**
 * A dialog to pick from or to read, with nothing to confirm: it ends in one button, Close. [icon] stands before the title.
 * [onBack], on a second step of the menu, goes to the step before it.
 */
@Composable
fun MenuDialog(
    title: String,
    onDismiss: () -> Unit,
    icon: @Composable () -> Unit = {},
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Text(title, color = RuwanoTextPrimary)
            }
        },
        // Scrolls with a large font or on a small screen instead of cutting off the last rows.
        text = {
            // Rows stand on the dialog's own edge, also when it was opened from inside a card.
            DialogScrim()
            CompositionLocalProvider(LocalRowInset provides 0.dp) {
                Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), content = content)
            }
        },
        // One row with equal shares: in Material's two slots they stood side by side or stacked by the length of the words.
        confirmButton = {
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RuwanoSpace12)) {
                if (onBack != null) TonalButton(androidx.compose.ui.res.stringResource(R.string.setup_back), onBack, Modifier.weight(1f))
                TonalButton(androidx.compose.ui.res.stringResource(R.string.menu_close), onDismiss, Modifier.weight(1f))
            }
        },
        containerColor = RuwanoSurfaceRaised,
    )
}

/**
 * A question asked in place, inside a card, before something that cannot be brought back. The same order as a
 * [DecisionDialog] of the kind [DecisionKind.Danger]: the way on is the pink button, the way out the second button under it. Read out when it appears.
 */
@Composable
fun ConfirmInPlace(question: String, confirmLabel: String, onConfirm: () -> Unit, keepLabel: String, onKeep: () -> Unit) {
    Text(question, style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary, modifier = Modifier.spokenWhenShown())
    androidx.compose.foundation.layout.Spacer(Modifier.height(RuwanoSpace8))
    DialogActions(confirmLabel, onConfirm, keepLabel, onKeep, DecisionKind.Danger)
}

/** A page or a list with nothing in it yet: what will be here, and [hint] on how it gets here. */
@Composable
fun EmptyNote(text: String, hint: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = RuwanoSpace16)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary, modifier = Modifier.padding(top = RuwanoSpace8))
    }
}

/** Something is being read. The words beside or under it say what. */
@Composable
fun BusyRing(modifier: Modifier = Modifier) {
    androidx.compose.material3.CircularProgressIndicator(modifier = modifier.size(24.dp), color = RuwanoProgressBar, strokeWidth = 2.dp)
}

/** The plain-text body of a [DecisionDialog]. */
@Composable
fun DialogText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
}

private const val FOOTER_PRIMARY_WEIGHT = 1.6f

/** The halo behind a status mark: only a breath of the status color. */
private const val STATUS_HALO = 0.06f

/**
 * Every text field: a raised fill inside a border, 52dp for one line. Material's own field cannot be lower than its 16dp
 * padding allows, so its parts are put together here with less. The border turns into the focus ring's color while typing.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun RuwanoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    textStyle: androidx.compose.ui.text.TextStyle = androidx.compose.material3.LocalTextStyle.current,
    singleLine: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default,
) {
    val touches = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val colors = ruwanoFieldColors()
    CompositionLocalProvider(androidx.compose.foundation.text.selection.LocalTextSelectionColors provides colors.textSelectionColors) {
        androidx.compose.foundation.text.BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.heightIn(min = RuwanoControlHeight),
            textStyle = textStyle.copy(color = RuwanoTextPrimary),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            interactionSource = touches,
            cursorBrush = androidx.compose.ui.graphics.SolidColor(RuwanoSelectionMark),
            decorationBox = { inner ->
                androidx.compose.material3.OutlinedTextFieldDefaults.DecorationBox(
                    value = value,
                    innerTextField = inner,
                    enabled = true,
                    singleLine = singleLine,
                    visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                    interactionSource = touches,
                    isError = isError,
                    placeholder = placeholder,
                    leadingIcon = leadingIcon,
                    trailingIcon = trailingIcon,
                    colors = colors,
                    contentPadding = PaddingValues(horizontal = RuwanoSpace16, vertical = FIELD_PADDING),
                    container = {
                        androidx.compose.material3.OutlinedTextFieldDefaults.Container(
                            enabled = true,
                            isError = isError,
                            interactionSource = touches,
                            colors = colors,
                            shape = RuwanoButtonShape,
                            focusedBorderThickness = RuwanoBorderSelected,
                            unfocusedBorderThickness = RuwanoBorder,
                        )
                    },
                )
            },
        )
    }
}

/** With a 26sp line it makes 52dp. */
private val FIELD_PADDING = 13.dp

@Composable
private fun ruwanoFieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = RuwanoControlBackground,
    unfocusedContainerColor = RuwanoControlBackground,
    errorContainerColor = RuwanoControlBackground,
    focusedBorderColor = RuwanoFocusRing,
    unfocusedBorderColor = RuwanoControlBorder,
    errorBorderColor = RuwanoStatusDanger,
    // The placeholder is a hint, not typed words: quieter, so an empty field never reads as filled.
    focusedPlaceholderColor = RuwanoTextSecondary,
    unfocusedPlaceholderColor = RuwanoTextSecondary,
    errorPlaceholderColor = RuwanoTextSecondary,
    selectionColors = androidx.compose.foundation.text.selection.TextSelectionColors(
        handleColor = RuwanoSelectionMark,
        backgroundColor = RuwanoSelectionMark.copy(alpha = SELECTED_WORDS),
    ),
)

/** Light words stay readable over the selection. */
private const val SELECTED_WORDS = 0.3f

/**
 * The app's own mark, for the first screens of setup. Decorative. Without the app icon's tile, which has the page's color. The
 * brand's rules: at least 48dp wide, with a quarter of its width free on every side.
 */
@Composable
fun BrandMark(size: Dp = 64.dp) {
    Image(painterResource(R.drawable.ic_brand_mark), contentDescription = null, modifier = Modifier.size(size))
}

/**
 * X-04, C-04: one choice out of two to four, as equal segments in one row. Each segment is a radio button for
 * TalkBack. Longer lists use radio rows instead.
 */
@Composable
fun SegmentedChoice(labels: List<String>, selected: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    // Large text (Android's font size at 130% or more): four segments in one row broke words in the middle
    // ("Hig-hest"; phone test at 200%). They go two by two then; two or three still fit on one line.
    val large = androidx.compose.ui.platform.LocalDensity.current.fontScale >= LARGE_TEXT
    val perRow = if (labels.size >= 4 && large) 2 else labels.size
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = RuwanoSpace8)
            .clip(RuwanoButtonShape)
            .background(RuwanoSegmentBackground)
            .padding(RuwanoSpace4)
            // One radio group for TalkBack, also when large text puts the segments two by two ("2 of 4", not "2 of 2").
            .selectableGroup(),
    ) {
        labels.indices.chunked(perRow).forEach { row ->
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
                row.forEach { i ->
                    val on = i == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = RuwanoTouchTarget)
                            .clip(RuwanoChipShape)
                            .background(if (on) RuwanoSegmentBackgroundSelected else Color.Transparent)
                            .selectable(
                                selected = on,
                                interactionSource = null,
                                // The chosen one is yellow with dark words: the rows' dark gray under them could not be read.
                                indication = if (on) RuwanoIndication(RuwanoActionPrimaryBackgroundPressed) else RuwanoRowIndication,
                                role = Role.RadioButton,
                                onClick = { onPick(i) },
                            )
                            .padding(horizontal = RuwanoSpace4),
                        contentAlignment = Alignment.Center,
                    ) {
                        // One line, never a word broken in the middle ("Mornin-g", phone test): a label too wide for
                        // its segment shrinks a step at a time until it fits.
                        val base = if (perRow >= 3) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge
                        var shrink by androidx.compose.runtime.remember(labels[i]) { androidx.compose.runtime.mutableFloatStateOf(1f) }
                        Text(
                            labels[i],
                            style = base.copy(fontSize = base.fontSize * shrink, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified),
                            color = if (on) RuwanoSegmentLabelSelected else RuwanoSegmentLabel,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            onTextLayout = { r -> if (r.didOverflowWidth && shrink > MIN_SHRINK) shrink -= SHRINK_STEP },
                        )
                    }
                }
            }
        }
    }
}

private const val LARGE_TEXT = 1.3f
private const val MIN_SHRINK = 0.7f
private const val SHRINK_STEP = 0.05f

/**
 * A value that changes every [periodMs] while the screen is shown: read it to have a countdown recomposed (audit U17;
 * a time left that was worked out once stood still until something else changed).
 */
@androidx.compose.runtime.Composable
fun rememberTick(periodMs: Long = 30_000L): Long {
    val tick = androidx.compose.runtime.produceState(0L, periodMs) {
        while (true) {
            kotlinx.coroutines.delay(periodMs)
            value = value + 1
        }
    }
    return tick.value
}
