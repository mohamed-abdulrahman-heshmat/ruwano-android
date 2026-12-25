package com.ruwano.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A chip that adds what it names (a group of apps): a plus sign and the words, in the second button's colors. */
@Composable
internal fun AddChip(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = onClick,
        label = { Text(text, maxLines = 1) },
        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(RuwanoIconSizeSmall)) },
        modifier = modifier,
        shape = RuwanoChipShape,
        colors = AssistChipDefaults.assistChipColors(
            // The second button's look: gray and with no border it looked like one that cannot be tapped.
            containerColor = RuwanoActionSecondaryBackground,
            labelColor = RuwanoActionSecondaryLabel,
            leadingIconContentColor = RuwanoActionSecondaryLabel,
        ),
        border = BorderStroke(RuwanoBorder, RuwanoActionSecondaryBorder),
    )
}

/**
 * One choice of a few that stand side by side (the journal's mood). The chosen one is marked by a check, not by color
 * alone. Its fill is solid, like the chosen segment (Tokens 2.2.0); it was a 16% tint.
 */
@Composable
internal fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(RuwanoIconSizeSmall)) }
        } else {
            null
        },
        shape = RuwanoChipShape,
        modifier = modifier,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = RuwanoSegmentBackground,
            labelColor = RuwanoSegmentLabel,
            selectedContainerColor = RuwanoSegmentBackgroundSelected,
            selectedLabelColor = RuwanoSegmentLabelSelected,
            selectedLeadingIconColor = RuwanoSegmentLabelSelected,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = RuwanoControlBorder,
            selectedBorderColor = RuwanoSegmentBackgroundSelected,
            borderWidth = RuwanoBorder,
            selectedBorderWidth = RuwanoBorder,
        ),
    )
}
