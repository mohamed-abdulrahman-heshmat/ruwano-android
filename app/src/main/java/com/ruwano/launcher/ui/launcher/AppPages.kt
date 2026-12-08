package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.ruwanoCheckboxColors

@Composable
fun HiddenAppsPage(apps: List<AppInfo>, prefs: AppPrefs, onShow: (AppInfo) -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val hidden = remember(apps, prefs.hidden) { apps.filter { it.packageName in prefs.hidden } }
    // G-02: "Show" waits in Delay lock (X-01); the row says when, with Cancel.
    val due by com.ruwano.launcher.data.UnhideWaits.due.collectAsStateWithLifecycle()
    // "Shows in ..." counts down while the page is open (read once, it stayed frozen).
    val now by androidx.compose.runtime.produceState(com.ruwano.launcher.data.WaitClock.now(context), due) {
        while (true) {
            value = com.ruwano.launcher.data.WaitClock.now(context)
            kotlinx.coroutines.delay(30_000)
        }
    }
    PageFrame(stringResource(R.string.hidden_title), onBack) {
        if (hidden.isEmpty()) {
            // G-02: an empty page says what the page is for and how an app gets here.
            Text(stringResource(R.string.hidden_empty), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
        }
        hidden.forEach { app ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                ) {
                    AppIcon(app.packageName, app.label)
                    // The name always shows; the wait sits under it (the name was squeezed out, phone test).
                    androidx.compose.foundation.layout.Column {
                        Text(
                            app.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = RuwanoWhite,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        val at = due[app.packageName]
                        if (at != null) {
                            val left = at - now
                            // Once the wait is over the app does not show by itself: it waits for a yes, given under
                            // Protection. "Shows in 1 min" held for the whole hour and then the wait was missed.
                            Text(
                                if (left > 0) {
                                    stringResource(R.string.hidden_showing_in, timeLeftText(left))
                                } else {
                                    stringResource(R.string.hidden_needs_yes)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = RuwanoAmber,
                            )
                        }
                    }
                }
                if (due[app.packageName] != null) {
                    TextButton(
                        shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                        onClick = { com.ruwano.launcher.data.UnhideWaits.cancel(context, app.packageName) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.cancel), color = RuwanoAccent)
                    }
                } else {
                    // TalkBack names the app: "Show" repeats on every row.
                    val showLabel = stringResource(R.string.a11y_action_for, stringResource(R.string.hidden_show), app.label)
                    TextButton(
                        shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                        onClick = { onShow(app) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = showLabel },
                    ) {
                        Text(stringResource(R.string.hidden_show), color = RuwanoAccent)
                    }
                }
            }
        }
    }
}

/**
 * Apps that show other people's posts, channels and searches inside themselves. The website filter cannot see
 * inside an app, and Ruwano never reads the screen (D-14), so the guardian and the self-locker are told plainly
 * (user test 3, items 3 and 4).
 */
internal val openContentPackages = setOf(
    "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
    "com.twitter.android", "com.reddit.frontpage", "com.discord", "com.tumblr", "com.vkontakte.android",
)

