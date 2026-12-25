package com.ruwano.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.rememberAppIcon

/*
 * An app's own icon, drawn only while "Show app icons" is on (Settings, off by default; DESIGN.md). Used wherever
 * an app is named: Home, the app list, Hidden apps, Approved apps, the cover's app picker, app menus and covers.
 * Decorative: the name beside it says what the app is, so TalkBack skips the picture. Nothing is drawn while the
 * setting is off. In a row, an icon not loaded yet holds its place as an empty tile; a cover shows none until it loads.
 */

/** Before an app's name in a row or a dialog title: 32dp, then a 12dp gap. */
@Composable
fun AppIcon(packageName: String, label: String? = null) {
    // In-memory state: one lifecycle observer per row of a long list cost more than it saved (Compose performance audit).
    val on by AppPrefsStore.showIcons.collectAsState()
    if (!on) return
    // An app whose icon is still loading, or cannot be drawn, keeps an empty tile in the icon's place: its name
    // started at the icon's edge and broke the list's column (phone test: CloudVeil Messenger).
    val icon = rememberAppIcon(packageName)
    if (icon != null) {
        IconImage(icon, ROW_ICON)
    } else {
        // I-02: the app's first letter in the same soft square, never an empty or dark tile.
        // The row's own label when it has one: each row searched the whole app list for its name.
        val letter = if (label != null) {
            remember(label) { label.trim().firstOrNull()?.uppercase() ?: "" }
        } else {
            val catalog by com.ruwano.launcher.data.AppCatalog.apps.collectAsState()
            remember(packageName, catalog) {
                catalog.firstOrNull { it.packageName == packageName }?.label?.trim()?.firstOrNull()?.uppercase() ?: ""
            }
        }
        Box(
            // Decorative, like the icon it stands in for: the row already says the app's name.
            Modifier.size(ROW_ICON).clip(ICON_SHAPE).background(RuwanoSurfaceHighest).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(letter, style = MaterialTheme.typography.labelLarge, color = RuwanoTextSecondary)
        }
    }
    Spacer(Modifier.width(RuwanoSpace12))
}

/** Over the title of a cover (paused app, closed app): 56dp, then a 16dp gap. */
@Composable
fun CoverAppIcon(packageName: String) {
    val icon = shownIcon(packageName) ?: return
    IconImage(icon, COVER_ICON)
    Spacer(Modifier.height(RuwanoSpace16))
}

@Composable
private fun shownIcon(packageName: String): ImageBitmap? {
    val on by AppPrefsStore.showIcons.collectAsState()
    return if (on) rememberAppIcon(packageName) else null
}

@Composable
private fun IconImage(icon: ImageBitmap, size: Dp) {
    Image(
        bitmap = icon,
        contentDescription = null,
        modifier = Modifier.size(size).clip(ICON_SHAPE),
    )
}

/** A soft square: a quarter of the side, so 8dp at 32dp and 14dp at 56dp. */
private val ICON_SHAPE = RoundedCornerShape(25)

private val ROW_ICON = 32.dp
private val COVER_ICON = 56.dp
