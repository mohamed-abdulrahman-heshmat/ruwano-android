package com.ruwano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * The widest a page's column of text and rows may grow. A phone held upright (360-430dp) is narrower and sees
 * no change. In landscape, on a tablet or a foldable, a full-width page made 120-character lines and switches far
 * from their labels; the column is held at this width and centered instead.
 */
internal val MAX_READING_WIDTH = RuwanoReadingWidth

/**
 * Centers the page in the available width and caps it at [MAX_READING_WIDTH]. Goes after `fillMaxSize()` and any
 * full-bleed background or insets, and before the page's own padding.
 */
internal fun Modifier.readingWidth(): Modifier =
    this.wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = MAX_READING_WIDTH).fillMaxWidth()

/**
 * The page column every full screen uses: [readingWidth], then the 20dp screen margin and 16dp above and below.
 * [top] false leaves the top to a bar that sits at the very top (see PageFrame), and 24dp under the page.
 */
internal fun Modifier.pageBody(top: Boolean = true): Modifier =
    this.readingWidth().padding(
        start = RuwanoScreenEdge,
        end = RuwanoScreenEdge,
        top = if (top) RuwanoSpace16 else 0.dp,
        bottom = if (top) RuwanoSpace16 else RuwanoSpace24,
    )

/** The page's color behind everything, and the room for the system bars and the keyboard: for a screen drawn outside the launcher's frame. */
internal fun Modifier.screenSurface(): Modifier = this.fillMaxSize().background(RuwanoSurfaceScreen).safeDrawingPadding()

/**
 * The frame of a full screen that is a step of something: setup, the PIN, turning protection off, "Not available". Its content
 * takes the room and scrolls, and its actions stay at the bottom ([FooterButtons], or the page's one button). A page that is
 * read or changed uses PageFrame.
 */
@Composable
internal fun ScreenFrame(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.screenSurface().pageBody(), content = content)
}
