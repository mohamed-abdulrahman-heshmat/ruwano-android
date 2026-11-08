package com.ruwano.launcher.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

// DESIGN.md's status colors (steady-jade / soft-amber / muted-coral). One source of truth: before this,
// each screen declared its own copy under a different name (Amber, Red, Warn, or an inline hex literal).
internal val RuwanoAccent = Color(0xFF78CDAA)
internal val RuwanoAmber = Color(0xFFFFD27D)
internal val RuwanoCoral = Color(0xFFFFB4A9)

/** The calm black theme shared by every screen. */
@Composable
fun RuwanoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(background = Color.Black, surface = Color.Black),
        content = content,
    )
}

/** A quantity string with the count as its only argument (correct plural forms, including Arabic). */
@Composable
internal fun quantityString(id: Int, count: Long): String {
    val n = count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    return LocalContext.current.resources.getQuantityString(id, n, n)
}
