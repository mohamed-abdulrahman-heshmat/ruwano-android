package com.ruwano.launcher.ui.pin

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.R
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.quantityString

/**
 * In-app digit pad: no system keyboard, autofill or clipboard. It stays left-to-right inside a mirrored
 * screen. Keys are labelled in the user's numerals but always send ASCII digits.
 */
@Composable
fun DigitPad(onDigit: (Char) -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // Phone-sized in landscape and on a tablet too: a pad stretched across the screen put 1 and 3 a hand apart.
        Column(modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = PAD_MAX_WIDTH)) {
            for (row in listOf(listOf(1, 2, 3), listOf(4, 5, 6), listOf(7, 8, 9))) {
                Row(Modifier.fillMaxWidth()) {
                    for (n in row) {
                        Key(label(n), description = label(n)) { onDigit('0' + n) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f).height(KEY_HEIGHT))
                Key(label(0), description = label(0)) { onDigit('0') }
                Key("⌫", description = stringResource(R.string.pin_delete)) { onDelete() }
            }
        }
    }
}

@Composable
private fun RowScope.Key(text: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            // Grows with a large font instead of cutting the digit.
            .heightIn(min = KEY_HEIGHT)
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 28.sp, color = RuwanoWhite)
    }
}

private val KEY_HEIGHT = 64.dp

private val PAD_MAX_WIDTH = 400.dp

// 0-9 in every language, as everywhere in Ruwano (see LatinDigits). The pad showed ٠-٩ on an Arabic phone.
private fun label(n: Int): String = n.toString()

/** Masked PIN dots. The count is announced, the digits never are. */
@Composable
fun PinDots(count: Int, modifier: Modifier = Modifier) {
    val description = quantityString(R.plurals.pin_dots_desc, count.toLong())
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(count) {
            Text("●", fontSize = 22.sp, color = RuwanoAccent)
        }
    }
}

/** While this is in the composition, screenshots and the recents thumbnail of the window are blocked. */
@Composable
fun SecureWindow() {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
