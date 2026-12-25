package com.ruwano.launcher.ui.pin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key as HardKey
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R
import com.ruwano.launcher.core.WindowHolds
import com.ruwano.launcher.ui.BackspaceOutlined
import com.ruwano.launcher.ui.RuwanoSurfaceRaised
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.quantityString

/**
 * In-app digit pad: no system keyboard, autofill or clipboard. It stays left-to-right inside a mirrored
 * screen. Keys are labelled in the user's numerals but always send ASCII digits.
 */
@Composable
fun DigitPad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Enter on a hardware keyboard: the screen's own OK or Next, which checks for itself whether it can go on. */
    onEnter: (() -> Unit)? = null,
) {
    // A hardware keyboard or a remote's number keys type into the same pad: the same onDigit and onDelete as a tap,
    // so every PIN rule, wrong-try count and wait applies unchanged, and nothing is typed while the pad is disabled.
    // Focus is only asked for when the phone reports such keys: a touch-only phone is left exactly as it was.
    val keys = remember { FocusRequester() }
    val hasKeys = LocalConfiguration.current.hasHardwareKeys()
    LaunchedEffect(hasKeys) { if (hasKeys) keys.requestFocus() }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // Phone-sized in landscape and on a tablet too: a pad stretched across the screen put 1 and 3 a hand apart.
        Column(
            modifier
                .fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = PAD_MAX_WIDTH)
                // Before the focus target, so it sees the keys while the pad (or one of its keys) has focus. A plain
                // focus target, not focusable(): it adds nothing TalkBack would stop on.
                .onKeyEvent { event -> enabled && padKey(event, onDigit, onDelete, onEnter) }
                .focusRequester(keys)
                .focusTarget(),
        ) {
            for (row in listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))) {
                Row(Modifier.fillMaxWidth()) {
                    for (n in row) {
                        Key(label(n), description = label(n), enabled = enabled) { onDigit('0' + n) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f).height(KEY_CELL))
                Key(label(0), description = label(0), enabled = enabled) { onDigit('0') }
                Key(null, description = stringResource(R.string.pin_delete), enabled = enabled) { onDelete() }
            }
        }
    }
}

/** A rounded-square key: a digit, or with [text] null the delete key's drawn icon. */
@Composable
private fun RowScope.Key(text: String?, description: String, enabled: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    // Grows with a large font instead of cutting the digit.
    Box(Modifier.weight(1f).heightIn(min = KEY_CELL), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .alpha(if (enabled) 1f else DISABLED_ALPHA)
                // A floor, not a fixed size: at a large font the digit grew past 70dp and was cut.
                .sizeIn(minWidth = com.ruwano.launcher.ui.RuwanoHeightKeypadKey, minHeight = com.ruwano.launcher.ui.RuwanoHeightKeypadKey)
                .clip(com.ruwano.launcher.ui.RuwanoButtonShape)
                .background(RuwanoSurfaceRaised)
                .semantics { contentDescription = description }
                // A button for TalkBack, and a light tick under the finger (a keypad that gives no touch feedback feels dead).
                .clickable(enabled = enabled, role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            contentAlignment = Alignment.Center,
        ) {
            if (text == null) {
                Icon(
                    BackspaceOutlined,
                    contentDescription = null,
                    tint = RuwanoTextPrimary,
                    modifier = Modifier.size(com.ruwano.launcher.ui.RuwanoIconSizeLarge),
                )
            } else {
                Text(text, style = com.ruwano.launcher.ui.RuwanoKeypad, color = RuwanoTextPrimary)
            }
        }
    }
}

/**
 * A digit (top row or number pad) or Backspace from a hardware keyboard or remote, sent as the matching tap. A held
 * key's repeats are taken and dropped, so holding a key types one digit. Enter, given [onEnter], is the screen's OK:
 * it only reaches the pad when no key of the pad has focus, since a focused key takes Enter as its own press. Anything
 * with Shift, Ctrl, Alt or Meta, and every other key (Back, arrows), is left to the system and to focus moves.
 */
private fun padKey(event: KeyEvent, onDigit: (Char) -> Unit, onDelete: () -> Unit, onEnter: (() -> Unit)?): Boolean {
    val modified = event.isShiftPressed || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
    val digit = DIGIT_KEYS.indexOf(event.key).takeIf { it >= 0 } ?: NUMPAD_KEYS.indexOf(event.key).takeIf { it >= 0 }
    val delete = event.key == HardKey.Backspace
    val enter = onEnter != null && (event.key == HardKey.Enter || event.key == HardKey.NumPadEnter)
    if (event.type != KeyEventType.KeyDown || modified || (digit == null && !delete && !enter)) return false
    if (event.nativeKeyEvent.repeatCount == 0) {
        when {
            digit != null -> onDigit('0' + digit)
            delete -> onDelete()
            else -> onEnter?.invoke()
        }
    }
    return true
}

private val DIGIT_KEYS = listOf(
    HardKey.Zero, HardKey.One, HardKey.Two, HardKey.Three, HardKey.Four,
    HardKey.Five, HardKey.Six, HardKey.Seven, HardKey.Eight, HardKey.Nine,
)

private val NUMPAD_KEYS = listOf(
    HardKey.NumPad0, HardKey.NumPad1, HardKey.NumPad2, HardKey.NumPad3, HardKey.NumPad4,
    HardKey.NumPad5, HardKey.NumPad6, HardKey.NumPad7, HardKey.NumPad8, HardKey.NumPad9,
)

/** A keyboard that is plugged in and not slid away, or a D-pad (a TV remote). */
private fun Configuration.hasHardwareKeys(): Boolean =
    (keyboard != Configuration.KEYBOARD_NOKEYS && hardKeyboardHidden != Configuration.HARDKEYBOARDHIDDEN_YES) ||
        (navigation == Configuration.NAVIGATION_DPAD && navigationHidden != Configuration.NAVIGATIONHIDDEN_YES)

/** Half of the 12dp between two keys, on each side of a key. */
private val KEY_CELL = com.ruwano.launcher.ui.RuwanoHeightKeypadKey + 12.dp

/** The pad while a lockout runs: still there, plainly not for pressing. */
private const val DISABLED_ALPHA = 0.38f

private val PAD_MAX_WIDTH = KEY_CELL * 3

// 0-9 in every language, as everywhere in Ruwano (see LatinDigits). The pad showed ٠-٩ on an Arabic phone.
private fun label(n: Int): String = n.toString()

/** Masked PIN dots. The count is announced, the digits never are. */
@Composable
fun PinDots(count: Int, modifier: Modifier = Modifier) {
    val description = quantityString(R.plurals.pin_dots_desc, count.toLong())
    // A PIN can be up to 16 digits: from the tenth the dots get smaller and closer, so they stay on a narrow screen.
    val dot = if (count <= 9) com.ruwano.launcher.ui.RuwanoWidthPinDot else com.ruwano.launcher.ui.RuwanoWidthPinDotSmall
    val gap = if (count <= 9) 14.dp else 6.dp
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The PIN's length is not fixed, so only the digits typed are drawn; with none, one empty ring.
        if (count == 0) {
            // Not the outline gray: an empty ring must read at 3:1 against the page.
            Box(Modifier.size(dot).border(com.ruwano.launcher.ui.RuwanoBorder, com.ruwano.launcher.ui.RuwanoAndroidPinDotBorderOff, CircleShape))
        }
        repeat(count) {
            Box(Modifier.size(dot).clip(CircleShape).background(com.ruwano.launcher.ui.RuwanoAndroidPinDotMarkOn))
        }
    }
}

/**
 * While this is in the composition, screenshots and the recents thumbnail of the window are blocked. Holds are counted
 * per window, so when two of these overlap (one screen leaving while the next arrives) the flag stays until both are gone.
 */
@Composable
fun SecureWindow() {
    val window = LocalContext.current.findActivity()?.window
    DisposableEffect(window) {
        if (window != null && secureHolds.take(window)) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (window != null && secureHolds.give(window)) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

private val secureHolds = WindowHolds<Window>()

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
