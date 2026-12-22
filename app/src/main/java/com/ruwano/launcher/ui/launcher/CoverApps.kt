package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.data.screen.ClearView
import com.ruwano.launcher.data.screen.CoverHost
import com.ruwano.launcher.data.screen.CoverScrollService
import com.ruwano.launcher.data.screen.CoverSettingsStore
import com.ruwano.launcher.data.screen.CoverSuggestions
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.PageHeader
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.pageBody
import com.ruwano.launcher.ui.ruwanoCheckboxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How many chosen apps are named under "Apps to cover" before "and N more". */
private const val NAMED = 4

/**
 * "Apps to cover", right under the cover's switch: the apps the cover works in and a button to change them. The
 * person chooses them before the cover first starts ([CoverAppsDialog]). Ruwano knows which app is in front from
 * Usage access; without it the cover works in every app, and this says so.
 */
@Composable
internal fun CoverAppsBlock(s: CoverSettings, running: Boolean, onChoose: () -> Unit, onSystemScreen: () -> Unit) {
    val context = LocalContext.current
    val apps by AppCatalog.apps.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    // Back from Android's Usage access screen: read it again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val usage = remember(refresh) { StrongLayer.hasUsageAccess(context) }
    var disclose by rememberSaveable { mutableStateOf(false) }
    val labels = remember(apps, s.apps) {
        apps.filter { it.packageName in s.apps }.map { it.label }.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
    val inset = com.ruwano.launcher.ui.LocalRowInset.current
    Column(Modifier.fillMaxWidth().padding(start = inset, end = inset, bottom = 4.dp)) {
        val named = labels.take(NAMED).joinToString(stringResource(R.string.cover_apps_separator))
        // C-11: one row, "Apps to cover · 1 app (Phone) ›", that opens the list.
        val summary = when {
            // Off, turning it on asks for the apps first; on with none (all removed), it covers every app.
            s.apps.isEmpty() && !running -> stringResource(R.string.cover_apps_none_yet)
            s.apps.isEmpty() -> stringResource(R.string.cover_apps_none)
            labels.size > NAMED -> androidx.compose.ui.res.pluralStringResource(
                R.plurals.cover_apps_more, labels.size - NAMED, named, labels.size - NAMED,
            )
            else -> androidx.compose.ui.res.pluralStringResource(R.plurals.cover_apps_summary, labels.size, labels.size, named)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onChoose)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.cover_apps_title), style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
                Text(
                    summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (s.apps.isEmpty() && running) RuwanoAmber else RuwanoMuted,
                )
            }
            com.ruwano.launcher.ui.RowChevron()
        }
        if (s.apps.isNotEmpty() && !usage) {
            Text(
                stringResource(R.string.cover_front_unknown),
                style = MaterialTheme.typography.bodyMedium, color = RuwanoAmber, modifier = Modifier.padding(top = 8.dp),
            )
            com.ruwano.launcher.ui.TextAction(stringResource(R.string.cover_front_allow)) { disclose = true }
        }
    }
    if (disclose) {
        // Android's Usage access screen is reached only through this notice (the same one as on Protection).
        DisclosureDialog(
            title = stringResource(R.string.usage_disclosure_title),
            body = stringResource(R.string.usage_disclosure_body),
            continueLabel = stringResource(R.string.usage_disclosure_continue),
            onContinue = {
                disclose = false
                // In child mode the Settings guard closes this Android screen; the guardian, behind the PIN here,
                // gets a short window to use it.
                GuardState.pass.grant(GuardPass.Kind.UsageAccess, GuardPass.USAGE_MS)
                onSystemScreen()
                if (!SystemScreens.open(context, SystemScreens.usageAccess(context))) {
                    android.widget.Toast.makeText(context, R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { disclose = false },
        )
    }
}

/**
 * Turns on the cover helper ([com.ruwano.launcher.data.screen.CoverScrollService]) and says what it does on this Android
 * version: it follows a scroll exactly, from Android 12 it draws covers that hide fully, and from Android 14 it looks
 * under them. Someone who turned it on before it could look agrees to that here first. Android's Accessibility screen is
 * closed in child mode; the guardian, behind the PIN here, gets a short window to use it, like the usage-access screen.
 */
@Composable
internal fun CoverScrollRow(onSystemScreen: () -> Unit = {}) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val on = remember(refresh) { CoverScrollService.enabled(context) }
    val agreed by CoverSettingsStore.clearAgreed.collectAsStateWithLifecycle()
    val guard by GuardState.connected.collectAsStateWithLifecycle()
    val looksUnder = ClearView.supported
    if (on && (agreed || !looksUnder)) {
        HelperNote(R.string.cover_scroll_on, top = 12.dp)
        return
    }
    // Play's Accessibility policy: a prominent disclosure and a clear yes before Android's screen, not only the hint.
    var disclose by rememberSaveable { mutableStateOf(false) }
    MenuRow(stringResource(if (on) R.string.cover_scroll_agree else R.string.cover_scroll_turn_on)) { disclose = true }
    if (disclose) {
        DisclosureDialog(
            title = stringResource(R.string.scroll_disclosure_title),
            body = stringResource(if (looksUnder) R.string.scroll_disclosure_body_clear else R.string.scroll_disclosure_body),
            continueLabel = stringResource(R.string.scroll_disclosure_continue),
            onContinue = {
                disclose = false
                if (looksUnder) CoverSettingsStore.agreeClear(context)
                if (!on) {
                    GuardState.pass.grant(GuardPass.Kind.Accessibility, GuardPass.ACCESSIBILITY_MS)
                    onSystemScreen()
                    if (!SystemScreens.open(context, SystemScreens.accessibility())) {
                        android.widget.Toast.makeText(context, R.string.screen_not_available, android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { disclose = false },
        )
    }
    val hint = when {
        on -> R.string.cover_scroll_agree_hint
        looksUnder -> R.string.cover_scroll_hint_clear
        CoverHost.needsService -> R.string.cover_scroll_hint_solid
        else -> R.string.cover_scroll_hint
    }
    HelperNote(hint)
    // The Settings guard draws full covers too; with neither, a face shows through and nothing said so.
    if (!on && !guard && CoverHost.needsService) HelperNote(R.string.cover_scroll_faint, color = RuwanoAmber)
}

@Composable
private fun HelperNote(text: Int, color: androidx.compose.ui.graphics.Color = RuwanoMuted, top: androidx.compose.ui.unit.Dp = 0.dp) {
    val inset = com.ruwano.launcher.ui.LocalRowInset.current
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier.padding(start = inset, end = inset, top = top, bottom = 8.dp),
    )
}

/**
 * "Remind me when the cover is off", in the cover options. The reminder needs the Settings guard or the App
 * watcher, which see apps open while the cover is off, and on Android 13 and later the notification permission.
 */
@Composable
internal fun CoverRemindRow(s: CoverSettings, change: ((CoverSettings) -> CoverSettings) -> Unit) {
    val context = LocalContext.current
    val guard by GuardState.connected.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val watcher = remember(refresh) { StrongLayer.watcherRunning(context) }
    val askNotifications = com.ruwano.launcher.ui.rememberNotificationAsk()
    SwitchRow(
        label = stringResource(R.string.cover_remind),
        checked = s.remind,
        onCheckedChange = { on ->
            change { it.copy(remind = on) }
            if (on) askNotifications()
        },
        modifier = Modifier.padding(top = 12.dp),
        hint = stringResource(R.string.cover_remind_hint),
    ) {
        if (s.remind && !guard && !watcher) {
            Text(stringResource(R.string.cover_remind_needs), style = MaterialTheme.typography.bodyMedium, color = RuwanoAmber)
        }
    }
}

/**
 * The apps the cover works in, on a page of its own. Before the cover first starts ([starting]) it asks where the
 * cover should work and goes on only with one app or more; [onClose] gets true then, false when the person went
 * back. Otherwise it changes the choice and [onClose] gets true. The chosen apps come first (in the order they
 * had when the page opened, so a row does not jump away when it is ticked), then the suggested ones
 * ([CoverSuggestions]) with a button that adds them all, then the others A to Z; a search shows one list.
 */
@Composable
internal fun CoverAppsDialog(starting: Boolean, onClose: (Boolean) -> Unit) {
    val context = LocalContext.current
    val s by remember(context) { CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    val all by AppCatalog.apps.collectAsStateWithLifecycle()
    val catalogLoading by AppCatalog.loading.collectAsStateWithLifecycle()
    val apps = remember(all) { AppListModel.sorted(all.filter { it.packageName != context.packageName }) }
    // Null until read: the list shows once, in its final order. Shown first and then reordered, it kept the row on
    // top in place (a list keeps its first row), and the suggestions ended up above the screen (emulator).
    val suggested by produceState<Set<String>?>(null, apps) { value = withContext(Dispatchers.IO) { CoverSuggestions.of(context, apps) } }
    val firstChosen = remember { s.apps }
    // Saveable: the search survives a rotation.
    var query by rememberSaveable { mutableStateOf("") }
    val askNotifications = com.ruwano.launcher.ui.rememberNotificationAsk()
    // The last app, unticked: it shows off and the count says to choose one, but it stays saved until another app is
    // ticked, because an empty list would mean every app (owner's UX review: refusing the tap felt broken).
    var held by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = remember(s.apps, held) { held?.let { s.apps - it } ?: s.apps }
    val count = remember(apps, chosen) { apps.count { it.packageName in chosen } }
    val canFinish = count > 0
    fun close(done: Boolean) {
        // Left with nothing ticked: the held app is still the one the cover uses; say so.
        if (held != null) android.widget.Toast.makeText(context, context.getString(R.string.cover_apps_keep_one), android.widget.Toast.LENGTH_LONG).show()
        // The reminder is a notification: Android 13 and later ask before Ruwano may show one. Not while the
        // cover is starting: Android's screen-sharing question comes next.
        if (done && !starting && s.remind) askNotifications()
        onClose(done)
    }
    // C-02: taking an app off the list covers less, so it waits in Delay lock like the other cover choices.
    val waitNote = stringResource(R.string.cover_apps_remove_waits)
    fun toggle(pkg: String, on: Boolean) {
        // An empty list means every app, so the last app is not taken off the saved list: it is held (shown off)
        // until another app is ticked, which then replaces it.
        val upcoming = CoverSettingsStore.upcoming(context).apps
        if (!on && upcoming == setOf(pkg)) {
            held = pkg
            return
        }
        if (on && pkg == held) {
            held = null
            return
        }
        val at = CoverSettingsStore.request(context) { it.copy(apps = if (on) it.apps + pkg else it.apps - pkg) }
        held?.let { h ->
            if (on) CoverSettingsStore.request(context) { it.copy(apps = it.apps - h) }
            held = null
        }
        if (at != null && !on) android.widget.Toast.makeText(context, waitNote, android.widget.Toast.LENGTH_LONG).show()
    }

    Dialog(onDismissRequest = { close(!starting) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Read inside the dialog: it is a window of its own, with its own focus.
        val searchFocus = androidx.compose.ui.platform.LocalFocusManager.current
        Column(
            Modifier.fillMaxSize().background(RuwanoBlack).safeDrawingPadding().pageBody(top = false),
        ) {
            PageHeader(stringResource(if (starting) R.string.cover_apps_start_title else R.string.cover_apps_title)) { close(!starting) }
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                singleLine = true,
                textStyle = androidx.compose.material3.LocalTextStyle.current.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                // A name typed to find an app, not a word to correct. The keyboard's search key puts the keyboard away, so the
                // list under it can be read, the whole screen free.
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    autoCorrectEnabled = false,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { searchFocus.clearFocus() }),
                shape = MaterialTheme.shapes.small,
                colors = com.ruwano.launcher.ui.ruwanoFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (canFinish) stringResource(R.string.cover_apps_count, count) else stringResource(R.string.cover_apps_need_one),
                    style = MaterialTheme.typography.bodyMedium, color = if (canFinish) RuwanoWhite else RuwanoAmber, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { close(true) }, enabled = canFinish, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(
                        stringResource(if (starting) R.string.cover_apps_continue else R.string.cover_apps_done),
                        color = if (canFinish) RuwanoAccent else RuwanoMuted,
                    )
                }
            }
            val ready = suggested
            if (ready == null) {
                // The suggestions are read from Android first: the same loading line as the app lists says so, instead
                // of an empty space under the search.
                Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = RuwanoAccent,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.loading_apps), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
                }
                return@Column
            }
            // Worked out once per change, not each time a tick or a letter runs the list's content again.
            val found = remember(apps, query) { if (query.isBlank()) emptyList() else AppListModel.search(apps, query) }
            val mine = remember(apps, firstChosen) { apps.filter { it.packageName in firstChosen } }
            val ideas = remember(apps, firstChosen, ready) { apps.filter { it.packageName !in firstChosen && it.packageName in ready } }
            val rest = remember(apps, firstChosen, ready) { apps.filter { it.packageName !in firstChosen && it.packageName !in ready } }
            LazyColumn(Modifier.weight(1f)) {
                // The explanation scrolls with the list: fixed above it, at large text it left room for two rows
                // (phone test at 200%).
                if (query.isBlank()) {
                    item(contentType = "hint") {
                        Text(
                            stringResource(R.string.cover_apps_hint),
                            style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
                if (query.isNotBlank()) {
                    rows(found, chosen, ::toggle)
                    // A search that finds nothing says so, as the app list does, instead of an empty page.
                    if (found.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Text(
                                stringResource(R.string.no_apps_found),
                                style = MaterialTheme.typography.bodyLarge,
                                color = RuwanoLightGray,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }
                } else {
                    if (mine.isNotEmpty()) {
                        group("chosen") { GroupLabel(stringResource(R.string.cover_apps_chosen_group)) }
                        rows(mine, chosen, ::toggle)
                    }
                    if (ideas.isNotEmpty()) {
                        group("suggested") {
                            GroupLabel(stringResource(R.string.cover_apps_suggested)) {
                                if (ideas.any { it.packageName !in chosen }) {
                                    TextButton(
                                        // request: a waiting looser choice gets these apps too, so its end does not drop them.
                                        onClick = {
                                            val add = ideas.map { a -> a.packageName }.toSet()
                                            val drop = setOfNotNull(held) - add
                                            CoverSettingsStore.request(context) { it.copy(apps = it.apps + add - drop) }
                                            held = null
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text(stringResource(R.string.cover_apps_add_suggested), color = RuwanoAccent) }
                                }
                            }
                        }
                        rows(ideas, chosen, ::toggle)
                    }
                    if (rest.isNotEmpty()) {
                        if (mine.isNotEmpty() || ideas.isNotEmpty()) group("others") { GroupLabel(stringResource(R.string.cover_apps_others)) }
                        rows(rest, chosen, ::toggle)
                    }
                    // No apps read yet, or none at all: said, as the app lists do, instead of a hint over an empty page.
                    if (apps.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Text(
                                stringResource(if (catalogLoading) R.string.loading_apps else R.string.no_apps_found),
                                style = MaterialTheme.typography.bodyLarge,
                                color = RuwanoLightGray,
                                modifier = Modifier.padding(vertical = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.group(key: String, content: @Composable () -> Unit) =
    item(key = "group:$key", contentType = "group") { content() }

private fun LazyListScope.rows(apps: List<AppInfo>, chosen: Set<String>, toggle: (String, Boolean) -> Unit) =
    items(apps, key = { it.packageName }, contentType = { "app" }) { app -> AppRow(app, app.packageName in chosen) { toggle(app.packageName, it) } }

@Composable
internal fun GroupLabel(text: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp).heightIn(min = 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = RuwanoMuted, modifier = Modifier.weight(1f).semantics { heading() })
        action()
    }
}

@Composable
internal fun AppRow(app: AppInfo, checked: Boolean, enabled: Boolean = true, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = ruwanoCheckboxColors(),
        )
        Spacer(Modifier.width(12.dp))
        AppIcon(app.packageName, app.label)
        Text(app.label, style = MaterialTheme.typography.titleMedium, color = if (enabled) RuwanoWhite else RuwanoMuted, modifier = Modifier.weight(1f))
    }
}
