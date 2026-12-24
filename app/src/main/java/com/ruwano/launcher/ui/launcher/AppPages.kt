package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.ui.AppNameLine
import com.ruwano.launcher.ui.AppTickRow
import com.ruwano.launcher.ui.EmptyApps
import com.ruwano.launcher.ui.GroupLabel
import com.ruwano.launcher.ui.PickHint
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.TextAction
import com.ruwano.launcher.ui.group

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
            com.ruwano.launcher.ui.EmptyNote(stringResource(R.string.hidden_empty))
        }
        hidden.forEach { app ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val at = due[app.packageName]
                // The name always shows; the wait sits under it (the name was squeezed out, phone test).
                AppNameLine(app) {
                    if (at != null) {
                        val left = at - now
                        // Once the wait is over the app does not show by itself: it waits for a yes, given under
                        // Protection. "Shows in 1 min" held for the whole hour and then the wait was missed.
                        Text(
                            if (left > 0) stringResource(R.string.hidden_showing_in, timeLeftText(left)) else stringResource(R.string.hidden_needs_yes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = RuwanoAmber,
                        )
                    }
                }
                RowAction(stringResource(if (at != null) R.string.cancel else R.string.hidden_show), app.label) {
                    if (at != null) com.ruwano.launcher.data.UnhideWaits.cancel(context, app.packageName) else onShow(app)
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
    /** The packages that answer the phone's own roles here (dialer, messages, contacts, clock), for the Calls pick. */
    roles: Set<String> = emptySet(),
    /** The installed apps are still being read ([com.ruwano.launcher.data.AppCatalog.loading]). */
    loading: Boolean = false,
    /** Reading the installed apps failed; [onRetry] reads them again. */
    loadError: Throwable? = null,
    onRetry: () -> Unit = {},
    /** The app to show first, by name: the PIN was entered from its closed page, and the whole list hid it again. */
    find: String? = null,
    onSystemScreen: () -> Unit = {},
) {
    // Read again every 30 seconds too, so a pause or limit that ended while the page is open is not shown as still on.
    val tick = com.ruwano.launcher.ui.rememberTick()
    val clockContext = LocalContext.current
    val nowMs = remember(tick, prefs) { com.ruwano.launcher.data.WaitClock.now(clockContext) }
    // Saveable: the search survives a rotation.
    var query by rememberSaveable { mutableStateOf(find.orEmpty()) }
    var limitApp by remember { mutableStateOf<AppInfo?>(null) }
    // Approve all / Clear all ask first: one tap must not change dozens of apps, Phone and Settings included.
    var bulk by remember { mutableStateOf<Boolean?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    limitApp?.let { a ->
        LimitDialog(
            a.label, prefs.limitFor(a.packageName, nowMs),
            onPick = { onLimit(a, it); limitApp = null },
            onDismiss = { limitApp = null },
            onSystemScreen = onSystemScreen,
        )
    }
    // An app of SharingApps stays closed even when approved, so it is not offered here. A search for it says why.
    val sharing = remember(apps, prefs.closeSharing) {
        apps.filter { prefs.closeSharing && it.packageName in com.ruwano.launcher.core.SharingApps.packages }
    }
    val candidates = remember(apps, sharing) { com.ruwano.launcher.core.AppListModel.sorted(apps - sharing.toSet()) }
    val closedFound = remember(sharing, query) {
        if (query.isBlank()) emptyList() else com.ruwano.launcher.core.AppListModel.search(sharing, query)
    }
    val shown = remember(candidates, query) { com.ruwano.launcher.core.AppListModel.search(candidates, query) }
    val approvedCount = remember(candidates, prefs.allowed) { candidates.count { it.packageName in prefs.allowed } }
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
    // A quick pick names the apps it would approve, and approves them only on the guardian's yes (benchmark, 2026-12-14).
    var pack by remember { mutableStateOf<com.ruwano.launcher.core.AppPacks.Pack?>(null) }
    pack?.let { p ->
        val adding = com.ruwano.launcher.core.AppPacks.members(p, candidates, roles).filter { it.packageName !in prefs.allowed }
        // A chip shows only while its pick has an app to add, so this is empty only if the list changed under it.
        // Cleared in an effect, not in the middle of composition after [pack] was read (a backwards write).
        if (adding.isEmpty()) {
            androidx.compose.runtime.LaunchedEffect(p) { pack = null }
        } else {
            com.ruwano.launcher.ui.DecisionDialog(
                title = com.ruwano.launcher.ui.quantityString(R.plurals.approved_confirm_all, adding.size.toLong()),
                confirmLabel = stringResource(R.string.approved_confirm_approve),
                onConfirm = {
                    onSetAll(adding, true)
                    pack = null
                },
                dismissLabel = stringResource(R.string.cancel),
                onDismiss = { pack = null },
            ) {
                Column {
                    com.ruwano.launcher.ui.DialogText(adding.joinToString("\n") { it.label })
                    Spacer(Modifier.height(12.dp))
                    com.ruwano.launcher.ui.DialogText(stringResource(R.string.approved_confirm_all_hint))
                }
            }
        }
    }
    // Quick picks: a whole group in one step, instead of finding each app (Opal approves categories at once).
    // One slim scrolling row of chips, not three tall buttons, and only the picks that still have an app to add
    // (owner, 2026-12-17): they help on the first long list and were half a screen of nothing once it was set up.
    val openPacks = remember(candidates, roles, prefs.allowed) {
        com.ruwano.launcher.core.AppPacks.Pack.entries.filter { p ->
            com.ruwano.launcher.core.AppPacks.members(p, candidates, roles).any { it.packageName !in prefs.allowed }
        }
    }
    // The apps the website filter really works in. None until that is read, so no note comes and goes.
    val filtered by androidx.compose.runtime.produceState<Set<String>?>(
        emptySet(), candidates, prefs.dnsEnabled, prefs.filterApps, prefs.linksClosedIn,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (prefs.dnsEnabled) com.ruwano.launcher.data.FilterScope.now(context) else emptySet()
        }
    }
    // As they were when the page opened: a row does not jump to another group when it is ticked.
    val firstAllowed = remember { prefs.allowed }
    val firstSeen = remember { prefs.seen }
    val mine = remember(candidates) { candidates.filter { it.packageName in firstAllowed } }
    // Installed since the guardian last looked: what the notice on Home sent them here for. Before the first look every app is new.
    val new = remember(candidates) {
        if (firstSeen.isEmpty()) emptyList() else candidates.filter { it.packageName !in firstSeen && it.packageName !in firstAllowed }
    }
    val rest = remember(candidates, new) { candidates - mine.toSet() - new.toSet() }
    val row: @Composable (AppInfo, Boolean) -> Unit = { app, markNew ->
        ApprovedRow(app, prefs, nowMs, filtered, markNew, onToggle = { onToggle(app, it) }, onLimit = { limitApp = app }, onResume = { onResume(app) })
    }
    com.ruwano.launcher.ui.AppPickPage(
        title = stringResource(R.string.approved_title),
        onBack = onBack,
        // Its cross is also the way to the whole list when the page opened on one app.
        query = query,
        onQuery = { query = it },
        count = if (candidates.isEmpty()) null else stringResource(R.string.approved_count, approvedCount, candidates.size),
        // Only what would change something: a tap that did nothing looked broken.
        actions = {
            if (shown.any { it.packageName !in prefs.allowed }) TextAction(stringResource(R.string.approved_all)) { bulk = true }
            if (shown.any { it.packageName in prefs.allowed }) TextAction(stringResource(R.string.approved_none)) { bulk = false }
        },
    ) {
        if (query.isBlank() && candidates.isNotEmpty()) {
            item(key = "hint", contentType = "hint") { PickHint(stringResource(R.string.approved_hint)) }
            if (openPacks.isNotEmpty()) item(key = "packs", contentType = "packs") { PackChips(openPacks) { pack = it } }
            if (mine.isNotEmpty()) group("chosen") { GroupLabel(stringResource(R.string.cover_apps_chosen_group)) }
            items(mine, key = { it.packageName }, contentType = { "app" }) { row(it, true) }
            if (new.isNotEmpty()) group("new") { GroupLabel(stringResource(R.string.approved_new)) }
            items(new, key = { it.packageName }, contentType = { "app" }) { row(it, false) }
            if (rest.isNotEmpty() && rest.size < candidates.size) group("others") { GroupLabel(stringResource(R.string.cover_apps_others)) }
            items(rest, key = { it.packageName }, contentType = { "app" }) { row(it, true) }
        } else {
            items(shown, key = { it.packageName }, contentType = { "app" }) { row(it, true) }
        }
        items(closedFound, key = { "closed-" + it.packageName }, contentType = { "closed" }) { app ->
            ClosedAppNote(app.label, stringResource(R.string.blocked_closed_body_self), onProtection = null)
        }
        if (shown.isEmpty() && closedFound.isEmpty()) {
            item(key = "empty", contentType = "empty") { EmptyApps(query, loading, apps.isEmpty() && loadError != null, onRetry) { query = "" } }
        }
    }
}

/** One app of the approved list: what to know about it under its name, then its daily limit and its pause. */
@Composable
private fun ApprovedRow(
    app: AppInfo,
    prefs: AppPrefs,
    nowMs: Long,
    filtered: Set<String>?,
    markNew: Boolean,
    onToggle: (Boolean) -> Unit,
    onLimit: () -> Unit,
    onResume: () -> Unit,
) {
    val context = LocalContext.current
    val checked = app.packageName in prefs.allowed
    val warning = when {
        // The filter closes these sites in Guardian mode whatever is approved (owner's list): the app opened
        // empty, and nothing said why (council, 2026-12-23).
        com.ruwano.launcher.core.GuardianSites.closedFor(app.packageName, prefs.dnsEnabled, filtered) -> R.string.approved_warn_sites
        app.packageName in openContentPackages -> R.string.approved_warn_open
        else -> null
    }
    AppTickRow(
        app,
        checked,
        notes = {
            if (markNew && app.packageName !in prefs.seen) {
                Text(stringResource(R.string.approved_new), style = MaterialTheme.typography.bodyMedium, color = RuwanoAccent)
            }
            if (warning != null) Text(stringResource(warning), style = MaterialTheme.typography.bodyMedium, color = RuwanoAmber)
        },
        actions = {
            if (checked) {
                val limit = prefs.limitFor(app.packageName, nowMs)
                val words = if (limit == null) stringResource(R.string.limit_add) else minutesText(context, limit)
                RowAction(words, stringResource(R.string.limit_pick_title, app.label), onClick = onLimit)
            }
            if (prefs.pausedUntil(app.packageName, nowMs) != null) {
                RowAction(stringResource(R.string.approved_resume), app.label, RuwanoAmber, onResume)
            }
        },
        onToggle = onToggle,
    )
}

/** What can be done to one app, at the end of its row. TalkBack hears [about] too: the same words repeat on every row. */
@Composable
private fun RowAction(text: String, about: String, color: androidx.compose.ui.graphics.Color = RuwanoAccent, onClick: () -> Unit) {
    val spoken = stringResource(R.string.a11y_action_for, about, text)
    TextAction(text, color, Modifier.padding(start = 16.dp).semantics { contentDescription = spoken }, onClick)
}

@Composable
private fun PackChips(packs: List<com.ruwano.launcher.core.AppPacks.Pack>, onPick: (com.ruwano.launcher.core.AppPacks.Pack) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        packs.forEach { p ->
            androidx.compose.material3.AssistChip(
                onClick = { onPick(p) },
                label = { Text(stringResource(packLabel(p)), maxLines = 1) },
                leadingIcon = {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Add, null, Modifier.size(18.dp))
                },
                shape = MaterialTheme.shapes.small,
                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(
                    containerColor = com.ruwano.launcher.ui.RuwanoSurfaceHigh,
                    labelColor = RuwanoWhite,
                    leadingIconContentColor = RuwanoAccent,
                ),
                border = null,
            )
        }
    }
}

