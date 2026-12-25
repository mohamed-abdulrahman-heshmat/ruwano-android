package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppFit
import com.ruwano.launcher.core.AppFit.Fit
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.core.CoverSettings
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppKinds
import com.ruwano.launcher.data.GuardState
import com.ruwano.launcher.data.StrongLayer
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.data.screen.ClearView
import com.ruwano.launcher.data.screen.CoverHost
import com.ruwano.launcher.data.screen.CoverScrollService
import com.ruwano.launcher.data.screen.CoverSettingsStore
import com.ruwano.launcher.ui.AppPickDialog
import com.ruwano.launcher.ui.AppPickPage
import com.ruwano.launcher.ui.AppTickRow
import com.ruwano.launcher.ui.EmptyApps
import com.ruwano.launcher.ui.GroupLabel
import com.ruwano.launcher.ui.PickHint
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace8
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.StatusKind
import com.ruwano.launcher.ui.SwitchRow
import com.ruwano.launcher.ui.group
import com.ruwano.launcher.ui.leftOut
import com.ruwano.launcher.ui.moreApps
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
    val askUsage = rememberUsageAccessAsk(onSystemScreen)
    val labels = remember(apps, s.apps) {
        apps.filter { it.packageName in s.apps }.map { it.label }.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
    val inset = com.ruwano.launcher.ui.LocalRowInset.current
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
    com.ruwano.launcher.ui.protection.PageRow(
        stringResource(R.string.cover_apps_title),
        summary,
        ok = false,
        state = s.apps.isEmpty() && running,
        onOpen = onChoose,
    )
    Column(Modifier.fillMaxWidth().padding(start = inset, end = inset)) {
        if (s.apps.isNotEmpty() && !usage) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.cover_front_unknown), StatusKind.Warning, Modifier.padding(top = RuwanoSpace8))
            com.ruwano.launcher.ui.ArrowAction(stringResource(R.string.cover_front_allow), askUsage, Modifier.padding(top = RuwanoSpace12))
        }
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
    if (!on && !guard && CoverHost.needsService) {
        val inset = com.ruwano.launcher.ui.LocalRowInset.current
        com.ruwano.launcher.ui.StatusNote(
            stringResource(R.string.cover_scroll_faint),
            StatusKind.Warning,
            Modifier.padding(start = inset, end = inset, bottom = RuwanoSpace8),
        )
    }
}

@Composable
private fun HelperNote(text: Int, top: androidx.compose.ui.unit.Dp = 0.dp) {
    val inset = com.ruwano.launcher.ui.LocalRowInset.current
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = RuwanoTextSecondary,
        modifier = Modifier.padding(start = inset, end = inset, top = top, bottom = RuwanoSpace8),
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
    val prefs by com.ruwano.launcher.data.AppPrefsStore.prefs.collectAsStateWithLifecycle()
    SwitchRow(
        label = stringResource(R.string.cover_remind),
        checked = s.remind,
        onCheckedChange = { on ->
            change { it.copy(remind = on) }
            if (on) askNotifications()
        },
        hint = stringResource(R.string.cover_remind_hint),
    ) {
        if (s.remind && !guard && !watcher) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.cover_remind_needs), StatusKind.Warning)
        }
        // The notice is one of Ruwano's reminders; the button over the app is not.
        if (s.remind && !prefs.ownNotices) {
            com.ruwano.launcher.ui.StatusNote(stringResource(R.string.cover_remind_button_only), StatusKind.Neutral)
        }
    }
}

/**
 * The apps the cover works in, on a page of its own. Before the cover first starts ([starting]) it asks where the
 * cover should work and goes on only with one app or more; [onClose] gets true then, false when the person went
 * back. Otherwise it changes the choice and [onClose] gets true. The chosen apps come first (in the order they
 * had when the page opened, so a row does not jump away when it is ticked), then the suggested ones
 * with a button that adds them all, then "More apps" ([AppFit.cover]); a search shows one list.
 */
