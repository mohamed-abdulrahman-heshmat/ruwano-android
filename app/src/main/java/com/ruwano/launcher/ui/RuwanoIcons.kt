package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R

/**
 * The one back button every screen uses: a real arrow glyph (not a text label), from Material's
 * icon set so it auto-mirrors in RTL instead of needing hand-coded direction logic.
 */
@Composable
fun BackButton(onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.setup_back),
            tint = if (enabled) Color.White else Color.DarkGray,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * The header every secondary screen uses (finding P11): the arrow's glyph lines up with the content edge
 * (the 48dp touch target's 12dp inner inset is pulled outward), the title sits close to it, and long
 * titles wrap with a tight line height instead of a wide gap.
 */
@Composable
fun PageHeader(title: String, onBack: (() -> Unit)?) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            BackButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp))
        }
        androidx.compose.material3.Text(
            title,
            fontSize = 24.sp,
            lineHeight = 28.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = Color.White,
            modifier = if (onBack != null) Modifier.offset(x = (-8).dp) else Modifier,
        )
    }
}
