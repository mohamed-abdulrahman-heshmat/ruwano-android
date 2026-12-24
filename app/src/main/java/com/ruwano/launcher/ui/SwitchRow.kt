package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(horizontal = LocalRowInset.current, vertical = 12.dp),
            // A row with a hint has two lines or more: the switch sits on the label's line, like a radio mark does.
            // A one-line row keeps it centred.
            verticalAlignment = if (hint != null) Alignment.Top else Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(label, style = MaterialTheme.typography.titleMedium, color = RuwanoTextPrimary)
                if (hint != null) {
                    Text(hint, style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary, modifier = Modifier.padding(top = 2.dp))
                }
            }
            // Null: the row takes the touch (see above).
            val up = with(androidx.compose.ui.platform.LocalDensity.current) {
                ((MaterialTheme.typography.titleMedium.lineHeight.toDp() - SWITCH_HEIGHT) / 2).coerceAtMost(0.dp)
            }
            Switch(
                checked = checked,
                onCheckedChange = null,
                colors = ruwanoSwitchColors(),
                modifier = if (hint != null) Modifier.offset(y = up) else Modifier,
            )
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

private val SWITCH_HEIGHT = 32.dp
