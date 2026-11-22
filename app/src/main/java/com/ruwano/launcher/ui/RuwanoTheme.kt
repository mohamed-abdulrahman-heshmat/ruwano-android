package com.ruwano.launcher.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// DESIGN.md's status colors (brand-orchid / soft-amber / muted-coral). One source of truth: before this,
// each screen declared its own copy under a different name (Amber, Red, Warn, or an inline hex literal).

/**
 * Brand Orchid, the one accent (DESIGN.md The One Accent Rule). Taken from the logo's purple (its hue,
 * OKLCH 316.6) at the light tone a dark screen needs: OKLCH(0.80 0.11 316.6), 10.8:1 on black either way round,
 * the same lightness as the Steady Jade it replaces. Not the logo's magenta: a light magenta sits next to Muted
 * Coral, and "healthy" must never look like "something is wrong".
 */
internal val RuwanoAccent = Color(0xFFDAA8ED)
internal val RuwanoAmber = Color(0xFFFFD27D)
internal val RuwanoCoral = Color(0xFFFFB4A9)

/** Secondary text on black. #B0B0B0 is about 9.6:1 (WCAG AAA); the old Color.Gray (#888888) read as faded (P11). */
internal val RuwanoMuted = Color(0xFFB0B0B0)

/**
 * The one raised surface (DESIGN.md near-black-surface): search fields, dialogs, the letter tile. A trace of the
 * logo's indigo (OKLCH 0.18 0.012 285), at the same lightness as the old neutral #111111.
 */
internal val RuwanoSurface = Color(0xFF111117)

/** Borders of buttons and tiles, with the same trace of indigo. 3.2:1 on black, above the 3:1 a control outline needs. */
internal val RuwanoOutline = Color(0xFF5C5C69)

// DESIGN.md's neutrals. Screens use these names, never Color.White / Color.LightGray / an inline hex, so the
// palette has one source of truth.

/** Paper White: primary text. */
internal val RuwanoWhite = Color(0xFFFFFFFF)

/** True Black: the background, and text on Brand Orchid. */
internal val RuwanoBlack = Color(0xFF000000)

/** Light Gray: secondary body copy. */
internal val RuwanoLightGray = Color(0xFFCCCCCC)

/** Dark Gray: disabled glyphs and disabled text only. */
internal val RuwanoDarkGray = Color(0xFF444444)

/** A switch that is off: thumb and track. Used only by [ruwanoSwitchColors]. */
internal val RuwanoSwitchOffThumb = Color(0xFF888890)
internal val RuwanoSwitchOffTrack = Color(0xFF212128)

/** Every Switch in the app: Brand Orchid track when on (The One Accent Rule), quiet grays when off. */
@Composable
internal fun ruwanoSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = RuwanoBlack,
    checkedTrackColor = RuwanoAccent,
    uncheckedThumbColor = RuwanoSwitchOffThumb,
    uncheckedTrackColor = RuwanoSwitchOffTrack,
)

/** Every Checkbox in the app: Brand Orchid when checked, Light Gray box when not. */
@Composable
internal fun ruwanoCheckboxColors(): CheckboxColors = CheckboxDefaults.colors(
    checkedColor = RuwanoAccent,
    uncheckedColor = RuwanoLightGray,
    checkmarkColor = RuwanoBlack,
)

/** Every filled button that confirms or goes on: Brand Orchid with black text (The One Accent Rule). */
@Composable
internal fun ruwanoAccentButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = RuwanoAccent,
    contentColor = RuwanoBlack,
)

/** The calm black theme shared by every screen. */
@Composable
fun RuwanoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        // Every role is set (DESIGN.md "Unstyled-Default Trap"): a dialog, switch, checkbox or text field
        // that is not given explicit colors still lands on the Ruwano palette, never on stock purple.
        colorScheme = darkColorScheme(
            // White, not orchid: default text buttons (dialog OK / Cancel) read as plain actions. Filled
            // buttons that confirm pass Brand Orchid explicitly (The One Accent Rule).
            primary = RuwanoWhite,
            onPrimary = RuwanoBlack,
            primaryContainer = RuwanoAccent,
            onPrimaryContainer = RuwanoBlack,
            secondary = RuwanoAccent,
            onSecondary = RuwanoBlack,
            secondaryContainer = RuwanoSurface,
            onSecondaryContainer = RuwanoWhite,
            tertiary = RuwanoAccent,
            onTertiary = RuwanoBlack,
            background = RuwanoBlack,
            onBackground = RuwanoWhite,
            surface = RuwanoBlack,
            onSurface = RuwanoWhite,
            surfaceVariant = RuwanoSurface,
            onSurfaceVariant = RuwanoLightGray,
            surfaceContainerLowest = RuwanoBlack,
            surfaceContainerLow = RuwanoSurface,
            surfaceContainer = RuwanoSurface,
            surfaceContainerHigh = RuwanoSurface,
            surfaceContainerHighest = RuwanoSurface,
            surfaceTint = Color.Transparent,
            outline = RuwanoOutline,
            outlineVariant = Color(0xFF2A2A2A),
            error = RuwanoCoral,
            onError = RuwanoBlack,
        ),
        content = content,
    )
}

/** A quantity string with the count as its only argument (correct plural forms, including Arabic). */
@Composable
internal fun quantityString(id: Int, count: Long): String {
    val n = count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    return LocalContext.current.resources.getQuantityString(id, n, n)
}

/**
 * Draws behind see-through system bars with light icons. Ruwano is black whatever the phone's theme; the default
 * follows the phone's theme, and on a phone in light theme the status bar icons were dark on black (unseen) and
 * the 3-button navigation bar a white strip under the black page (owner's phone, 2026-11-17).
 */
fun ComponentActivity.blackSystemBars() = enableEdgeToEdge(
    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
)
