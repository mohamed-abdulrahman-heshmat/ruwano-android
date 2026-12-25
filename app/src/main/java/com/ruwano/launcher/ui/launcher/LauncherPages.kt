package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ruwano.launcher.ui.LocalRowInset
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoTextPrimary
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.pageBody

/**
 * Shared frame for the secondary pages. The back arrow stays put; the large title scrolls away with the body. Before, the title stayed fixed and the
 * rows were cut off under it with nothing to mark the edge (phone test of the Nocturne build).
 */
@Composable
fun PageFrame(
    title: String,
    onBack: () -> Unit,
    /** False draws the back arrow disabled: the page cannot be left yet. */
    canGoBack: Boolean = true,
    // Pinned under the scrolling body, so the page's main action stays on screen above the keyboard.
    bottomBar: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().pageBody(top = false)) {
        com.ruwano.launcher.ui.PageBackBar(onBack, title, com.ruwano.launcher.ui.titleScrolledAway(scroll), enabled = canGoBack)
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            com.ruwano.launcher.ui.PageTitle(title)
            content()
        }
        if (bottomBar != null) Column(Modifier.fillMaxWidth().padding(top = RuwanoSpace12), content = bottomBar)
    }
}

/** Page frame without inner vertical scroll, suitable for LazyColumn children. */
@Composable
fun PageFrameWithoutScroll(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().pageBody(top = false)) {
        com.ruwano.launcher.ui.PageHeader(title, onBack)
        Column(Modifier.weight(1f), content = content)
    }
}

/**
 * A tappable line: an option in a dialog, or a row of a [com.ruwano.launcher.ui.RuwanoCard], where it pads its sides
 * and ends in a chevron. [trailing] is a short value or line shown under the title (for example "On"): at the far end it
 * sat away from the name it belongs to (owner's phone test, 2026-12-25).
 */
@Composable
fun MenuRow(text: String, onClick: () -> Unit) = MenuRow(text, null, onClick)

@Composable
fun MenuRow(text: String, trailing: String?, onClick: () -> Unit) = MenuRow(text, trailing, danger = false, onClick = onClick)

/**
 * [danger]: the row removes something (uninstall, take an app off the child's phone), in coral like every such step.
 * [chevron]: it opens a step or a page. By default a row that pads its own sides has one; a row in a padded card or a menu asks for it.
 */
@Composable
fun MenuRow(text: String, trailing: String?, danger: Boolean, chevron: Boolean = LocalRowInset.current > 0.dp, onClick: () -> Unit) {
    val inset = LocalRowInset.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            // Read by TalkBack as a button (audit A2).
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = inset, vertical = RuwanoSpace12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(
                text,
                style = MaterialTheme.typography.titleMedium,
                color = if (danger) com.ruwano.launcher.ui.RuwanoStatusDanger else RuwanoTextPrimary,
            )
            if (trailing != null) {
                Text(trailing, style = MaterialTheme.typography.bodySmall, color = RuwanoTextSecondary)
            }
        }
        if (chevron) {
            com.ruwano.launcher.ui.RowChevron()
        }
    }
}

// The status ring and the "Protection status" page were removed (user test 2, P5 and P6). The ring was an
// unexplained shape beside the clock; the page repeated the Protection page and contradicted Settings.
// What needs attention is now a plain sentence on the home page, and each state is shown where it is changed.
