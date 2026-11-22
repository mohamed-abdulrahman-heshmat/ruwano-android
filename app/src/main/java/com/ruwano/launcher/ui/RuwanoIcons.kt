package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.sp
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
 * The header every secondary screen uses (finding P11): the arrow's glyph lines up with the content edge
 * (the 48dp touch target's 12dp inner inset is pulled outward), the title sits close to it, and long
 * titles wrap with a tight line height instead of a wide gap.
 */
@Composable
fun PageHeader(title: String, onBack: (() -> Unit)?) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            BackButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp))
        }
        androidx.compose.material3.Text(
            title,
            fontSize = 26.sp,
            lineHeight = 31.sp,
            color = RuwanoWhite,
            // A heading, so TalkBack can jump between pages' titles and sections (DESIGN.md).
            modifier = (if (onBack != null) Modifier.offset(x = (-8).dp) else Modifier)
                .semantics { heading() },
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
