package com.ruwano.launcher.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R

// The Ruwano palette ("Nocturne"). A deep ink background with a trace of the logo's indigo, three lifted surfaces
// for cards, inputs and dialogs, a violet accent from the logo for what is chosen or tappable, and three status
// colors. Screens use these names, never Color.White or an inline hex, so the palette has one source of truth.

/** Accent: links, selected choices, focus, the PIN dots. Violet from the logo, 9.9:1 on the background. */
internal val RuwanoAccent = Color(0xFFC6A8FF)

/**
 * Filled buttons: a deeper violet that carries [RuwanoWhite] text at 4.5:1 (WCAG AA). It was #7C4DFF, 4.4:1 with this
 * text color; one step darker passes (design-tokens audit, 2026-12-04).
 */
internal val RuwanoBrand = Color(0xFF7B4BFF)

/** The logo's magenta, used only inside [RuwanoBrandGradient]. */
internal val RuwanoMagenta = Color(0xFFD02F8C)

/** The logo's indigo, used only inside [RuwanoBrandGradient]. */
internal val RuwanoIndigo = Color(0xFF4757D6)

/** The brand mark and hero surfaces: the logo's magenta into violet into indigo. */
internal val RuwanoBrandGradient = Brush.linearGradient(listOf(RuwanoMagenta, RuwanoBrand, RuwanoIndigo))

/** Healthy: a real check passed (protection on, filter running). Never shown without one. */
internal val RuwanoGood = Color(0xFF6EE7B7)

/** In progress or worth a look. */
internal val RuwanoAmber = Color(0xFFFFC870)

/** Needs attention, errors. Soft, not alarming. */
internal val RuwanoCoral = Color(0xFFFF9585)

/** Secondary text: dates, hints, captions. 7.4:1 on the background. */
internal val RuwanoMuted = Color(0xFF9F9EB2)

/** Cards, dialogs and sheets: the first lift above the background. */
internal val RuwanoSurface = Color(0xFF16151E)

/** Inputs, keys and pressed rows: the second lift. */
internal val RuwanoSurfaceHigh = Color(0xFF211F2C)

/** Lines between rows inside a card. */
internal val RuwanoHairline = Color(0xFF2A2836)

/**
 * Borders of outlined buttons and unselected choices: 3.3:1 on the background, 3.0:1 on [RuwanoSurface] (WCAG 3:1 for
 * parts of controls). It was #5A5869, 2.9:1 on the background (design-tokens audit, 2026-12-04).
 */
internal val RuwanoOutline = Color(0xFF636174)

/** Primary text. */
internal val RuwanoWhite = Color(0xFFF6F5FB)

/** The background: deep ink, nearly black (OLED-friendly). Also the text color on light fills. */
internal val RuwanoBlack = Color(0xFF09080D)

/** Body copy under a title. */
internal val RuwanoLightGray = Color(0xFFCFCDDB)

/** Disabled glyphs and text only. */
internal val RuwanoDarkGray = Color(0xFF4C4A5A)

/** A switch that is off: thumb and track. Used only by [ruwanoSwitchColors]. */
internal val RuwanoSwitchOffThumb = Color(0xFF8C8A9C)
internal val RuwanoSwitchOffTrack = Color(0xFF26242F)

/** Readex Pro (SIL OFL 1.1, assets/ReadexPro-OFL.txt): one family for Arabic and Latin, so both scripts match. */
internal val RuwanoFont = FontFamily(
    Font(R.font.readex_pro_extralight, FontWeight.ExtraLight),
    Font(R.font.readex_pro_light, FontWeight.Light),
    Font(R.font.readex_pro_regular, FontWeight.Normal),
    Font(R.font.readex_pro_medium, FontWeight.Medium),
    Font(R.font.readex_pro_semibold, FontWeight.SemiBold),
    Font(R.font.readex_pro_bold, FontWeight.Bold),
)

/** Every Switch in the app: violet track when on, quiet grays when off. */
@Composable
internal fun ruwanoSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = RuwanoWhite,
    checkedTrackColor = RuwanoBrand,
    checkedBorderColor = RuwanoBrand,
    uncheckedThumbColor = RuwanoSwitchOffThumb,
    uncheckedTrackColor = RuwanoSwitchOffTrack,
    uncheckedBorderColor = RuwanoOutline,
)

