package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.FilterScope
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.RuwanoVpnService
import com.ruwano.launcher.ui.PageHeader
import com.ruwano.launcher.ui.RowChevron
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.launcher.AppRow
import com.ruwano.launcher.ui.launcher.DisclosureDialog
import com.ruwano.launcher.ui.launcher.ExpandRow
import com.ruwano.launcher.ui.launcher.GroupLabel
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.quantityString
import com.ruwano.launcher.ui.ruwanoFieldColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the filter's page needs from Android: the browsers, always filtered, and the apps suggested until one chooses. */
private class FilterFacts(val browsers: Set<String>?, val suggested: Set<String>)

/** The browsers on the phone, as [FilterScope.browsers] gives them, once it was asked. */
private class BrowserFacts(val browsers: Set<String>?)

/** "Apps it filters", on the website filter's card: how many, and the page that changes them. */
@Composable
internal fun FilterAppsRow() {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val apps by AppCatalog.apps.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val facts by produceState<FilterFacts?>(null, apps) {
        // An empty list is one that is not loaded yet: nothing is suggested from it, and the first tick would save that.
        if (apps.isEmpty()) return@produceState
        value = withContext(Dispatchers.IO) { FilterFacts(FilterScope.browsers(context), FilterScope.suggested(context, apps)) }
    }
    val ready = facts
    // Chosen on the page of closed links: filtered too, so it is shown on and cannot be taken out here.
    val fixed = ready?.browsers.orEmpty() + prefs.linksClosedIn
    val chosen = (prefs.filterApps ?: ready?.suggested.orEmpty()) + fixed
    val count = remember(apps, chosen) { apps.count { it.packageName in chosen && it.packageName != context.packageName } }
    PickRow(
        title = stringResource(R.string.filter_apps_title),
        summary = when {
            ready == null || apps.isEmpty() -> stringResource(R.string.loading_apps)
            // Android did not name the browsers: the filter then works in every app (see FilterApps).
            ready.browsers == null -> stringResource(R.string.filter_apps_all)
            // On, and it filters nothing: said as it is.
            count == 0 -> stringResource(R.string.filter_apps_none)
            else -> quantityString(R.plurals.filter_apps_summary, count.toLong())
        },
        warn = ready?.browsers != null && apps.isNotEmpty() && count == 0,
    ) { open = true }
    if (open && ready != null) {
        AppPickPage(
            title = stringResource(R.string.filter_apps_title),
            hint = stringResource(R.string.filter_apps_hint),
            chosen = chosen,
            fixed = fixed,
            fixedLabel = stringResource(R.string.filter_apps_always),
            onToggle = { pkg, on ->
                AppPrefsStore.update { it.setFilterApp(pkg, on, ready.suggested) }
                RuwanoVpnService.appsChanged()
            },
            onClose = { open = false },
        )
    }
}

/** "Links inside apps", under "Also close": the apps whose own browser is closed, and the page that changes them. */
@Composable
internal fun LinksClosedRow() {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val apps by AppCatalog.apps.collectAsStateWithLifecycle()
    val guard by GuardState.connected.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val chosen = prefs.linksClosedIn
    val count = remember(apps, chosen) { apps.count { it.packageName in chosen } }
    val needsGuard = count > 0 && !guard
    PickRow(
        title = stringResource(R.string.links_closed_title),
        summary = when {
            count == 0 -> stringResource(R.string.links_closed_none)
            // Never shown as closed without the service that closes them.
            needsGuard -> stringResource(R.string.links_closed_needs_guard)
            else -> quantityString(R.plurals.links_closed_summary, count.toLong())
        },
        warn = needsGuard,
    ) { open = true }
    // The app whose links are closed first, until the notice is agreed to.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val save = { pkg: String, on: Boolean ->
        AppPrefsStore.update { it.setLinksClosed(pkg, on) }
        RuwanoVpnService.appsChanged()
    }
    if (open) {
        // A browser is not offered: closing the links inside it would close the browser.
        val asked by produceState<BrowserFacts?>(null, apps) { value = withContext(Dispatchers.IO) { BrowserFacts(FilterScope.browsers(context)) } }
        val ready = asked ?: return
        AppPickPage(
            title = stringResource(R.string.links_closed_title),
            hint = stringResource(R.string.links_closed_hint),
            more = stringResource(R.string.links_closed_more),
            chosen = chosen,
            hidden = ready.browsers.orEmpty() - chosen,
            onToggle = { pkg, on -> if (on && chosen.isEmpty()) asking = pkg else save(pkg, on) },
            onClose = { open = false },
        )
        // Play's Accessibility policy: a new use of the Settings guard starts with a notice and a clear yes. Someone who
        // turned the guard on before it could do this never saw the guard's own notice with it.
        asking?.let { pkg ->
            DisclosureDialog(
                title = stringResource(R.string.links_closed_disclosure_title),
                body = stringResource(R.string.links_closed_disclosure_body),
                continueLabel = stringResource(R.string.strong_guard_continue),
                onContinue = {
                    asking = null
                    save(pkg, true)
                },
                onDismiss = { asking = null },
            )
        }
    }
}

