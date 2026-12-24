package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
 * The page column every full screen uses: [readingWidth], then the 20dp screen margin and 16dp vertical rhythm.
 * [top] false leaves the top to a bar that sits at the very top (see PageFrame).
 */
internal fun Modifier.pageBody(top: Boolean = true): Modifier =
    this.readingWidth().padding(start = RuwanoScreenEdge, end = RuwanoScreenEdge, top = if (top) 16.dp else 0.dp, bottom = 16.dp)
