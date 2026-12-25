package com.ruwano.launcher.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/*
 * The design tokens of Ruwano on Android: the Figma file "Ruwano Brand", Tokens 2.3.2, dark values (the app is dark only).
 * A name says what a color is for, so two names may hold the same value: pick by the role on screen, never by the look.
 * The light values, which only Windows reads, are in tools/design_tokens.py. No screen writes a color of its own.
 */

// Surfaces
/** The page behind everything. */
internal val RuwanoSurfaceScreen = Color(0xFF1E1D21)

/** Cards, dialogs, sheets, digit keys. */
internal val RuwanoSurfaceRaised = Color(0xFF3A393F)

/** A row or a card while it is pressed. */
internal val RuwanoSurfaceRaisedPressed = Color(0xFF4C4A52)

/** Menus, toasts and quiet notes: what lies over a card. */
internal val RuwanoSurfaceHighest = Color(0xFF45444B)

/** Behind dialogs (70%). */
internal val RuwanoSurfaceScrim = Color(0xB3151515)

/** Lines between rows. Decoration only. */
internal val RuwanoLineDivider = Color(0xFF4C4A52)

// Text
/** Titles, names and values. */
internal val RuwanoTextPrimary = Color(0xFFFBF9F2)

/** Body copy under a title, dates, hints, captions. */
internal val RuwanoTextSecondary = Color(0xFFC9C7CE)

/** A link to a website outside the app, always underlined. Nothing else is one. No screen has one; `tools/design_tokens.py` reads it. */
internal val RuwanoTextLink = Color(0xFFF6D85D)

/** Words or a mark on a solid status fill. */
internal val RuwanoTextOnStatus = Color(0xFF2C2B30)

// Buttons
/** The one main button of a screen. */
internal val RuwanoActionPrimaryBackground = Color(0xFFF6D85D)
internal val RuwanoActionPrimaryBackgroundPressed = Color(0xFFE5C644)

/** Dark on yellow: light words on yellow cannot be read. */
internal val RuwanoActionPrimaryLabel = Color(0xFF2C2B30)
internal val RuwanoActionPrimaryBorder = Color(0xFFA18414)

/** A second action. On the page its border carries it: the fill is close to the page's own color. */
internal val RuwanoActionSecondaryBackground = Color(0xFF2C2B30)
internal val RuwanoActionSecondaryBackgroundPressed = Color(0xFF4C4A52)
internal val RuwanoActionSecondaryLabel = Color(0xFFFBF9F2)
internal val RuwanoActionSecondaryBorder = Color(0xFF85838F)

/** A step that turns protection down or removes something. */
internal val RuwanoActionDangerBackground = Color(0xFFFF8FB0)
internal val RuwanoActionDangerBackgroundPressed = Color(0xFFEC7E9F)
internal val RuwanoActionDangerLabel = Color(0xFF2C2B30)

/** Any button that cannot be pressed yet. */
internal val RuwanoDisabledBackground = Color(0xFF45444B)
internal val RuwanoDisabledLabel = Color(0xFF9A98A2)

// Fields, choice and focus
/** Text fields. */
internal val RuwanoControlBackground = Color(0xFF45444B)
internal val RuwanoControlBorder = Color(0xFF85838F)

/** The border or mark of what is chosen. Never text. */
internal val RuwanoSelectionMark = Color(0xFFF6D85D)

/** What a keyboard or a D-pad stands on. */
internal val RuwanoFocusRing = Color(0xFFFBF9F2)

// Status: always with a mark and a word
/** A real check passed. Never shown without one. */
internal val RuwanoStatusSuccess = Color(0xFF34BC86)

/** Being checked, or worth a look. */
internal val RuwanoStatusWarning = Color(0xFFFF8049)

/** Errors and what needs attention. */
internal val RuwanoStatusDanger = Color(0xFFFF8FB0)

// Switch
internal val RuwanoSwitchTrackOn = Color(0xFFF6D85D)
internal val RuwanoSwitchThumbOn = Color(0xFF2C2B30)
internal val RuwanoSwitchTrackOff = Color(0xFF45444B)
internal val RuwanoSwitchThumbOff = Color(0xFFC9C7CE)
internal val RuwanoSwitchBorderOff = Color(0xFF85838F)