@Composable
internal fun CoverAppsDialog(starting: Boolean, onClose: (Boolean) -> Unit) {
    val context = LocalContext.current
    val s by remember(context) { CoverSettingsStore.loaded(context) }.collectAsStateWithLifecycle()
    val all by AppCatalog.apps.collectAsStateWithLifecycle()
    val catalogLoading by AppCatalog.loading.collectAsStateWithLifecycle()
    val catalogFailure by AppCatalog.loadError.collectAsStateWithLifecycle()
    val apps = remember(all) { AppListModel.sorted(all.filter { it.packageName != context.packageName }) }
    // Null until read: the list shows once, in its final order. Shown first and then reordered, it kept the row on
    // top in place (a list keeps its first row), and the suggestions ended up above the screen (emulator).
    val fits by produceState<Map<String, Fit>?>(null, apps) {
        if (apps.isNotEmpty()) value = withContext(Dispatchers.IO) { AppKinds.read(context, apps).mapValues { AppFit.cover(it.value) } }
    }
    val firstChosen = remember { s.apps }
    // Saveable: the search survives a rotation.
    var query by rememberSaveable { mutableStateOf("") }
    val askNotifications = com.ruwano.launcher.ui.rememberNotificationAsk()
    // The last app, unticked: it shows off and the count says to choose one, but it stays saved until another app is
    // ticked, because an empty list would mean every app (owner's UX review: refusing the tap felt broken).
    var held by rememberSaveable { mutableStateOf<String?>(null) }
    val chosen = remember(s.apps, held) { held?.let { s.apps - it } ?: s.apps }
    val count = remember(apps, chosen) { apps.count { it.packageName in chosen } }
    fun close(done: Boolean) {
        // Left with nothing ticked: the held app is still the one the cover uses; say so.
        if (held != null) android.widget.Toast.makeText(context, context.getString(R.string.cover_apps_keep_one), android.widget.Toast.LENGTH_LONG).show()
        // The reminder is a notification: Android 13 and later ask before Ruwano may show one. Not while the
        // cover is starting: Android's screen-sharing question comes next.
        if (done && !starting && s.remind) askNotifications()
        onClose(done)
    }
    fun toggle(pkg: String, on: Boolean) {
        // An empty list means every app, so the last app is not taken off the saved list: it is held (shown off)
        // until another app is ticked, which then replaces it.
        if (!on && s.apps == setOf(pkg)) {
            held = pkg
            return
        }
        if (on && pkg == held) {
            held = null
            return
        }
        CoverSettingsStore.update(context) { it.copy(apps = if (on) it.apps + pkg else it.apps - pkg) }
        held?.let { h ->
            if (on) CoverSettingsStore.update(context) { it.copy(apps = it.apps - h) }
            held = null
        }
    }

    fun addAll(ideas: List<AppInfo>) {
        val add = ideas.map { it.packageName }.toSet()
        val drop = setOfNotNull(held) - add
        CoverSettingsStore.update(context) { it.copy(apps = it.apps + add - drop) }
        held = null
    }

    val ready = fits
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    // Not where it has nothing to do (Settings, the calculator). An app chosen before stays, so it can be taken out.
    val offered = remember(apps, firstChosen, ready) { apps.filter { it.packageName in firstChosen || ready?.get(it.packageName) != Fit.No } }
    // Worked out once per change, not each time a tick or a letter runs the list's content again.
    val found = remember(offered, query) { if (query.isBlank()) emptyList() else AppListModel.search(offered, query) }
    val mine = remember(apps, firstChosen) { apps.filter { it.packageName in firstChosen } }
    val ideas = remember(offered, ready) { offered.filter { it.packageName !in firstChosen && ready?.get(it.packageName) == Fit.Suggested } }
    val rest = remember(offered, ready) { offered.filter { it.packageName !in firstChosen && ready?.get(it.packageName) != Fit.Suggested } }
    val loading = if (apps.isEmpty()) catalogLoading else ready == null
    AppPickDialog({ close(!starting) }) {
        AppPickPage(
            title = stringResource(if (starting) R.string.cover_apps_start_title else R.string.cover_apps_title),
            onBack = { close(!starting) },
            query = query,
            onQuery = { query = it },
            count = when {
                loading || apps.isEmpty() -> null
                count == 0 -> stringResource(R.string.cover_apps_need_one)
                else -> stringResource(R.string.cover_apps_count, count)
            },
            warn = count == 0,
            // On the way to turning the cover on, the page is a step with a next one.
            bottom = if (!starting) {
                null
            } else {
                { PrimaryButton(stringResource(R.string.cover_apps_continue), { close(true) }, enabled = count > 0) }
            },
        ) {
            val shown = if (query.isBlank()) offered else found
            val left = context.getString(R.string.cover_apps_left)
            when {
                loading || shown.isEmpty() -> {
                    item(key = "empty", contentType = "empty") {
                        val failed = apps.isEmpty() && catalogFailure != null
                        EmptyApps(query, loading, failed, onRetry = { AppCatalog.refresh(context) }) { query = "" }
                    }
                    if (!loading && apps.isNotEmpty()) leftOut(left)
                }
                query.isNotBlank() -> rows(found, chosen, ::toggle)
                else -> {
                    item(key = "hint", contentType = "hint") { PickHint(stringResource(R.string.cover_apps_hint)) }
                    if (mine.isNotEmpty()) group("chosen") { GroupLabel(stringResource(R.string.cover_apps_chosen_group)) }
                    rows(mine, chosen, ::toggle)
                    if (ideas.isNotEmpty()) {
                        group("suggested") {
                            GroupLabel(stringResource(R.string.cover_apps_suggested)) {
                                if (ideas.any { it.packageName !in chosen }) {
                                    com.ruwano.launcher.ui.SmallButton(stringResource(R.string.cover_apps_add_suggested), { addAll(ideas) })
                                }
                            }
                        }
                    }
                    rows(ideas, chosen, ::toggle)
                    val about = context.getString(R.string.cover_apps_more_about)
                    moreApps(rest.size, alone = rest.size == offered.size, moreOpen, about, left, { moreOpen = !moreOpen }) {
                        rows(rest, chosen, ::toggle)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.rows(apps: List<AppInfo>, chosen: Set<String>, toggle: (String, Boolean) -> Unit) =
    items(apps, key = { it.packageName }, contentType = { "app" }) { app ->
        AppTickRow(app, app.packageName in chosen) { toggle(app.packageName, it) }
    }
