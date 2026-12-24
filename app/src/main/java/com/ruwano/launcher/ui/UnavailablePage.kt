package com.ruwano.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The page for an app or screen that is not available: closed, paused, used up. The watcher opens it over the app
 * ([com.ruwano.launcher.BlockedActivity]) and the launcher opens it for a tap on a paused app, and the person sees the
 * same page either way: the icon, the title and the reason in the middle, [pinned] choices above one primary button at
 * the bottom. [inScroll] goes under the reason and scrolls with it. The note written on Protection, when there is one,
 * is on every such page (owner's decision, 2026-12-04). The person's own note comes before the reason: their words weigh
 * more than Ruwano's. A guardian's note comes after it, since a child needs the reason first (owner, 2026-12-23).
 */
@Composable
fun UnavailablePage(
    packageName: String?,
    title: String,
    body: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    inScroll: @Composable ColumnScope.() -> Unit = {},
    pinned: @Composable ColumnScope.() -> Unit = {},
    /**
     * Guardian mode: a quiet text link under the primary button that opens the PIN screen. It stays small so it does
     * not pull the person's eye away from the primary button, and it keeps a full 48 dp touch target. It sits in the
     * same place on every such page, so the guardian finds it without searching.
     */
    onGuardian: (() -> Unit)? = null,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(RuwanoBlack)
            .safeDrawingPadding()
            // Held at the reading width and centered, like every other page: in landscape or on a tablet the
            // reason ran in 120-character lines and the button stretched across the whole screen.
            .readingWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Center,
        ) {
            packageName?.let { CoverAppIcon(it) }
            ScreenTitle(title)
            Spacer(Modifier.height(12.dp))
            com.ruwano.launcher.ui.protection.NoteOnPage(byGuardian = false, Modifier.padding(top = 8.dp, bottom = 20.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp), color = RuwanoLightGray)
            com.ruwano.launcher.ui.protection.NoteOnPage(byGuardian = true, Modifier.padding(top = 28.dp))
            inScroll()
        }
        pinned()
        PrimaryButton(primaryLabel, onPrimary)
        if (onGuardian != null) {
            QuietLink(androidx.compose.ui.res.stringResource(com.ruwano.launcher.R.string.paused_ask), onGuardian, Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * A small text link, centred across the page, with a full 48 dp touch target. It is for a way out that the person
 * should be able to find but that should not compete with the page's main action, like the guardian's PIN. It is in
 * the accent like every text action (DESIGN.md, Affordance): a gray line is never the only form of an action.
 */
@Composable
fun QuietLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = enabled) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) RuwanoAccent else RuwanoDarkGray)
    }
}