// Checkbox and radio
internal val RuwanoAndroidCheckboxBackgroundOn = Color(0xFFF6D85D)
internal val RuwanoAndroidCheckboxMarkOn = Color(0xFF2C2B30)
internal val RuwanoAndroidCheckboxBorderOff = Color(0xFFC9C7CE)
internal val RuwanoRadioMarkOn = Color(0xFFF6D85D)
internal val RuwanoRadioBorderOff = Color(0xFFC9C7CE)

// Segments and chips
internal val RuwanoSegmentBackground = Color(0xFF45444B)
internal val RuwanoSegmentBackgroundSelected = Color(0xFFF6D85D)
internal val RuwanoSegmentLabel = Color(0xFFC9C7CE)
internal val RuwanoSegmentLabelSelected = Color(0xFF2C2B30)

// Progress and breathing
internal val RuwanoProgressBar = Color(0xFFF6D85D)
internal val RuwanoProgressTrack = Color(0xFF45444B)
internal val RuwanoBreathingCircle = Color(0xFFF6D85D)
internal val RuwanoBreathingLabel = Color(0xFF2C2B30)

// Android only: the PIN dots and the cover's floating button
internal val RuwanoAndroidPinDotMarkOn = Color(0xFFF6D85D)
internal val RuwanoAndroidPinDotBorderOff = Color(0xFFC9C7CE)
internal val RuwanoAndroidCoverBubbleBackground = Color(0xFF45444B)
internal val RuwanoAndroidCoverBubbleMark = Color(0xFFF6D85D)

// Corners
/** Everything on the page: buttons, fields, cards. */
val RuwanoRadius = 12.dp

/** What floats above the page: dialogs and sheets. */
internal val RuwanoRadiusLarge = 16.dp

/** Chips and the selected segment. */
internal val RuwanoRadiusSmall = 8.dp

val RuwanoButtonShape = RoundedCornerShape(RuwanoRadius)
internal val RuwanoChipShape = RoundedCornerShape(RuwanoRadiusSmall)

// Lines
internal val RuwanoBorder = 1.5.dp
internal val RuwanoBorderSelected = 2.dp
internal val RuwanoDividerWidth = 1.dp
internal val RuwanoFocusRingWidth = 2.dp
internal val RuwanoFocusRingGap = 2.dp

// Heights
/** Buttons and one-line text fields. */
internal val RuwanoControlHeight = 52.dp
internal val RuwanoTouchTarget = 48.dp

// Icons
/** An icon on its own. */
internal val RuwanoIconSizeDefault = 24.dp

/** The arrow at the end of a row. */
internal val RuwanoIconSizeRow = 22.dp

/** Beside the words of a button, and before a status line. */
internal val RuwanoIconSizeButton = 20.dp

/** Inside a chip, or before a small status line. */
internal val RuwanoIconSizeSmall = 16.dp

/** Backspace on the digit pad. */
internal val RuwanoIconSizeLarge = 28.dp

// Switches, radio marks and status marks
internal val RuwanoWidthSwitch = 52.dp
internal val RuwanoHeightSwitch = 32.dp
internal val RuwanoWidthSwitchThumbOn = 24.dp
internal val RuwanoWidthSwitchThumbOff = 16.dp
internal val RuwanoWidthRadio = 24.dp
internal val RuwanoWidthRadioMark = 12.dp
internal val RuwanoWidthStatusMark = 28.dp
internal val RuwanoWidthStatusDot = 8.dp

// The digit pad and the breathing minute. The seconds of a breath (4, 2, 6) are in core Breathing.Phase.
internal val RuwanoHeightKeypadKey = 70.dp
internal val RuwanoWidthPinDot = 14.dp

/** From the tenth digit, so a long PIN stays on a narrow screen. */
internal val RuwanoWidthPinDotSmall = 11.dp
internal val RuwanoWidthBreathing = 150.dp

// Space
// The brand's steps: every gap and padding is one of these, or one of the named places under them.
internal val RuwanoSpace4 = 4.dp
internal val RuwanoSpace8 = 8.dp
internal val RuwanoSpace12 = 12.dp
internal val RuwanoSpace16 = 16.dp
internal val RuwanoSpace24 = 24.dp
internal val RuwanoSpace32 = 32.dp
internal val RuwanoScreenEdge = 20.dp
internal val RuwanoHomeEdge = 28.dp
internal val RuwanoCardInset = 18.dp
internal val RuwanoCardGap = 12.dp
internal val RuwanoSectionGap = 28.dp
internal val RuwanoReadingWidth = 600.dp
