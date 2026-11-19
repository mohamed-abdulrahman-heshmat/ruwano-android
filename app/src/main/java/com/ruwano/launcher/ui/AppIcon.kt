package com.ruwano.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.data.AppIconCache
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.rememberAppIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * An app's own icon, drawn only while "Show app icons" is on (Settings, off by default; DESIGN.md). Used wherever
 * an app is named: Home, the app list, Hidden apps, Approved apps, the cover's app picker, app menus and covers.
 * Decorative: the name beside it says what the app is, so TalkBack skips the picture. Draws nothing while the
 * setting is off or the icon is not loaded yet; an icon missing from the cache is loaded off the main thread.
 *
 * [above] puts the gap under the icon (a cover, icon over the title); otherwise the gap follows it in a row.
 */
@Composable
fun AppIcon(packageName: String, size: Dp = ROW_ICON, above: Boolean = false) {
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    if (!prefs.showIcons) return
    val context = LocalContext.current
    LaunchedEffect(packageName) {
        if (AppIconCache.get(packageName) == null) {
            withContext(Dispatchers.IO) { AppIconCache.load(context.applicationContext, packageName) }
        }
    }
    val icon = rememberAppIcon(packageName) ?: return
    Image(
        bitmap = icon,
        contentDescription = null,
        modifier = Modifier.size(size).clip(RoundedCornerShape(size / 4)),
    )
    if (above) Spacer(Modifier.height(16.dp)) else Spacer(Modifier.width(if (size > ROW_ICON) 16.dp else 12.dp))
}

/** Icon size in a list row or a dialog title. */
val ROW_ICON = 32.dp

/** Icon size over the title of a cover (paused app, closed app). */
val COVER_ICON = 56.dp
