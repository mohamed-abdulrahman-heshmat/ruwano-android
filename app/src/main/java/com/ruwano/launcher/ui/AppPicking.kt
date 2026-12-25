package com.ruwano.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.ui.launcher.ExpandRow

/**
 * The one page to choose apps on: approved apps, the apps the filter works in, links inside apps, the apps to cover
 * (owner, 2026-12-24: each had its own order, count and rows). From the top: the title, the search, how many are chosen
 * with what can be done to all of them, then the list. In the list: what the page is for, the chosen apps, the ones
 * that are always on, suggested or new, then the other apps: all of them where every app counts, else [moreApps].
 * An app keeps its place while the page is open. Each tick is
 * saved at once, so there is no Done: Back leaves.
 *
 * @param actions what can be done to all of them, on a line of their own under [count]: beside it they moved with its length.
 * Each takes `weight(1f, fill = false)`, or large text crushes the second.
 * @param count how many are chosen, in words. Null while that is not known yet.
 * @param warn [count] says that nothing is chosen, and that matters here.
 * @param bottom one main button that stays on the screen, only when the page is a step towards something.
 */
@Composable
internal fun AppPickPage(
    title: String,
    onBack: () -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    count: String?,
    warn: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    list: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().pageBody(top = false)) {
        PageHeader(title, onBack)
        SearchField(query, onQuery)
        Column(Modifier.fillMaxWidth().padding(vertical = RuwanoSpace12)) {
            if (warn) {
                StatusNote(count.orEmpty(), StatusKind.Warning)
            } else {
                Text(count.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextPrimary)
            }
            if (actions != null) {
                Row(
                    // Keeps its height when a search leaves nothing to do: the list does not jump.
                    Modifier.fillMaxWidth().padding(top = RuwanoSpace8).heightIn(min = RuwanoTouchTarget),
                    horizontalArrangement = Arrangement.spacedBy(RuwanoSpace8),
                    content = actions,
                )
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f).dragHidesKeyboard(), content = list)
        if (bottom != null) Column(Modifier.fillMaxWidth().padding(top = RuwanoSpace12), content = bottom)
    }
}

/** An [AppPickPage] opened over the page that asked for it. */
@Composable
internal fun AppPickDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // A page of its own: the card it was opened from does not inset its rows.
        CompositionLocalProvider(LocalRowInset provides 0.dp) {
            Column(Modifier.screenSurface()) { content() }
        }
    }
}

/** What the page is for. First in the list, so it scrolls away: fixed above it, at large text it left room for two rows. */
@Composable
internal fun PickHint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = RuwanoTextSecondary,
    modifier = Modifier.padding(top = RuwanoSpace4, bottom = RuwanoSpace8),
)

/** The name of a group of apps in the list, with what can be done to the whole group. [first]: nothing above it to stand clear of. */
@Composable
internal fun GroupLabel(text: String, first: Boolean = false, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 0.dp else RuwanoSpace16, bottom = RuwanoSpace4).heightIn(min = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(RuwanoSpace16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = RuwanoTextSecondary, modifier = Modifier.weight(1f).semantics { heading() })
        action()
    }
}

internal fun LazyListScope.group(key: String, content: @Composable () -> Unit) =
    item(key = "group:$key", contentType = "group") { content() }

/**
 * The end of a list that offers only the apps a part of protection has something to do in ([com.ruwano.launcher.core.AppFit]):
 * the [count] apps without a sign of it, closed until asked for, and which apps are not in the list at all ([left]).
 *
 * @param alone nothing else is in the list: these apps do not wait behind a tap, and there is nothing to open or close.
 */
internal fun LazyListScope.moreApps(
    count: Int,
    alone: Boolean,
    open: Boolean,
    about: String,
    left: String,
    onOpen: () -> Unit,
    rows: LazyListScope.() -> Unit,
) {
    if (alone) {
        item(key = "more", contentType = "hint") { PickHint(about) }
        rows()
    } else if (count > 0) {
        item(key = "more", contentType = "more") {
            Column(Modifier.padding(top = RuwanoSpace8)) {
                ExpandRow(stringResource(R.string.pick_more_apps, count), open, summary = about, onClick = onOpen)
            }
        }
        if (open) rows()
    }
    leftOut(left)
}

/** Which apps are not in the list: someone who looks for one of them reads why, instead of thinking it is lost. */
internal fun LazyListScope.leftOut(text: String) = item(key = "left", contentType = "left") {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = RuwanoTextSecondary,
        modifier = Modifier.padding(top = RuwanoSpace16, bottom = RuwanoSpace24),
    )
}

/**
 * An app to choose: the whole row ticks it. [notes] go under its name, [actions] after it.
 *
 * @param enabled false for an app that is always on here: ticked, and not changeable.
 */
@Composable
internal fun AppTickRow(
    app: AppInfo,
    checked: Boolean,
    enabled: Boolean = true,
    notes: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    onToggle: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
            .padding(vertical = RuwanoSpace4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Null: the row takes the touch.
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, colors = ruwanoCheckboxColors())
        Spacer(Modifier.width(RuwanoSpace12))
        AppNameLine(app, enabled, notes)
        actions()
    }
}

/** An app's icon and name, with [notes] under the name: the same in every list where something is set for an app. */
@Composable
internal fun RowScope.AppNameLine(app: AppInfo, enabled: Boolean = true, notes: @Composable ColumnScope.() -> Unit = {}) {
    AppIcon(app.packageName, app.label)
    Column(Modifier.weight(1f)) {
        Text(app.label, style = MaterialTheme.typography.titleMedium, color = if (enabled) RuwanoTextPrimary else RuwanoTextSecondary)
        notes()
    }
}

/**
 * Why a list of apps is empty: still being read, could not be read (with Retry), or a search that found nothing. Never a
 * blank space.
 */
@Composable
internal fun EmptyApps(query: String, loading: Boolean, failed: Boolean, onRetry: () -> Unit, onClear: () -> Unit) {
    if (!loading && !failed) {
        NoAppsFound(query, onClear = onClear)
        return
    }
    Column(Modifier.fillMaxWidth().padding(top = RuwanoSpace32), horizontalAlignment = Alignment.CenterHorizontally) {
        if (loading) {
            BusyRing()
            Spacer(Modifier.height(RuwanoSpace12))
            Text(stringResource(R.string.loading_apps), style = MaterialTheme.typography.bodyLarge, color = RuwanoTextSecondary)
        } else {
            StatusNote(
                stringResource(R.string.apps_load_failed),
                StatusKind.Problem,
                Modifier.spokenWhenShown(),
                style = MaterialTheme.typography.bodyLarge,
                centered = true,
            )
            Spacer(Modifier.height(RuwanoSpace16))
            PrimaryButton(stringResource(R.string.retry), onRetry)
        }
    }
}
