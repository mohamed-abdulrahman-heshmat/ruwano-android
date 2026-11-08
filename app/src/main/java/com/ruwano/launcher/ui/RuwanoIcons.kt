package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R

/**
 * The one back button every screen uses: a real arrow glyph (not a text label), from Material's
 * icon set so it auto-mirrors in RTL instead of needing hand-coded direction logic.
 */
@Composable
fun BackButton(onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.setup_back),
            tint = if (enabled) Color.White else Color.DarkGray,
            modifier = Modifier.size(24.dp),
        )
    }
}