@Composable
private fun PickRow(title: String, summary: String, warn: Boolean = false, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = if (warn) RuwanoAmber else RuwanoMuted)
        }
        RowChevron()
    }
}

/**
 * A page of its own to tick apps on. The ones ticked when it opened come first and stay there, so a row does not jump
 * away under the finger. Each tick is saved at once.
 *
 * @param more the finer points, closed under [hint] until asked for: open, they pushed the apps off the screen.
 * @param fixed shown ticked, under [fixedLabel], and not changeable.
 * @param hidden not offered at all.
 */
@Composable
private fun AppPickPage(
    title: String,
    hint: String,
    chosen: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onClose: () -> Unit,
    fixed: Set<String> = emptySet(),
    fixedLabel: String = "",
    hidden: Set<String> = emptySet(),
    more: String? = null,
) {
    val context = LocalContext.current
    val all by AppCatalog.apps.collectAsStateWithLifecycle()
    val apps = remember(all, hidden) { AppListModel.sorted(all.filter { it.packageName != context.packageName && it.packageName !in hidden }) }
    val firstChosen = remember { chosen }
    var query by rememberSaveable { mutableStateOf("") }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Read inside the dialog: it is a window of its own, with its own focus.
        val focus = LocalFocusManager.current
        Column(Modifier.fillMaxSize().background(RuwanoBlack).safeDrawingPadding().pageBody(top = false)) {
            PageHeader(title, onClose)
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                shape = MaterialTheme.shapes.small,
                colors = ruwanoFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            val found = remember(apps, query) { if (query.isBlank()) emptyList() else AppListModel.search(apps, query) }
            val always = remember(apps, fixed) { apps.filter { it.packageName in fixed } }
            val mine = remember(apps, fixed) { apps.filter { it.packageName !in fixed && it.packageName in firstChosen } }
            val rest = remember(apps, fixed) { apps.filter { it.packageName !in fixed && it.packageName !in firstChosen } }
            LazyColumn(Modifier.weight(1f)) {
                if (query.isNotBlank()) {
                    pickRows(found, chosen, fixed, onToggle)
                    if (found.isEmpty()) item(key = "empty", contentType = "empty") { EmptyLine() }
                } else {
                    item(key = "hint", contentType = "hint") {
                        Column {
                            HintText(hint)
                            if (more != null) {
                                ExpandRow(stringResource(R.string.pick_more), moreOpen) { moreOpen = !moreOpen }
                                if (moreOpen) HintText(more)
                            }
                        }
                    }
                    if (mine.isNotEmpty()) {
                        item(key = "group:chosen", contentType = "group") { GroupLabel(stringResource(R.string.cover_apps_chosen_group)) }
                        pickRows(mine, chosen, fixed, onToggle)
                    }
                    if (always.isNotEmpty()) {
                        item(key = "group:always", contentType = "group") { GroupLabel(fixedLabel) }
                        pickRows(always, chosen, fixed, onToggle)
                    }
                    if (rest.isNotEmpty()) {
                        // "Other apps" says something only under a first group.
                        if (mine.isNotEmpty() || always.isNotEmpty()) {
                            item(key = "group:others", contentType = "group") { GroupLabel(stringResource(R.string.cover_apps_others)) }
                        }
                        pickRows(rest, chosen, fixed, onToggle)
                    }
                    if (apps.isEmpty()) item(key = "empty", contentType = "empty") { EmptyLine() }
                }
            }
        }
    }
}

@Composable
private fun HintText(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = RuwanoLightGray,
    modifier = Modifier.padding(vertical = 12.dp),
)

@Composable
private fun EmptyLine() = Text(
    stringResource(R.string.no_apps_found),
    style = MaterialTheme.typography.bodyLarge,
    color = RuwanoLightGray,
    modifier = Modifier.padding(vertical = 16.dp),
)

private fun LazyListScope.pickRows(apps: List<AppInfo>, chosen: Set<String>, fixed: Set<String>, onToggle: (String, Boolean) -> Unit) =
    items(apps, key = { it.packageName }, contentType = { "app" }) { app ->
        AppRow(app, checked = app.packageName in chosen, enabled = app.packageName !in fixed) { onToggle(app.packageName, it) }
    }
