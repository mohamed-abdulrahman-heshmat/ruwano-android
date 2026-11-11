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

/** Secondary text on black. #B0B0B0 is about 9.6:1 (WCAG AAA); the old Color.Gray (#888888) read as faded (P11). */
internal val RuwanoMuted = Color(0xFFB0B0B0)

/** Card and field surface, a step above the black ground. */
internal val RuwanoSurface = Color(0xFF141414)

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
