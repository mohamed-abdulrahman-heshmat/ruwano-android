package com.ruwano.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.rememberAppIcon

/*
 * An app's own icon, drawn only while "Show app icons" is on (Settings, off by default; DESIGN.md). Used wherever
 * an app is named: Home, the app list, Hidden apps, Approved apps, the cover's app picker, app menus and covers.
 * Decorative: the name beside it says what the app is, so TalkBack skips the picture. Nothing is drawn while the
 * setting is off or until [com.ruwano.launcher.data.AppIconCache] has the icon.
 */

/** Before an app's name in a row or a dialog title: 32dp, then a 12dp gap. */
@Composable
fun AppIcon(packageName: String) {
    val icon = shownIcon(packageName) ?: return
    IconImage(icon, ROW_ICON)
    Spacer(Modifier.width(12.dp))
}

/** Over the title of a cover (paused app, closed app): 56dp, then a 16dp gap. */
@Composable
fun CoverAppIcon(packageName: String) {
    val icon = shownIcon(packageName) ?: return
    IconImage(icon, COVER_ICON)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun shownIcon(packageName: String): ImageBitmap? {
    val on by AppPrefsStore.showIcons.collectAsStateWithLifecycle()
    return if (on) rememberAppIcon(packageName) else null
}

@Composable
private fun IconImage(icon: ImageBitmap, size: Dp) {
    Image(
        bitmap = icon,
        contentDescription = null,
        modifier = Modifier.size(size).clip(RoundedCornerShape(size / 4)),
    )
}

private val ROW_ICON = 32.dp
private val COVER_ICON = 56.dp
