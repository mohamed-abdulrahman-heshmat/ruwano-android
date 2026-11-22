package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.pageBody

/** Shared frame for the secondary pages: back arrow + title, then the scrolling body. */
@Composable
fun PageFrame(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().pageBody()) {
        com.ruwano.launcher.ui.PageHeader(title, onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
    }
}

/** Page frame without inner vertical scroll, suitable for LazyColumn children. */
@Composable
fun PageFrameWithoutScroll(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().pageBody()) {
        com.ruwano.launcher.ui.PageHeader(title, onBack)
        Column(Modifier.weight(1f), content = content)
    }
}

@Composable
fun MenuRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        fontSize = 20.sp,
        // Set here: inside a dialog the inherited style has a 20sp line height, so a wrapped row's lines
        // touched (phone test of 0.6.9, "Guardian options (asks for the PIN)").
        lineHeight = 26.sp,
        color = RuwanoWhite,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp),
    )
}

// The status ring and the "Protection status" page were removed (user test 2, P5 and P6). The ring was an
// unexplained shape beside the clock; the page repeated the Protection page and contradicted Settings.
// What needs attention is now a plain sentence on the home page, and each state is shown where it is changed.

@Composable
internal fun FixButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = 8.dp)) {
        Text(text, color = RuwanoWhite)
    }
}

@Composable
internal fun SectionLabel(text: String, first: Boolean = false) {
    Text(
        text,
        fontSize = 14.sp,
        color = RuwanoMuted,
        modifier = Modifier.padding(top = if (first) 0.dp else 24.dp, bottom = 4.dp).semantics { heading() },
    )
}
