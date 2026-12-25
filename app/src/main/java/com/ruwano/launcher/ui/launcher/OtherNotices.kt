package com.ruwano.launcher.ui.launcher

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.QuietNotificationService
import com.ruwano.launcher.data.SystemScreens
import com.ruwano.launcher.ui.AppPickDialog
import com.ruwano.launcher.ui.AppPickPage
import com.ruwano.launcher.ui.AppTickRow
import com.ruwano.launcher.ui.EmptyApps
import com.ruwano.launcher.ui.GroupLabel
import com.ruwano.launcher.ui.PickHint
import com.ruwano.launcher.ui.PrimaryButton
import com.ruwano.launcher.ui.RuwanoCard
import com.ruwano.launcher.ui.RuwanoSpace12
import com.ruwano.launcher.ui.RuwanoSpace8
import com.ruwano.launcher.ui.RuwanoTextSecondary
import com.ruwano.launcher.ui.SmallButton
import com.ruwano.launcher.ui.StatusKind
import com.ruwano.launcher.ui.StatusNote
import com.ruwano.launcher.ui.group
import com.ruwano.launcher.ui.protection.PageRow
import com.ruwano.launcher.ui.quantityString

/** Whether Android lets Ruwano see notifications, read again on every return. */
@Composable
internal fun rememberListenerAccess(): Boolean {
    val context = LocalContext.current
    var check by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check++ }
    return remember(check) { QuietNotificationService.hasAccess(context) }
}

/**
 * "Other apps' notifications": the apps whose notifications the person turned off (owner, 2026-12-25), and the page that changes
 * them. In Settings in the trial; with a Guardian on Protection, behind the PIN. [onSystemScreen]: a screen of Android is about to
 * open from here, so Protection is still open on return.
 */
@Composable
internal fun OtherNoticesRow(onSystemScreen: () -> Unit = {}) {
    val context = LocalContext.current
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val all by AppCatalog.apps.collectAsStateWithLifecycle()
    val access = rememberListenerAccess()
    val chosen = prefs.silencedApps
    // Not loaded yet: what is saved is the best number there is.
    val count = remember(all, chosen) { if (all.isEmpty()) chosen.size else all.count { it.packageName in chosen } }
    var open by rememberSaveable { mutableStateOf(false) }
    PageRow(
        stringResource(R.string.silenced_title),
        when {
            count == 0 -> null
            // Never "Off for" without the access that turns them off.
            !access -> stringResource(R.string.silenced_needs_access)
            else -> quantityString(R.plurals.silenced_summary, count.toLong())
        },
        ok = false,
        state = count > 0 && !access,
    ) { open = true }
    if (!open) return
    val reading by AppCatalog.loading.collectAsStateWithLifecycle()
    val failure by AppCatalog.loadError.collectAsStateWithLifecycle()
    fun show(pages: List<Intent>) {
        onSystemScreen()
        if (!SystemScreens.open(context, pages)) Toast.makeText(context, R.string.screen_not_available, Toast.LENGTH_LONG).show()
    }
    fun allow() {
        AppPrefsStore.update { it.beforeNoticeAccess(access) }
        show(SystemScreens.notificationAccess())
    }
    AppPickDialog({ open = false }) {
        OtherNoticesPage(
            apps = remember(all) { AppListModel.sorted(all.filter { it.packageName != context.packageName }) },
            chosen = chosen,
            access = access,
            mayBeGreyedOut = remember { SystemScreens.mayBeRestricted(context) },
            onToggle = { pkg, off -> AppPrefsStore.update { it.setSilenced(pkg, off) } },
            onAllow = ::allow,
            onAppInfo = { show(SystemScreens.ownAppInfo(context)) },
            onBack = { open = false },
            loading = reading,
            failed = failure != null,
            onRetry = { AppCatalog.refresh(context) },
        )
    }
}

/**
 * The page: a tick turns an app's notifications off. A ticked app says "Off", and its group and the count too, only while Android
 * gives the access; without it a card says that nothing is turned off and leads to Android's screen.
 *
 * @param mayBeGreyedOut Android may refuse the access until it is allowed on Ruwano's App info page.
 */
