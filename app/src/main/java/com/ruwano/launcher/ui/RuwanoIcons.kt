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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.R

/**
 * The one back button every screen uses: a real arrow glyph (not a text label), from Material's
 * icon set so it auto-mirrors in RTL instead of needing hand-coded direction logic.
 */
@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.setup_back),
            tint = if (enabled) RuwanoTextPrimary else RuwanoDisabledLabel,
            modifier = Modifier.size(RuwanoIconSizeDefault),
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
            // Same place as PageBackBar's arrow: its callers' bodies start without top padding.
            BackButton(onClick = onBack, modifier = Modifier.padding(top = RuwanoSpace8, bottom = RuwanoSpace4).offset(x = (-12).dp))
        } else {
            androidx.compose.foundation.layout.Spacer(Modifier.size(RuwanoSpace12))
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
        color = RuwanoTextPrimary,
        modifier = Modifier.fillMaxWidth().padding(top = RuwanoSpace4, bottom = RuwanoSpace24).semantics { heading() },
    )
}

/**
 * The title of a page that is not a scrolling PageFrame: the blocked page, the PIN pages, the paused cover, setup. The same
 * type and the same heading role as [PageTitle], so every page opens the same way and TalkBack finds its title.
 */
@Composable
fun ScreenTitle(
    title: String,
    modifier: Modifier = Modifier,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
) {
    androidx.compose.material3.Text(
        title,
        style = androidx.compose.material3.MaterialTheme.typography.headlineLarge,
        color = RuwanoTextPrimary,
        textAlign = textAlign,
        modifier = modifier.semantics { heading() },
    )
}

/**
 * The back arrow of a page whose large title scrolls (PageFrame): Material 3's large top app bar. Once the large
 * title has scrolled away ([collapsed]), the same title shows small beside the arrow, so the page keeps its name
 * (owner's review: an arrow alone gave no context). The arrow's glyph lines up with the content edge; no hairline.
 */
@Composable
fun PageBackBar(onBack: () -> Unit, title: String? = null, collapsed: Boolean = false, enabled: Boolean = true) {
    val shown = androidx.compose.animation.core.animateFloatAsState(if (collapsed && title != null) 1f else 0f, label = "barTitle")
    // Only the title coming and going recomposes the bar; the fade between is read in the draw phase (graphicsLayer).
    val titleDrawn by androidx.compose.runtime.remember(shown) { androidx.compose.runtime.derivedStateOf { shown.value > 0f } }
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().padding(top = RuwanoSpace8, bottom = RuwanoSpace4),
        contentAlignment = androidx.compose.ui.Alignment.CenterStart,
    ) {
        BackButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp), enabled = enabled)
        if (title != null && titleDrawn) {
            // Visual only while the large title, a heading, is in the page: TalkBack reads that one.
            androidx.compose.material3.Text(
                title,
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                color = RuwanoTextPrimary,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier
                    // After the arrow, which starts 12dp before the content edge.
                    .padding(start = RuwanoTouchTarget - RuwanoSpace4)
                    .graphicsLayer { alpha = shown.value }
                    .clearAndSetSemantics {},
            )
        }
    }
}

/** True once a page has scrolled past its large title, for [PageBackBar]. */
@Composable
fun titleScrolledAway(scroll: androidx.compose.foundation.ScrollState): Boolean {
    // One line of PageTitle's type (it follows the font size setting) plus its padding: the bar's title appears as
    // the large one leaves.
    val line = androidx.compose.material3.MaterialTheme.typography.headlineLarge.lineHeight
    val past = with(androidx.compose.ui.platform.LocalDensity.current) { line.roundToPx() + TITLE_PADDING.roundToPx() }
    val away by androidx.compose.runtime.remember(scroll, past) { androidx.compose.runtime.derivedStateOf { scroll.value > past } }
    return away
}

/** PageTitle's top and bottom padding together. */
private val TITLE_PADDING = 28.dp

/**
 * Material's outlined "backspace" (Apache 2.0), for the PIN pad's delete key. A drawn icon instead of the "⌫"
 * character, whose shape and weight changed with the phone's fonts.
 */
internal val BackspaceOutlined: ImageVector by lazy { materialPath("Outlined.Backspace", BACKSPACE_PATH) }

/** Material's "cancel" (Apache 2.0): something went wrong. The core icon set does not have it. */
internal val StatusProblem: ImageVector by lazy {
    materialPath(
        "Filled.Cancel",
        "M12,2C6.47,2 2,6.47 2,12s4.47,10 10,10 10,-4.47 10,-10S17.53,2 12,2z" +
            "M17,15.59L15.59,17 12,13.41 8.41,17 7,15.59 10.59,12 7,8.41 8.41,7 12,10.59 15.59,7 17,8.41 13.41,12 17,15.59z",
    )
}

/** Material's "priority_high" (Apache 2.0): an optional step not taken, in a status mark. */
internal val MarkAttention: ImageVector by lazy {
    materialPath("Filled.PriorityHigh", "M12,19m-2,0a2,2 0,1 1,4 0a2,2 0,1 1,-4 0M10,3h4v12h-4z")
}

/** Material's "remove" (Apache 2.0): a state that is not known yet, in a status mark. */
internal val MarkUnknown: ImageVector by lazy { materialPath("Filled.Remove", "M19,13H5v-2h14v2z") }

/** Material's "mic" (Apache 2.0): recording a voice note in the journal. */
internal val MicIcon: ImageVector by lazy {
    materialPath(
        "Filled.Mic",
        "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
            "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11L5,11c0,3.41 2.72,6.23 6,6.72L11,21h2v-3.28" +
            "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z",
    )
}

/** Material's "pause" (Apache 2.0). */
internal val PauseIcon: ImageVector by lazy { materialPath("Filled.Pause", "M6,19h4L10,5L6,5v14zM14,5v14h4L18,5h-4z") }

/** Material's "stop" (Apache 2.0). */
internal val StopIcon: ImageVector by lazy { materialPath("Filled.Stop", "M6,6h12v12H6z") }

private fun materialPath(name: String, path: String): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = addPathNodes(path),
    // Never seen: Icon paints the whole shape in its tint.
    fill = SolidColor(RuwanoTextPrimary),
).build()

private const val BACKSPACE_PATH =
    "M22,3H7c-0.69,0 -1.23,0.35 -1.59,0.88L0,12l5.41,8.11c0.36,0.53 0.9,0.89 1.59,0.89h15c1.1,0 2,-0.9 2,-2V5" +
        "c0,-1.1 -0.9,-2 -2,-2zM22,19H7.07L2.4,12l4.66,-7H22v14zM10.41,17L14,13.41 17.59,17 19,15.59 15.41,12 19,8.41" +
        " 17.59,7 14,10.59 10.41,7 9,8.41 12.59,12 9,15.59z"
