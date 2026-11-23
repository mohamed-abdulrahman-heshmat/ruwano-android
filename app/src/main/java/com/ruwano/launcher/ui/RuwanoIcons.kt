package com.ruwano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R

/**
 * The one back button every screen uses: a real arrow glyph (not a text label), from Material's
 * icon set so it auto-mirrors in RTL instead of needing hand-coded direction logic.
 */
@Composable
fun BackButton(onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.setup_back),
            tint = if (enabled) RuwanoWhite else RuwanoDarkGray,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * The header every secondary screen uses: the back arrow on its own row (its glyph lined up with the content edge),
 * then the page title in large type. Long titles wrap with a tight line height.
 */
@Composable
fun PageHeader(title: String, onBack: (() -> Unit)?) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
        if (onBack != null) {
            BackButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp))
        } else {
            androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        }
        PageTitle(title)
    }
}

/** A page's title in large type. A heading, so TalkBack can jump between pages' titles and sections. */
@Composable
fun PageTitle(title: String) {
    androidx.compose.material3.Text(
        title,
        style = androidx.compose.material3.MaterialTheme.typography.headlineLarge,
        color = RuwanoWhite,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp).semantics { heading() },
    )
}

/**
 * The back arrow of a page whose title scrolls (PageFrame). Its glyph lines up with the content edge; once content
 * has scrolled under it, a hairline marks the edge so rows never look cut off.
 */
@Composable
fun PageBackBar(onBack: () -> Unit, scrolled: Boolean) {
    androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
            BackButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp))
        }
        androidx.compose.foundation.layout.Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (scrolled) RuwanoHairline else RuwanoHairline.copy(alpha = 0f)),
        )
    }
}

/**
 * Material's outlined "camera_alt" (Apache 2.0), for the Camera button on Step Away. Copied here because it is the
 * only icon Ruwano used from material-icons-extended, a very large library that made every debug build and APK
 * bigger and slower to build. Every other icon comes from material-icons-core.
 */
internal val CameraOutlined: ImageVector by lazy {
    ImageVector.Builder(
        name = "Outlined.CameraAlt",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(CAMERA_PATH), fill = SolidColor(RuwanoBlack)).build()
}

private const val CAMERA_PATH =
    "M14.12,4l1.83,2L20,6v12L4,18L4,6h4.05l1.83,-2h4.24M15,2L9,2L7.17,4L4,4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16" +
        "c1.1,0 2,-0.9 2,-2L22,6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2zM12,9c1.65,0 3,1.35 3,3s-1.35,3 -3,3 -3,-1.35 -3,-3" +
        " 1.35,-3 3,-3m0,-2c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5z"
