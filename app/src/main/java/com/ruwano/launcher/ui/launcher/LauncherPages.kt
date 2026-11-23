package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.ui.LocalRowInset
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoOutline
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.SectionHeader
import com.ruwano.launcher.ui.TonalButton
import com.ruwano.launcher.ui.pageBody

/**
 * Shared frame for the secondary pages. The back arrow stays put; the large title scrolls away with the body, and
 * a hairline appears under the arrow once anything has scrolled under it. Before, the title stayed fixed and the
 * rows were cut off under it with nothing to mark the edge (phone test of the Nocturne build).
 */
@Composable
fun PageFrame(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().pageBody(top = false)) {
        com.ruwano.launcher.ui.PageBackBar(onBack, scrolled = scroll.value > 0)
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            com.ruwano.launcher.ui.PageTitle(title)
            content()
        }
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
 * and ends in a chevron. [trailing] is a short value shown before the chevron (for example "On").
 */
@Composable
fun MenuRow(text: String, onClick: () -> Unit) = MenuRow(text, null, onClick)

@Composable
fun MenuRow(text: String, trailing: String?, onClick: () -> Unit) {
    val inset = LocalRowInset.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = inset, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
            color = RuwanoWhite,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted, modifier = Modifier.padding(start = 12.dp))
        }
        if (inset > 0.dp) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = RuwanoOutline,
                modifier = Modifier.padding(start = 8.dp).size(22.dp),
            )
        }
    }
}

// The status ring and the "Protection status" page were removed (user test 2, P5 and P6). The ring was an
// unexplained shape beside the clock; the page repeated the Protection page and contradicted Settings.
// What needs attention is now a plain sentence on the home page, and each state is shown where it is changed.

@Composable
internal fun FixButton(text: String, onClick: () -> Unit) {
    TonalButton(text, onClick, Modifier.padding(top = 4.dp, bottom = 8.dp))
}

/** A small label above a group of rows. */
@Composable
internal fun SectionLabel(text: String, first: Boolean = false) {
    SectionHeader(text, first = first)
}
