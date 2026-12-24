package com.ruwano.launcher.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R

/** IBM Plex Sans Arabic (SIL OFL 1.1, assets/IBMPlexSansArabic-OFL.txt): one family for Arabic and Latin, so both scripts match. */
internal val RuwanoFont = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_extralight, FontWeight.ExtraLight),
    Font(R.font.ibm_plex_sans_arabic_light, FontWeight.Light),
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
)

/** Every Switch in the app: a yellow track with a dark thumb when on, quiet grays when off. */
@Composable
internal fun ruwanoSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = RuwanoSwitchThumbOn,
    checkedTrackColor = RuwanoSwitchTrackOn,
    checkedBorderColor = RuwanoSwitchTrackOn,
    uncheckedThumbColor = RuwanoSwitchThumbOff,
    uncheckedTrackColor = RuwanoSwitchTrackOff,
    uncheckedBorderColor = RuwanoSwitchBorderOff,
)

/** Every Checkbox in the app. A locked one (an app that is always on) keeps its tick in the disabled gray. */
@Composable
internal fun ruwanoCheckboxColors(): CheckboxColors = CheckboxDefaults.colors(
    checkedColor = RuwanoAndroidCheckboxBackgroundOn,
    uncheckedColor = RuwanoAndroidCheckboxBorderOff,
    checkmarkColor = RuwanoAndroidCheckboxMarkOn,
    disabledCheckedColor = RuwanoDisabledLabel,
    disabledUncheckedColor = RuwanoDisabledLabel,
)

private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
    fontFamily = RuwanoFont,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
)

/**
 * One type scale, all in IBM Plex Sans Arabic. A Text without a style gets bodyLarge, so the family reaches every screen.
 * No letter spacing: it pulls joined Arabic letters apart.
 */
private val RuwanoTypography = Typography(
    displayLarge = style(88, 124, FontWeight.ExtraLight),
    displayMedium = style(56, 80, FontWeight.Light),
    displaySmall = style(40, 56, FontWeight.Light),
    headlineLarge = style(32, 48, FontWeight.SemiBold),
    headlineMedium = style(28, 40, FontWeight.SemiBold),
    headlineSmall = style(24, 36, FontWeight.SemiBold),
    titleLarge = style(20, 30, FontWeight.SemiBold),
    titleMedium = style(17, 26, FontWeight.Medium),
    titleSmall = style(15, 24, FontWeight.Medium),
    bodyLarge = style(16, 26, FontWeight.Normal),
    bodyMedium = style(15, 24, FontWeight.Normal),
    bodySmall = style(13, 22, FontWeight.Normal),
    labelLarge = style(15, 24, FontWeight.Medium),
    labelMedium = style(13, 20, FontWeight.Medium),
    labelSmall = style(11, 18, FontWeight.Medium),
)

/**
 * One corner for everything on the page: [RuwanoRadius]. Only what floats above the page (dialogs, sheets) takes one step
 * more, and chips one step less. No other radius is hand-picked in a screen: use [RuwanoButtonShape], [RuwanoChipShape]
 * or `MaterialTheme.shapes`.
 */
private val RuwanoShapes = Shapes(
    extraSmall = RuwanoChipShape,
    small = RuwanoButtonShape,
    medium = RuwanoButtonShape,
    large = RuwanoButtonShape,
    extraLarge = RoundedCornerShape(RuwanoRadiusLarge),
)

/** The Ruwano theme shared by every screen. */
@Composable
fun RuwanoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        // Every role is set, so a dialog, switch, checkbox or text field without explicit colors still lands on
        // the Ruwano palette, never on a stock Material color.
        colorScheme = darkColorScheme(
            primary = RuwanoActionPrimaryBackground,
            onPrimary = RuwanoActionPrimaryLabel,
            primaryContainer = RuwanoActionPrimaryBackground,
            onPrimaryContainer = RuwanoActionPrimaryLabel,
            inversePrimary = RuwanoActionPrimaryBorder,
            secondary = RuwanoSelectionMark,
            onSecondary = RuwanoActionPrimaryLabel,
            secondaryContainer = RuwanoSurfaceHighest,
            onSecondaryContainer = RuwanoTextPrimary,
            tertiary = RuwanoSelectionMark,
            onTertiary = RuwanoActionPrimaryLabel,
            tertiaryContainer = RuwanoSurfaceHighest,
            onTertiaryContainer = RuwanoTextPrimary,
            background = RuwanoSurfaceScreen,
            onBackground = RuwanoTextPrimary,
            surface = RuwanoSurfaceScreen,
            onSurface = RuwanoTextPrimary,
            surfaceVariant = RuwanoSurfaceHighest,
            onSurfaceVariant = RuwanoTextSecondary,
            surfaceTint = Color.Transparent,
            inverseSurface = RuwanoTextPrimary,
            inverseOnSurface = RuwanoSurfaceScreen,
            error = RuwanoStatusDanger,
            onError = RuwanoTextOnStatus,
            errorContainer = RuwanoActionDangerBackground,
            onErrorContainer = RuwanoActionDangerLabel,
            outline = RuwanoControlBorder,
            outlineVariant = RuwanoLineDivider,
            scrim = RuwanoSurfaceScrim,
            surfaceBright = RuwanoSurfaceHighest,
            surfaceDim = RuwanoSurfaceScreen,
            surfaceContainerLowest = RuwanoSurfaceScreen,
            surfaceContainerLow = RuwanoSurfaceRaised,
            surfaceContainer = RuwanoSurfaceRaised,
            surfaceContainerHigh = RuwanoSurfaceRaised,
            surfaceContainerHighest = RuwanoSurfaceHighest,
        ),
        typography = RuwanoTypography,
        shapes = RuwanoShapes,
    ) {
        CompositionLocalProvider(LocalIndication provides RuwanoRowIndication, content = content)
    }
}

/** A quantity string with the count as its only argument (correct plural forms, including Arabic). */
@Composable
internal fun quantityString(id: Int, count: Long): String {
    val n = count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    return LocalContext.current.resources.getQuantityString(id, n, n)
}

/**
 * Draws behind see-through system bars with light icons. Ruwano is dark whatever the phone's theme; the default
 * follows the phone's theme, and on a phone in light theme the status bar icons were dark on black (unseen) and
 * the 3-button navigation bar a white strip under the dark page (owner's phone, 2026-11-17).
 */
fun ComponentActivity.blackSystemBars() = enableEdgeToEdge(
    statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
)
