package com.ruwano.launcher.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/**
 * TalkBack reads this line out when it appears or changes, without the person moving to it: an error after a
 * tap (wrong PIN, a site name Ruwano cannot use, a save that failed). Before, nothing was said and the button
 * seemed to do nothing (council review of 0.6.11).
 */
fun Modifier.spokenWhenShown(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }
