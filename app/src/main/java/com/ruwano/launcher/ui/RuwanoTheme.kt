package com.ruwano.launcher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal val RuwanoAccent = Color(0xFF78CDAA)

/** The calm black theme shared by every screen. */
@Composable
fun RuwanoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black),
        content = content,
    )
}
