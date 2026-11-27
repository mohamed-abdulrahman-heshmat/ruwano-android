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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
                Text(label, style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
                if (hint != null) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = RuwanoMuted, modifier = Modifier.padding(top = 2.dp))
                }
            }
            // Null: the row takes the touch (see above).
            val up = with(androidx.compose.ui.platform.LocalDensity.current) {
                ((MaterialTheme.typography.titleMedium.lineHeight.toDp() - SWITCH_HEIGHT) / 2).coerceAtMost(0.dp)
            }
            RuwanoSwitch(checked, if (hint != null) Modifier.offset(y = up) else Modifier)
        }
        // Status lines and choices sit under the row, across its full width: they are not part of the toggle's touch.
        Column(Modifier.fillMaxWidth().padding(horizontal = LocalRowInset.current)) { extra() }
    }
}

private val SWITCH_HEIGHT = 32.dp
private val SWITCH_WIDTH = 52.dp
private val SWITCH_INSET = 4.dp

/**
 * The app's one on/off control, drawn in the app's own shape: a rounded square track and thumb (the 8dp step of the
 * corner scale), never Material's pill. The row around it takes the touch, so this has no input of its own.
 */
@Composable
fun RuwanoSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val thumb by animateDpAsState(if (checked) 24.dp else 16.dp, label = "thumb")
    val start by animateDpAsState(if (checked) SWITCH_WIDTH - 24.dp - SWITCH_INSET else SWITCH_INSET + 4.dp, label = "start")
    Box(
        modifier
            .size(SWITCH_WIDTH, SWITCH_HEIGHT)
            .clip(RoundedCornerShape(8.dp))
            .background(if (checked) RuwanoBrand else RuwanoSwitchOffTrack)
            .border(2.dp, if (checked) RuwanoBrand else RuwanoOutline, RoundedCornerShape(8.dp))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = start - 2.dp)
                .size(thumb)
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) RuwanoWhite else RuwanoSwitchOffThumb),
        )
    }
}
