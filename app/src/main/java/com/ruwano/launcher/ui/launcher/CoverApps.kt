package com.ruwano.launcher.ui.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.ruwano.launcher.data.rememberAppIcon
import com.ruwano.launcher.data.screen.CoverSettingsStore
import com.ruwano.launcher.data.screen.CoverSuggestions
import com.ruwano.launcher.ui.PageHeader
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurface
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
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(stringResource(R.string.cover_apps_title), fontSize = 17.sp, color = Color.White, modifier = Modifier.padding(top = 4.dp))
        Text(stringResource(R.string.cover_apps_block_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
        val named = labels.take(NAMED).joinToString(stringResource(R.string.cover_apps_separator))
        if (s.apps.isEmpty() || labels.isNotEmpty()) {
            Text(
                when {
                    // Off, turning it on asks for the apps first; on with none (all removed), it covers every app.
                    s.apps.isEmpty() && !running -> stringResource(R.string.cover_apps_none_yet)
                    s.apps.isEmpty() -> stringResource(R.string.cover_apps_none)
                    labels.size > NAMED -> androidx.compose.ui.res.pluralStringResource(
                        R.plurals.cover_apps_more, labels.size - NAMED, named, labels.size - NAMED,
                    )
                    else -> named
                },
                fontSize = 15.sp, lineHeight = 21.sp,
                color = if (s.apps.isEmpty() && running) RuwanoAmber else if (s.apps.isEmpty()) RuwanoMuted else Color.White,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        OutlinedButton(onClick = onChoose, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.cover_apps_choose), color = Color.White)
        }
        if (s.apps.isNotEmpty() && !usage) {
            Text(
                stringResource(R.string.cover_front_unknown),
                fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoAmber, modifier = Modifier.padding(top = 8.dp),
            )
            TextButton(onClick = { disclose = true }, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.cover_front_allow), color = RuwanoAccent)
            }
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
    // One switch for a screen reader: the label, its explanation and the state are read together.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
            .toggleable(
                value = s.remind,
                role = Role.Switch,
                onValueChange = { on ->
                    change { it.copy(remind = on) }
                    if (on) askNotifications()
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.cover_remind), fontSize = 17.sp, color = Color.White)
            Text(stringResource(R.string.cover_remind_hint), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoMuted)
            if (s.remind && !guard && !watcher) {
                Text(stringResource(R.string.cover_remind_needs), fontSize = 14.sp, lineHeight = 20.sp, color = RuwanoAmber)
            }
        }
        Switch(
            checked = s.remind,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black, checkedTrackColor = RuwanoAccent,
                uncheckedThumbColor = Color.Gray, uncheckedTrackColor = Color(0xFF222222),
            ),
        )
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
    val apps = remember(all) { AppListModel.sorted(all.filter { it.packageName != context.packageName }) }
    // Null until read: the list shows once, in its final order. Shown first and then reordered, it kept the row on
    // top in place (a list keeps its first row), and the suggestions ended up above the screen (emulator).
    val suggested by produceState<Set<String>?>(null, apps) { value = withContext(Dispatchers.IO) { CoverSuggestions.of(context, apps) } }
    val firstChosen = remember { s.apps }
    var query by remember { mutableStateOf("") }
    val askNotifications = com.ruwano.launcher.ui.rememberNotificationAsk()
    val count = apps.count { it.packageName in s.apps }
    val canFinish = !starting || count > 0
    fun close(done: Boolean) {
        // The reminder is a notification: Android 13 and later ask before Ruwano may show one. Not while the
        // cover is starting: Android's screen-sharing question comes next.
        if (done && !starting && s.remind) askNotifications()
        onClose(done)
    }
    fun toggle(pkg: String, on: Boolean) = CoverSettingsStore.update(context) { it.copy(apps = if (on) it.apps + pkg else it.apps - pkg) }

    Dialog(onDismissRequest = { close(!starting) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            PageHeader(stringResource(if (starting) R.string.cover_apps_start_title else R.string.cover_apps_title)) { close(!starting) }
            Text(stringResource(R.string.cover_apps_hint), fontSize = 15.sp, lineHeight = 21.sp, color = Color.LightGray)
            Spacer(Modifier.size(12.dp))
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps)) },
                singleLine = true,
                colors = TextFieldDefaults.colors(focusedContainerColor = RuwanoSurface, unfocusedContainerColor = RuwanoSurface),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (canFinish) stringResource(R.string.cover_apps_count, count) else stringResource(R.string.cover_apps_need_one),
                    fontSize = 15.sp, color = if (canFinish) Color.White else RuwanoAmber, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { close(true) }, enabled = canFinish, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(
                        stringResource(if (starting) R.string.cover_apps_continue else R.string.cover_apps_done),
                        color = if (canFinish) RuwanoAccent else RuwanoMuted,
                    )
                }
            }
            val ready = suggested ?: return@Column
            LazyColumn(Modifier.weight(1f)) {
                if (query.isNotBlank()) {
                    rows(AppListModel.search(apps, query), s.apps, ::toggle)
                } else {
                    val mine = apps.filter { it.packageName in firstChosen }
                    val ideas = apps.filter { it.packageName !in firstChosen && it.packageName in ready }
                    val rest = apps.filter { it.packageName !in firstChosen && it.packageName !in ready }
                    if (mine.isNotEmpty()) {
                        group("chosen") { GroupLabel(stringResource(R.string.cover_apps_chosen_group)) }
                        rows(mine, s.apps, ::toggle)
                    }
                    if (ideas.isNotEmpty()) {
                        group("suggested") {
                            GroupLabel(stringResource(R.string.cover_apps_suggested)) {
                                if (ideas.any { it.packageName !in s.apps }) {
                                    TextButton(
                                        onClick = { CoverSettingsStore.update(context) { it.copy(apps = it.apps + ideas.map { a -> a.packageName }) } },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) { Text(stringResource(R.string.cover_apps_add_suggested), color = RuwanoAccent) }
                                }
                            }
                        }
                        rows(ideas, s.apps, ::toggle)
                    }
                    if (rest.isNotEmpty()) {
                        if (mine.isNotEmpty() || ideas.isNotEmpty()) group("others") { GroupLabel(stringResource(R.string.cover_apps_others)) }
                        rows(rest, s.apps, ::toggle)
                    }
                }
            }
        }
    }
}

private fun LazyListScope.group(key: String, content: @Composable () -> Unit) = item(key = "group:$key") { content() }

private fun LazyListScope.rows(apps: List<AppInfo>, chosen: Set<String>, toggle: (String, Boolean) -> Unit) =
    items(apps, key = { it.packageName }) { app -> AppRow(app, app.packageName in chosen) { toggle(app.packageName, it) } }

@Composable
private fun GroupLabel(text: String, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp).heightIn(min = 32.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 14.sp, color = RuwanoMuted, modifier = Modifier.weight(1f).semantics { heading() })
        action()
    }
}

@Composable
private fun AppRow(app: AppInfo, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val icon = rememberAppIcon(app.packageName)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = RuwanoAccent, uncheckedColor = Color.LightGray, checkmarkColor = Color.Black),
        )
        Spacer(Modifier.width(12.dp))
        if (icon != null) {
            Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)))
        } else {
            // A plain tile with the first letter instead of an empty space.
            Column(
                Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(RuwanoSurface),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Text(app.label.take(1).uppercase(), fontSize = 16.sp, color = Color.White) }
        }
        Spacer(Modifier.width(12.dp))
        Text(app.label, fontSize = 18.sp, color = Color.White, modifier = Modifier.weight(1f))
    }
}