private fun packLabel(p: com.ruwano.launcher.core.AppPacks.Pack): Int = when (p) {
    com.ruwano.launcher.core.AppPacks.Pack.Calls -> R.string.approved_pack_calls
    com.ruwano.launcher.core.AppPacks.Pack.Study -> R.string.approved_pack_study
    com.ruwano.launcher.core.AppPacks.Pack.Money -> R.string.approved_pack_money
}

/**
 * The packages that answer the phone's own roles here: the dialer, the messages app, contacts and the clock. Each
 * phone maker ships its own, so they are asked from Android, not listed by name.
 */
private fun phoneRoles(context: android.content.Context): Set<String> {
    val pm = context.packageManager
    fun answers(intent: android.content.Intent): String? =
        runCatching { pm.resolveActivity(intent, 0)?.activityInfo?.packageName }.getOrNull()?.takeIf { it != "android" }
    return setOfNotNull(
        runCatching { context.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage }.getOrNull(),
        runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull(),
        answers(android.content.Intent(android.content.Intent.ACTION_DIAL)),
        answers(android.content.Intent(android.content.Intent.ACTION_VIEW, android.provider.ContactsContract.Contacts.CONTENT_URI)),
        answers(android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)),
    )
}

/** Loads the installed apps and the saved choices for [ApprovedAppsPage]. */
@Composable
fun ApprovedAppsRoute(onBack: () -> Unit, find: String? = null, onSystemScreen: () -> Unit = {}) {
    val context = LocalContext.current
    val apps by com.ruwano.launcher.data.AppCatalog.apps.collectAsStateWithLifecycle()
    val prefs by com.ruwano.launcher.data.AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val catalogLoading by com.ruwano.launcher.data.AppCatalog.loading.collectAsStateWithLifecycle()
    val catalogLoadError by com.ruwano.launcher.data.AppCatalog.loadError.collectAsStateWithLifecycle()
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
        // Five package lookups: off the main thread (code review, 2026-12-15). Empty for the moment it takes.
        roles = androidx.compose.runtime.produceState(emptySet<String>(), apps) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { phoneRoles(context) }
        }.value,
        loading = catalogLoading,
        loadError = catalogLoadError,
        onRetry = { com.ruwano.launcher.data.AppCatalog.refresh(context) },
        find = find,
        onSystemScreen = onSystemScreen,
    )
    }
}
