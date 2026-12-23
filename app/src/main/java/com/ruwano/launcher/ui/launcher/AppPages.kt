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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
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
import com.ruwano.launcher.ui.spokenWhenShown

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
                    // TalkBack names the app, as on "Show": "Cancel" repeats on every waiting row.
                    val cancelLabel = stringResource(R.string.a11y_action_for, stringResource(R.string.cancel), app.label)
                    TextButton(
                        shape = com.ruwano.launcher.ui.RuwanoButtonShape,
                        onClick = { com.ruwano.launcher.data.UnhideWaits.cancel(context, app.packageName) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = cancelLabel },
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
    val searchFocus = androidx.compose.ui.platform.LocalFocusManager.current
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
    PageFrameWithoutScroll(stringResource(R.string.approved_title), onBack) {
        Text(stringResource(R.string.approved_hint), style = MaterialTheme.typography.bodyMedium, color = RuwanoLightGray)
        Spacer(Modifier.height(12.dp))
        androidx.compose.material3.TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_apps)) },
            // The way to the whole list when the page opened on one app.
            trailingIcon = if (query.isEmpty()) {
                null
            } else {
                {
                    androidx.compose.material3.IconButton(onClick = { query = "" }) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Outlined.Close,
                            stringResource(R.string.clear_search),
                            tint = RuwanoLightGray,
                        )
                    }
                }
            },
            singleLine = true,
            textStyle = androidx.compose.material3.LocalTextStyle.current.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
            // A name typed to find an app, not a word to correct. The keyboard's search key puts the keyboard away, so the
            // list under it can be read, the whole screen free.
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = androidx.compose.ui.text.input.ImeAction.Search,
            ),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { searchFocus.clearFocus() }),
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
        // Quick picks: a whole group in one step, instead of finding each app (Opal approves categories at once).
        // One slim scrolling row of chips, not three tall buttons, and only the picks that still have an app to add
        // (owner, 2026-12-17): they help on the first long list and were half a screen of nothing once it was set up.
        val openPacks = remember(candidates, roles, prefs.allowed) {
            com.ruwano.launcher.core.AppPacks.Pack.entries.filter { p ->
                com.ruwano.launcher.core.AppPacks.members(p, candidates, roles).any { it.packageName !in prefs.allowed }
            }
        }
        if (openPacks.isNotEmpty() && query.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                openPacks.forEach { p ->
                    androidx.compose.material3.AssistChip(
                        onClick = { pack = p },
                        label = { Text(stringResource(packLabel(p)), maxLines = 1) },
                        leadingIcon = {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Filled.Add,
                                null,
                                Modifier.size(18.dp),
                            )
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
        // The apps the website filter really works in. None until that is read, so no note comes and goes.
        val filtered by androidx.compose.runtime.produceState<Set<String>?>(
            emptySet(), candidates, prefs.dnsEnabled, prefs.filterApps, prefs.linksClosedIn,
        ) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (prefs.dnsEnabled) com.ruwano.launcher.data.FilterScope.now(context) else emptySet()
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.packageName }, contentType = { "app" }) { app ->
                val checked = app.packageName in prefs.allowed
                val warning = when {
                    // The filter closes these sites in Guardian mode whatever is approved (owner's list): the app opened
                    // empty, and nothing said why (council, 2026-12-23).
                    com.ruwano.launcher.core.GuardianSites.closedFor(app.packageName, prefs.dnsEnabled, filtered) -> R.string.approved_warn_sites
                    app.packageName in openContentPackages -> R.string.approved_warn_open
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
            // An empty list says why, as the app list does: still loading, could not be read (with Retry), or a search
            // that found nothing. Before, the page showed "0 of 0" over a blank space.
            items(closedFound, key = { "closed-" + it.packageName }, contentType = { "closed" }) { app ->
                ClosedAppNote(app.label, stringResource(R.string.blocked_closed_body_self), onProtection = null)
            }
            if (shown.isEmpty() && closedFound.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    Column(Modifier.fillMaxWidth().padding(top = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        when {
                            loading -> {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = RuwanoAccent,
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(stringResource(R.string.loading_apps), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
                            }
                            loadError != null -> {
                                Text(
                                    stringResource(R.string.apps_load_failed),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = com.ruwano.launcher.ui.RuwanoCoral,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.spokenWhenShown(),
                                )
                                Spacer(Modifier.height(16.dp))
                                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.retry), onRetry)
                            }
                            else -> Text(stringResource(R.string.no_apps_found), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
                        }
                    }
                }
            }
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
