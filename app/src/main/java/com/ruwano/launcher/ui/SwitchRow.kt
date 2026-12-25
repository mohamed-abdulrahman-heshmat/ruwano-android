package com.ruwano.launcher.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Every on/off choice in the app: a medium-weight label, an optional small hint, any status lines
 * in [extra], and the switch. The whole row is the switch, so the touch target is the full width and TalkBack reads
 * the label, the hint and the state as one control.
 */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    /** A mark before the label, where the switch brings that same mark somewhere else. */
    icon: Int? = null,
    /** False: the switch cannot be changed now, and [extra] or a line beside it says why. */
    enabled: Boolean = true,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(horizontal = LocalRowInset.current, vertical = RuwanoSpace12),
            // A row with a hint has two lines or more: the switch sits on the label's line, like a radio mark does.
            // A one-line row keeps it centred.
            verticalAlignment = if (hint != null) Alignment.Top else Alignment.CenterVertically,
        ) {
            if (icon != null) {
                androidx.compose.material3.Icon(
                    androidx.compose.ui.res.painterResource(icon),
                    contentDescription = null,
                    tint = RuwanoTextSecondary,
                    modifier = Modifier.padding(end = RuwanoSpace12).size(24.dp),
                )
            }
            Column(Modifier.weight(1f).padding(end = RuwanoSpace16)) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = if (enabled) RuwanoTextPrimary else RuwanoDisabledLabel)
                if (hint != null) {
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (enabled) RuwanoTextSecondary else RuwanoDisabledLabel,
                        modifier = Modifier.padding(top = RuwanoSpace4),
                    )
                }
            }
            val up = with(androidx.compose.ui.platform.LocalDensity.current) {
                ((MaterialTheme.typography.titleMedium.lineHeight.toDp() - RuwanoHeightSwitch) / 2).coerceAtMost(0.dp)
            }
            SwitchMark(checked, enabled, if (hint != null) Modifier.offset(y = up) else Modifier)
        }
        // Status lines and choices sit under the row, across its full width: they are not part of the toggle's touch.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalRowInset.current)
                .layout { measurable, constraints ->
                    // Room below only when something is drawn: an empty slot adds no height.
                    val placeable = measurable.measure(constraints)
                    val below = if (placeable.height > 0) 12.dp.roundToPx() else 0
                    layout(placeable.width, placeable.height + below) { placeable.place(0, 0) }
                },
        ) { extra() }
    }
}

/**
 * The switch itself, drawn only: the row takes the touch and tells TalkBack the state. On is a yellow track with a dark
 * thumb; off is quiet grays inside a border. Not Material's Switch: its border has a fixed 2dp width.
 */
@Composable
private fun SwitchMark(checked: Boolean, enabled: Boolean, modifier: Modifier) {
    val thumb by animateDpAsState(if (checked) RuwanoWidthSwitchThumbOn else RuwanoWidthSwitchThumbOff, label = "switch thumb")
    val start by animateDpAsState(
        // On: as far from the end of the track as from its top. Off: the same at the start.
        if (checked) RuwanoWidthSwitch - (RuwanoHeightSwitch + RuwanoWidthSwitchThumbOn) / 2 else (RuwanoHeightSwitch - RuwanoWidthSwitchThumbOff) / 2,
        label = "switch place",
    )
    val track = when {
        !enabled -> RuwanoDisabledBackground
        checked -> RuwanoSwitchTrackOn
        else -> RuwanoSwitchTrackOff
    }
    val thumbColor = when {
        !enabled -> RuwanoDisabledLabel
        checked -> RuwanoSwitchThumbOn
        else -> RuwanoSwitchThumbOff
    }
    Box(
        modifier
            .size(RuwanoWidthSwitch, RuwanoHeightSwitch)
            .background(track, CircleShape)
            // No border when it cannot be changed: the border is the sign of a control.
            .border(RuwanoBorder, if (checked || !enabled) track else RuwanoSwitchBorderOff, CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = start).size(thumb).background(thumbColor, CircleShape))
    }
}
