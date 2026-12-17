package com.ruwano.launcher.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/**
 * TalkBack reads this line out when it appears or changes, without the person moving to it: an error after a
 * tap (wrong PIN, a site name Ruwano cannot use, a save that failed). Before, nothing was said and the button
 * seemed to do nothing (council review of 0.6.11). It also merges what it holds into one node, so a row (a dot and
 * its words, a [StatusNote]) is read as one line: on a container that does not merge, the words changed on a child
 * that is not the live region and TalkBack could stay silent.
 */
fun Modifier.spokenWhenShown(): Modifier = semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
