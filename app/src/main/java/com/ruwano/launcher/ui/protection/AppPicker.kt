package com.ruwano.launcher.ui.protection

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppFit
import com.ruwano.launcher.core.AppFit.Fit
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.core.AppTraits
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppKinds
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.FilterScope
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.RuwanoVpnService
import com.ruwano.launcher.ui.AppPickDialog
import com.ruwano.launcher.ui.AppPickPage
import com.ruwano.launcher.ui.AppTickRow
import com.ruwano.launcher.ui.EmptyApps
import com.ruwano.launcher.ui.GroupLabel
import com.ruwano.launcher.ui.PickHint
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.group
import com.ruwano.launcher.ui.launcher.DisclosureDialog
import com.ruwano.launcher.ui.launcher.ExpandRow
import com.ruwano.launcher.ui.leftOut
import com.ruwano.launcher.ui.moreApps
import com.ruwano.launcher.ui.quantityString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the filter's page needs from Android: the browsers, always filtered, and the apps suggested until one chooses. */
private class FilterFacts(val browsers: Set<String>?, val suggested: Set<String>)

/** What each app on the phone is, for the page that is open. Null until it is read. */
@Composable
private fun rememberKinds(): Map<String, AppTraits>? {
    val context = LocalContext.current
    val apps by AppCatalog.apps.collectAsStateWithLifecycle()
    val kinds by produceState<Map<String, AppTraits>?>(null, apps) {
        if (apps.isNotEmpty()) value = withContext(Dispatchers.IO) { AppKinds.read(context, apps) }
    }
    return kinds
}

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
    PageRow(
        title = stringResource(R.string.filter_apps_title),
        summary = when {
            ready == null || apps.isEmpty() -> stringResource(R.string.loading_apps)
            // Android did not name the browsers: the filter then works in every app (see FilterApps).
            ready.browsers == null -> stringResource(R.string.filter_apps_all)
            // On, and it filters nothing: said as it is.
            count == 0 -> stringResource(R.string.filter_apps_none)
            else -> quantityString(R.plurals.filter_apps_summary, count.toLong())
        },
        ok = false,
        state = ready?.browsers != null && apps.isNotEmpty() && count == 0,
    ) { open = true }
    if (open) {
        val kinds = rememberKinds()
        AppPicker(
            title = stringResource(R.string.filter_apps_title),
            hint = stringResource(R.string.filter_apps_hint),
            none = stringResource(R.string.filter_apps_none),
            noneMatters = true,
            kinds = if (ready != null) kinds else null,
            fit = AppFit::filter,
            moreAbout = stringResource(R.string.filter_apps_more_about),
            left = stringResource(R.string.filter_apps_left),
            chosen = chosen,
            fixed = fixed,
            fixedLabel = stringResource(R.string.filter_apps_always),
            onToggle = { pkg, on ->
                AppPrefsStore.update { it.setFilterApp(pkg, on, ready?.suggested.orEmpty()) }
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
    PageRow(
        title = stringResource(R.string.links_closed_title),
        summary = when {
            count == 0 -> stringResource(R.string.links_closed_none)
            // Never shown as closed without the service that closes them.
            needsGuard -> stringResource(R.string.links_closed_needs_guard)
            else -> quantityString(R.plurals.links_closed_summary, count.toLong())
        },
        ok = false,
        state = needsGuard,
    ) { open = true }
    // The app whose links are closed first, until the notice is agreed to.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val save = { pkg: String, on: Boolean ->
        AppPrefsStore.update { it.setLinksClosed(pkg, on) }
        RuwanoVpnService.appsChanged()
    }
    if (open) {
        val kinds = rememberKinds()
        AppPicker(
            title = stringResource(R.string.links_closed_title),
            hint = stringResource(R.string.links_closed_hint),
            none = stringResource(R.string.links_closed_none),
            fault = if (needsGuard) stringResource(R.string.links_closed_needs_guard) else null,
            kinds = kinds,
            fit = AppFit::links,
            moreAbout = stringResource(R.string.links_closed_more_about),
            left = stringResource(R.string.links_closed_left),
            more = stringResource(R.string.links_closed_more),
            chosen = chosen,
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

/**
 * The apps to tick for one part of protection, on the app's one choosing page ([AppPickPage]). Nothing is offered until
 * [kinds] is there: the apps chosen are not known before that.
 *
 * @param fault why the choice does nothing now, said beside the count.
 * @param more the finer points, closed under [hint] until asked for: open, they pushed the apps off the screen.
 * @param none said instead of "0 chosen".
 * @param noneMatters nothing chosen leaves this part with nothing to do.
 * @param fixed shown ticked, under [fixedLabel], and not changeable.
 * @param fit which apps are offered, and which only under "More apps". An app already chosen always is, so it can be taken out.
 * @param moreAbout why the apps under "More apps" are there.
 * @param left which apps are not offered.
 */
@Composable
private fun AppPicker(
    title: String,
    hint: String,
    none: String,
    kinds: Map<String, AppTraits>?,
    fit: (AppTraits) -> Fit,
    moreAbout: String,
    left: String,
    chosen: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onClose: () -> Unit,
    noneMatters: Boolean = false,
    fault: String? = null,
    fixed: Set<String> = emptySet(),
    fixedLabel: String = "",
    more: String? = null,
) {
    val context = LocalContext.current
    val all by AppCatalog.apps.collectAsStateWithLifecycle()
    val reading by AppCatalog.loading.collectAsStateWithLifecycle()
    val failure by AppCatalog.loadError.collectAsStateWithLifecycle()
    val ready = kinds != null
    val firstChosen = remember(ready) { chosen }
    // An app installed while the page is open is in [all] before it is in [kinds]: offered once it is known what it is.
    val fits = remember(kinds) { kinds.orEmpty().mapValues { fit(it.value) } }
    val apps = remember(all, fits) {
        AppListModel.sorted(
            all.filter { app ->
                val pkg = app.packageName
                pkg != context.packageName && pkg in fits && (fits[pkg] != Fit.No || pkg in firstChosen || pkg in fixed)
            },
        )
    }
    var query by rememberSaveable { mutableStateOf("") }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    val found = remember(apps, query) { if (query.isBlank()) emptyList() else AppListModel.search(apps, query) }
    val always = remember(apps, fixed) { apps.filter { it.packageName in fixed } }
    val mine = remember(apps, fixed, firstChosen) { apps.filter { it.packageName !in fixed && it.packageName in firstChosen } }
    val rest = remember(apps, fixed, firstChosen) { apps.filter { it.packageName !in fixed && it.packageName !in firstChosen } }
    val ideas = remember(rest, fits) { rest.filter { fits[it.packageName] == Fit.Suggested } }
    val others = remember(rest, fits) { rest.filter { fits[it.packageName] != Fit.Suggested } }
    val count = remember(apps, chosen) { apps.count { it.packageName in chosen } }
    AppPickDialog(onClose) {
        AppPickPage(
            title = title,
            onBack = onClose,
            query = query,
            onQuery = { query = it },
            count = when {
                apps.isEmpty() -> null
                count == 0 -> none
                else -> listOfNotNull(stringResource(R.string.cover_apps_count, count), fault).joinToString(". ")
            },
            warn = if (count == 0) noneMatters else fault != null,
        ) {
            if (query.isBlank()) {
                item(key = "hint", contentType = "hint") {
                    Column {
                        PickHint(hint)
                        if (more != null) {
                            ExpandRow(stringResource(R.string.pick_more), aboutOpen) { aboutOpen = !aboutOpen }
                            if (aboutOpen) PickHint(more)
                        }
                    }
                }
                if (mine.isNotEmpty()) group("chosen") { GroupLabel(stringResource(R.string.cover_apps_chosen_group)) }
                pickRows(mine, chosen, onToggle)
                if (always.isNotEmpty()) group("always") { GroupLabel(fixedLabel) }
                pickRows(always, chosen, onToggle, fixed)
                if (ideas.isNotEmpty()) group("suggested") { GroupLabel(stringResource(R.string.cover_apps_suggested)) }
                pickRows(ideas, chosen, onToggle)
                if (apps.isNotEmpty()) {
                    moreApps(others.size, alone = others.size == apps.size, moreOpen, moreAbout, left, { moreOpen = !moreOpen }) {
                        pickRows(others, chosen, onToggle)
                    }
                }
            } else {
                // A search has no groups: a row that cannot be changed says why under its name.
                pickRows(found, chosen, onToggle, fixed, why = fixedLabel)
            }
            if (if (query.isBlank()) apps.isEmpty() else found.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    val loading = if (all.isEmpty()) reading else !ready
                    EmptyApps(query, loading, failed = all.isEmpty() && failure != null, onRetry = { AppCatalog.refresh(context) }) { query = "" }
                }
                if (ready && all.isNotEmpty()) leftOut(left)
            }
        }
    }
}

private fun LazyListScope.pickRows(
    apps: List<AppInfo>,
    chosen: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    fixed: Set<String> = emptySet(),
    why: String? = null,
) = items(apps, key = { it.packageName }, contentType = { "app" }) { app ->
    val locked = app.packageName in fixed
    AppTickRow(
        app,
        checked = app.packageName in chosen,
        enabled = !locked,
        notes = { if (locked && why != null) Text(why, style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary) },
    ) { onToggle(app.packageName, it) }
}