/** Every Checkbox in the app. */
@Composable
internal fun ruwanoCheckboxColors(): CheckboxColors = CheckboxDefaults.colors(
    checkedColor = RuwanoBrand,
    uncheckedColor = RuwanoMuted,
    checkmarkColor = RuwanoWhite,
)

/** Every filled button that confirms or goes on: brand violet with white text. */
@Composable
internal fun ruwanoAccentButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = RuwanoBrand,
    contentColor = RuwanoWhite,
    disabledContainerColor = RuwanoSurfaceHigh,
    disabledContentColor = RuwanoDarkGray,
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = RuwanoFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
)

/** One type scale, all in Readex Pro. A Text without a style gets bodyLarge, so the family reaches every screen. */
private val RuwanoTypography = Typography(
    displayLarge = style(88, 92, FontWeight.ExtraLight, -2.5),
    displayMedium = style(56, 62, FontWeight.Light, -1.0),
    displaySmall = style(40, 46, FontWeight.Light, -0.5),
    headlineLarge = style(32, 38, FontWeight.SemiBold, -0.4),
    headlineMedium = style(28, 34, FontWeight.SemiBold, -0.3),
    headlineSmall = style(24, 30, FontWeight.SemiBold, -0.2),
    titleLarge = style(20, 26, FontWeight.SemiBold),
    titleMedium = style(17, 24, FontWeight.Medium),
    titleSmall = style(15, 20, FontWeight.Medium),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(15, 22, FontWeight.Normal),
    bodySmall = style(13, 18, FontWeight.Normal),
    labelLarge = style(15, 20, FontWeight.Medium, 0.1),
    labelMedium = style(13, 18, FontWeight.Medium, 0.4),
    labelSmall = style(11, 16, FontWeight.Medium, 0.6),
)

/**
 * One corner for everything on the page: buttons, inputs, chips, cards, the segmented control and the cover preview
 * are all [RuwanoRadius]. Only what floats above the page (dialogs, sheets) takes one step more, and tiny marks
 * (a badge, a checkbox) one step less. No other radius is hand-picked in a screen: use [RuwanoButtonShape] or
 * `MaterialTheme.shapes`.
 */
val RuwanoRadius = 12.dp
val RuwanoButtonShape = RoundedCornerShape(RuwanoRadius)

private val RuwanoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RuwanoButtonShape,
    medium = RuwanoButtonShape,
    large = RuwanoButtonShape,
    extraLarge = RoundedCornerShape(16.dp),
)

/** The Ruwano theme shared by every screen. */
@Composable
fun RuwanoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        // Every role is set, so a dialog, switch, checkbox or text field without explicit colors still lands on
        // the Ruwano palette, never on stock Material purple.
        colorScheme = darkColorScheme(
            // White, not violet: default text buttons (dialog OK / Cancel) read as plain actions.
            primary = RuwanoWhite,
            onPrimary = RuwanoBlack,
            primaryContainer = RuwanoBrand,
            onPrimaryContainer = RuwanoWhite,
            secondary = RuwanoAccent,
            onSecondary = RuwanoBlack,
            secondaryContainer = RuwanoSurfaceHigh,
            onSecondaryContainer = RuwanoWhite,
            tertiary = RuwanoAccent,
            onTertiary = RuwanoBlack,
            background = RuwanoBlack,
            onBackground = RuwanoWhite,
            surface = RuwanoBlack,
            onSurface = RuwanoWhite,
            surfaceVariant = RuwanoSurfaceHigh,
            onSurfaceVariant = RuwanoLightGray,
            surfaceContainerLowest = RuwanoBlack,
            surfaceContainerLow = RuwanoSurface,
            surfaceContainer = RuwanoSurface,
            surfaceContainerHigh = RuwanoSurface,
            surfaceContainerHighest = RuwanoSurfaceHigh,
            surfaceTint = Color.Transparent,
            outline = RuwanoOutline,
            outlineVariant = RuwanoHairline,
            error = RuwanoCoral,
            onError = RuwanoBlack,
        ),
        typography = RuwanoTypography,
        shapes = RuwanoShapes,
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