@Composable
internal fun OtherNoticesPage(
    apps: List<AppInfo>,
    chosen: Set<String>,
    access: Boolean,
    mayBeGreyedOut: Boolean,
    onToggle: (String, Boolean) -> Unit,
    onAllow: () -> Unit,
    onAppInfo: () -> Unit,
    onBack: () -> Unit,
    loading: Boolean = false,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
) {
    // An app keeps its place while the page is open.
    val firstChosen = remember { chosen }
    var query by rememberSaveable { mutableStateOf("") }
    // The first app ticked without the access, until the notice is agreed to.
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val count = remember(apps, chosen) { apps.count { it.packageName in chosen } }
    val mine = remember(apps, firstChosen) { apps.filter { it.packageName in firstChosen } }
    val others = remember(apps, firstChosen) { apps.filter { it.packageName !in firstChosen } }
    val found = remember(apps, query) { if (query.isBlank()) emptyList() else AppListModel.search(apps, query) }
    val toggle = { pkg: String, off: Boolean -> if (off && !access && count == 0) asking = pkg else onToggle(pkg, off) }
    asking?.let { pkg ->
        DisclosureDialog(
            title = stringResource(R.string.quiet_disclosure_title),
            body = stringResource(R.string.silenced_disclosure_body),
            continueLabel = stringResource(R.string.quiet_disclosure_continue),
            onContinue = {
                asking = null
                onToggle(pkg, true)
                onAllow()
            },
            onDismiss = { asking = null },
        )
    }
    AppPickPage(
        title = stringResource(R.string.silenced_title),
        onBack = onBack,
        query = query,
        onQuery = { query = it },
        count = when {
            apps.isEmpty() -> null
            count == 0 -> stringResource(R.string.silenced_none)
            access -> quantityString(R.plurals.silenced_summary, count.toLong())
            else -> quantityString(R.plurals.silenced_chosen, count.toLong())
        },
    ) {
        if (count > 0 && !access) item(key = "access", contentType = "access") { NoAccessCard(mayBeGreyedOut, onAllow, onAppInfo) }
        if (query.isBlank()) {
            item(key = "hint", contentType = "hint") { PickHint(stringResource(R.string.silenced_hint)) }
            if (mine.isNotEmpty()) {
                group("chosen") { GroupLabel(stringResource(if (access) R.string.silenced_group_off else R.string.cover_apps_chosen_group)) }
            }
            rows(mine, chosen, access, toggle)
            if (others.isNotEmpty()) {
                group("others") { GroupLabel(stringResource(if (mine.isEmpty()) R.string.silenced_group_apps else R.string.cover_apps_others)) }
            }
            rows(others, chosen, access, toggle)
        } else {
            rows(found, chosen, access, toggle)
        }
        if (if (query.isBlank()) apps.isEmpty() else found.isEmpty()) {
            item(key = "empty", contentType = "empty") { EmptyApps(query, loading && apps.isEmpty(), failed && apps.isEmpty(), onRetry) { query = "" } }
        }
    }
}

private fun LazyListScope.rows(apps: List<AppInfo>, chosen: Set<String>, access: Boolean, onToggle: (String, Boolean) -> Unit) =
    items(apps, key = { it.packageName }, contentType = { "app" }) { app ->
        val ticked = app.packageName in chosen
        AppTickRow(
            app,
            checked = ticked,
            notes = {
                if (ticked && access) {
                    Text(stringResource(R.string.silenced_app_off), style = MaterialTheme.typography.bodySmall, color = RuwanoTextSecondary)
                }
            },
        ) { onToggle(app.packageName, it) }
    }

@Composable
private fun NoAccessCard(mayBeGreyedOut: Boolean, onAllow: () -> Unit, onAppInfo: () -> Unit) =
    RuwanoCard(Modifier.padding(bottom = RuwanoSpace8), padded = true) {
        StatusNote(stringResource(R.string.silenced_no_access), StatusKind.Warning)
        Spacer(Modifier.height(RuwanoSpace12))
        PrimaryButton(stringResource(R.string.silenced_allow), onAllow)
        if (mayBeGreyedOut) {
            Spacer(Modifier.height(RuwanoSpace12))
            Text(stringResource(R.string.silenced_greyed_out), style = MaterialTheme.typography.bodyMedium, color = RuwanoTextSecondary)
            Spacer(Modifier.height(RuwanoSpace12))
            SmallButton(stringResource(R.string.silenced_app_info), onAppInfo)
        }
    }