/** Guardian only: the apps the child sees (finding P8). */
@Composable
fun ApprovedAppsPage(
    apps: List<AppInfo>,
    prefs: AppPrefs,
    onToggle: (AppInfo, Boolean) -> Unit,
    onSetAll: (List<AppInfo>, Boolean) -> Unit,
    onResume: (AppInfo) -> Unit,
    onBack: () -> Unit,
    onLimit: (AppInfo, Int?) -> Unit = { _, _ -> },
) {
    // Read again every 30 seconds too, so a pause or limit that ended while the page is open is not shown as still on.
    val tick = com.ruwano.launcher.ui.rememberTick()
    val clockContext = LocalContext.current
    val nowMs = remember(tick, prefs) { com.ruwano.launcher.data.WaitClock.now(clockContext) }
    // Saveable: the search survives a rotation.
    var query by rememberSaveable { mutableStateOf("") }
    var limitApp by remember { mutableStateOf<AppInfo?>(null) }
    // Approve all / Clear all ask first: one tap must not change dozens of apps, Phone and Settings included.
    var bulk by remember { mutableStateOf<Boolean?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    limitApp?.let { a ->
        LimitDialog(
            a.label, prefs.limitFor(a.packageName, nowMs),
            onPick = { onLimit(a, it); limitApp = null },
            onDismiss = { limitApp = null },
        )
    }
    // An app of SharingApps stays closed even when approved, so it is not offered here.
    val candidates = remember(apps, prefs.closeSharing) {
        com.ruwano.launcher.core.AppListModel.sorted(
            apps.filter { !(prefs.closeSharing && it.packageName in com.ruwano.launcher.core.SharingApps.packages) },
        )
    }
    val shown = remember(candidates, query) { com.ruwano.launcher.core.AppListModel.search(candidates, query) }
    val approvedCount = candidates.count { it.packageName in prefs.allowed }
    bulk?.let { approve ->
        val changing = shown.count { (it.packageName in prefs.allowed) != approve }
        val question = if (approve) R.plurals.approved_confirm_all else R.plurals.approved_confirm_none
        com.ruwano.launcher.ui.DecisionDialog(
            title = com.ruwano.launcher.ui.quantityString(question, changing.toLong()),
            confirmLabel = stringResource(if (approve) R.string.approved_confirm_approve else R.string.approved_confirm_hide),
            onConfirm = { onSetAll(shown, approve); bulk = null },
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = { bulk = null },
        ) {
            com.ruwano.launcher.ui.DialogText(
                stringResource(if (approve) R.string.approved_confirm_all_hint else R.string.approved_confirm_none_hint),
            )
        }
    }
    PageFrameWithoutScroll(stringResource(R.string.approved_title), onBack) {
        Text(stringResource(R.string.approved_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_apps)) },
            singleLine = true,
            shape = androidx.compose.material3.MaterialTheme.shapes.small,
            colors = com.ruwano.launcher.ui.ruwanoFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.approved_count, approvedCount, candidates.size),
                style = MaterialTheme.typography.bodyMedium,
                color = RuwanoWhite,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { if (shown.any { it.packageName !in prefs.allowed }) bulk = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.approved_all), color = RuwanoAccent)
            }
            TextButton(onClick = { if (shown.any { it.packageName in prefs.allowed }) bulk = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.approved_none), color = RuwanoAccent)
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.packageName }, contentType = { "app" }) { app ->
                val checked = app.packageName in prefs.allowed
                val warning = when (app.packageName) {
                    in openContentPackages -> R.string.approved_warn_open
                    else -> null
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .toggleable(
                            value = checked,
                            role = androidx.compose.ui.semantics.Role.Checkbox,
                            onValueChange = { onToggle(app, it) },
                        )
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                        colors = ruwanoCheckboxColors(),
                    )
                    Spacer(Modifier.width(12.dp))
                    AppIcon(app.packageName, app.label)
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium, color = RuwanoWhite)
                        if (app.packageName !in prefs.seen) {
                            Text(stringResource(R.string.approved_new), style = MaterialTheme.typography.bodySmall, color = RuwanoAccent)
                        }
                        if (warning != null) {
                            Text(stringResource(warning), style = MaterialTheme.typography.bodySmall, color = RuwanoAmber)
                        }
                    }
                    if (checked) {
                        val limit = prefs.limitFor(app.packageName, nowMs)
                        val limitText = if (limit == null) stringResource(R.string.limit_add) else minutesText(context, limit)
                        // TalkBack names the app; the buttons repeat on every row.
                        val limitLabel = stringResource(R.string.a11y_action_for, stringResource(R.string.limit_pick_title, app.label), limitText)
                        TextButton(
                            onClick = { limitApp = app },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = limitLabel },
                        ) {
                            Text(limitText, color = RuwanoAccent)
                        }
                    }
                    val pausedUntil = prefs.pausedUntil(app.packageName, nowMs)
                    if (pausedUntil != null) {
                        val resumeLabel = stringResource(R.string.a11y_action_for, stringResource(R.string.approved_resume), app.label)
                        TextButton(
                            onClick = { onResume(app) },
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = resumeLabel },
                        ) {
                            Text(stringResource(R.string.approved_resume), color = RuwanoAmber)
                        }
                    }
                }
            }
        }
    }
}

/** Loads the installed apps and the saved choices for [ApprovedAppsPage]. */
@Composable
fun ApprovedAppsRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val apps by com.ruwano.launcher.data.AppCatalog.apps.collectAsStateWithLifecycle()
    val prefs by com.ruwano.launcher.data.AppPrefsStore.prefs.collectAsStateWithLifecycle()
    // Pressing Back means the guardian has reviewed the list: "New" marks and the Home notice clear.
    // (Not on dispose: a rotation or an incoming call would then count as a review.)
    val reviewedThenBack = {
        val all = apps.map { it.packageName }
        if (all.isNotEmpty()) com.ruwano.launcher.data.AppPrefsStore.update { it.markSeen(all) }
        onBack()
    }
    androidx.activity.compose.BackHandler(onBack = reviewedThenBack)
    // This route is drawn outside the launcher's frame, so it applies the system-bar and keyboard insets
    // itself; without them the first and last rows sat under the bars (P8).
    Column(Modifier.fillMaxSize().background(RuwanoBlack).safeDrawingPadding()) {
    ApprovedAppsPage(
        apps = apps,
        prefs = prefs,
        onToggle = { app, allow ->
            com.ruwano.launcher.data.AppPrefsStore.update { it.setAllowed(app.packageName, allow).markSeen(listOf(app.packageName)) }
        },
        onSetAll = { list, allow ->
            com.ruwano.launcher.data.AppPrefsStore.update { p ->
                list.fold(p) { acc, app -> acc.setAllowed(app.packageName, allow) }.markSeen(list.map { it.packageName })
            }
        },
        onResume = { app -> com.ruwano.launcher.data.AppPrefsStore.update { it.endPause(app.packageName) } },
        onLimit = { app, m ->
            val now = com.ruwano.launcher.data.WaitClock.now(context)
            com.ruwano.launcher.data.AppPrefsStore.update { it.setDailyLimit(app.packageName, m, immediate = true, nowMs = now) }
        },
        onBack = reviewedThenBack,
    )
    }
}
