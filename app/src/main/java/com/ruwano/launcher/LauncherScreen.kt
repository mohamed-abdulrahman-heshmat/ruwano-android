@file:OptIn(ExperimentalFoundationApi::class)

package com.ruwano.launcher

import android.app.Activity
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppListModel
import com.ruwano.launcher.core.AppPrefs
import com.ruwano.launcher.core.AppVisibility
import com.ruwano.launcher.core.Decision
import com.ruwano.launcher.core.DurationParts
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.Reason
import com.ruwano.launcher.core.RemainingTime
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.Onboarding
import com.ruwano.launcher.data.TAG
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoBrand
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoGood
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurface
import com.ruwano.launcher.ui.RuwanoSurfaceHigh
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.StatusDot
import com.ruwano.launcher.ui.launcher.AppMenuDialog
import com.ruwano.launcher.ui.launcher.GateClosedDialog
import com.ruwano.launcher.ui.launcher.HelpPage
import com.ruwano.launcher.ui.launcher.HiddenAppsPage
import com.ruwano.launcher.ui.launcher.PausedCover
import com.ruwano.launcher.ui.launcher.PrivacyPage
import com.ruwano.launcher.ui.launcher.ReadyItem
import com.ruwano.launcher.ui.launcher.ReadyPage
import com.ruwano.launcher.ui.launcher.SettingsPage
import com.ruwano.launcher.ui.launcher.StepAwayPage
import com.ruwano.launcher.ui.launcher.SupportPage
import com.ruwano.launcher.ui.launcher.TutorialDialog
import com.ruwano.launcher.ui.readingWidth
import com.ruwano.launcher.ui.ruwanoAccentButtonColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { Home, List, Settings, Support, Help, Hidden, Privacy, Ready, Journal, Cover }

private const val SETTINGS_STATE_KEY = "settings"

/**
 * What the launcher needs from the protection layer; the router builds it from the ViewModel state.
 * A data class with remembered callbacks, so an unchanged value does not recompose the launcher.
 */
data class LauncherInputs(
    val mode: Mode,
    val removal: RemovalStatus,
    val health: ProtectionStatus,
    val gateHealthy: Boolean,
    val guard: UninstallGuard,
    /** Settings guard on and really running; `null` until checked. Without it the Guardian lock is partial (P2, P3). */
    val guardOn: Boolean? = null,
    /** Android lists the Settings guard as switched on, but it is not running: it needs to be switched off and on. */
    val guardStuck: Boolean = false,
    val onOpenProtection: () -> Unit,
    val onOpenFinish: () -> Unit,
    /** Stops a removal wait from Home (no PIN: it keeps protection on). */
    val onKeepProtection: () -> Unit = {},
    val onEnableGuard: () -> Unit,
    /** The person may have changed the default Home app: re-run the system checks now. */
    val onDefaultsChanged: () -> Unit,
    /** Guardian: the PIN was entered from this app's menu; its full options are shown. */
    val unlockedApp: String? = null,
    /** Guardian: ask for the PIN, then show this app's full options. */
    val onAppOptions: (String) -> Unit = {},
    val onAppOptionsDone: () -> Unit = {},
)

/**
 * The launcher itself. The caller applies the theme.
 *
 * @param homeSignal changes whenever the system sends a Home intent; the launcher then returns to its home page.
 */
@Composable
fun LauncherApp(homeSignal: Int, input: LauncherInputs) {
    val context = LocalContext.current
    val mode = input.mode
    // Saveable: the page survives a rotation and the PIN and Protection screens (see RootRouter).
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    var isHome by remember { mutableStateOf(true) }
    var screenEnteredFrom by rememberSaveable { mutableStateOf<Screen?>(null) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    var languageOpen by remember { mutableStateOf(false) }
    var pausedApp by remember { mutableStateOf<AppInfo?>(null) }
    var gateNotice by remember { mutableStateOf(false) }
    // Saveable: a rotation in the middle of the first-run tips started them again at the first one.
    var tutorialStep by rememberSaveable { mutableIntStateOf(if (Onboarding.tutorialDone(context)) -1 else 0) }
    var defaultsCheck by remember { mutableIntStateOf(0) }
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val catalogLoading by AppCatalog.loading.collectAsStateWithLifecycle()
    val catalogLoadError by AppCatalog.loadError.collectAsStateWithLifecycle()
    // Cached for the whole process and reloaded only when apps change (see AppCatalog).
    val apps by AppCatalog.apps.collectAsStateWithLifecycle()

    // Wall time from the system's minute tick and time/zone change broadcasts, refreshed when the app comes
    // back: correct after sleep or a manual time change, and no per-second recomposition.
    val wallNow by rememberWallClock()
    // A step-away ends at its own moment, not at the next minute tick.
    var awayEnded by remember { mutableLongStateOf(0L) }
    LaunchedEffect(prefs.stepAwayUntil) {
        val left = (prefs.stepAwayUntil ?: return@LaunchedEffect) - System.currentTimeMillis()
        if (left > 0) {
            delay(left)
            awayEnded = System.currentTimeMillis()
        }
    }
    val nowMs = maxOf(wallNow, awayEnded)
    // Self-lock: a "turn the filter off" wait that is over ends here.
    LaunchedEffect(nowMs / 60_000, prefs.dnsOffAtMs) {
        com.ruwano.launcher.ui.settleDnsOff(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.settle(context)
        com.ruwano.launcher.data.UnhideWaits.settle(context)
    }
    // First launch: everything already installed counts as seen. Afterwards drop entries for removed apps.
    LaunchedEffect(apps) {
        if (apps.isEmpty()) return@LaunchedEffect
        val installed = apps.map { it.packageName }.toSet()
        AppPrefsStore.update { p ->
            val seeded = if (p.seen.isEmpty()) p.markSeen(installed) else p
            seeded.prune(installed, System.currentTimeMillis())
        }
    }
    // Only a new Home press returns to the home page. Coming back from Protection, or after a rotation, the
    // effect runs again with a signal already handled, and the page stays.
    var homeHandled by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(homeSignal) {
        if (homeSignal == homeHandled) return@LaunchedEffect
        homeHandled = homeSignal
        screen = Screen.Home
        menuApp = null
        pausedApp = null
    }
    // SU-02: the Quick Settings tile asks for the Support page. After the Home handling above, so it wins.
    val supportAsked by com.ruwano.launcher.data.SupportRequest.asked.collectAsStateWithLifecycle()
    LaunchedEffect(supportAsked, homeSignal) {
        if (!supportAsked) return@LaunchedEffect
        com.ruwano.launcher.data.SupportRequest.asked.value = false
        screen = Screen.Support
    }
    // Re-check on every Home press and every screen change: the person may have just changed the default.
    LaunchedEffect(homeSignal, screen, defaultsCheck) {
        isHome = withContext(Dispatchers.IO) { AppRepository.isDefaultHome(context) }
    }
    // The Ready screen opens once, right after setup.
    LaunchedEffect(Unit) {
        if (!Onboarding.readyDone(context)) screen = Screen.Ready
    }
    // The app list is built in the background once Home has been drawn (see below).
    var listBuilt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LIST_PREBUILD_MS)
        listBuilt = true
    }

    val listed = remember(apps, prefs, mode, input.gateHealthy, nowMs / 60_000) {
        AppVisibility.listed(apps, prefs, mode, input.gateHealthy, nowMs)
    }
    val favorites = remember(listed, prefs) { AppVisibility.favorites(listed, prefs) }
    val recent = remember(listed, prefs) { AppVisibility.recentlyInstalled(listed, prefs) }
    val requestHome = rememberHomeRoleRequest {
        defaultsCheck++
        input.onDefaultsChanged()
    }

    fun open(app: AppInfo) {
        // The tap decides with the current time, so a pause that just ended never shows its screen.
        val now = System.currentTimeMillis()
        when (AppVisibility.decide(app, prefs, mode, input.gateHealthy, now)) {
            Decision.Open -> {
                AppPrefsStore.update { it.markSeen(listOf(app.packageName)) }
                // A daily limit that is used up closes the app from Home too, not only when the watcher or the
                // guard runs. The counts are the last ones read (main thread); without Usage access they are 0.
                val limit = com.ruwano.launcher.core.TimeLimits.applies(app.packageName, context.packageName, mapOf(app.packageName to app), prefs, now)
                val used = limit != null && com.ruwano.launcher.core.TimeLimits.state(
                    limit,
                    com.ruwano.launcher.data.UsageToday.usedMsCached(context, app.packageName),
                ) == com.ruwano.launcher.core.TimeLimits.State.Used
                if (used) {
                    startSafely(context, BlockedActivity.intent(context, BlockKind.TimeUp, mode == Mode.Guardian, app))
                } else {
                    AppRepository.launch(context, app)
                }
            }
            Decision.ShowPause -> pausedApp = app
            Decision.GateClosed -> gateNotice = true
            Decision.Hidden -> Unit
        }
    }

    /** Remember where we entered each screen from, so Back can return instead of always going to Settings. */
    fun enterScreen(to: Screen) {
        screenEnteredFrom = screen
        screen = to
    }

    // The disclosure, then Android's consent. The tunnel starts, and the filter is saved as on, only if Android
    // really granted the VPN (P5). A refusal leaves the saved choice as it was (see rememberDnsEnabler).
    val dnsRunning by com.ruwano.launcher.data.VpnStatus.running.collectAsStateWithLifecycle()
    val dnsReachable by com.ruwano.launcher.data.VpnStatus.resolverReachable.collectAsStateWithLifecycle()
    val fixVpn = com.ruwano.launcher.ui.rememberDnsEnabler()
    // The "filter is OFF" notice was tapped: go straight to turning it on (the notice, then Android's consent).
    val fixAsked by com.ruwano.launcher.data.FilterFix.asked.collectAsStateWithLifecycle()
    LaunchedEffect(fixAsked) {
        if (fixAsked > 0) {
            com.ruwano.launcher.data.FilterFix.done()
            if (!com.ruwano.launcher.data.VpnStatus.running.value) fixVpn()
        }
    }

    // On Home, Back does nothing, as on other home apps. Unhandled, Android 11 and older closed Ruwano and showed
    // the Recents screen ("No recent items") until Home was pressed (phone test of 0.6.9 on Android 9).
    BackHandler {
        if (screen == Screen.Home) return@BackHandler
        val from = screenEnteredFrom ?: Screen.Home
        screenEnteredFrom = null
        screen = from
    }

    // Settings keeps its scroll while one of its pages is open (Privacy, Help, Support), and starts at the top
    // again once the person has left it for Home or the app list.
    val settingsState = rememberSaveableStateHolder()
    LaunchedEffect(screen) {
        if (screen == Screen.Home || screen == Screen.List) settingsState.removeState(SETTINGS_STATE_KEY)
    }

    Box(Modifier.fillMaxSize().background(RuwanoBlack).safeDrawingPadding()) {
        if (prefs.stepAwayActive(nowMs)) {
            StepAwayPage(
                untilMs = prefs.stepAwayUntil ?: nowMs,
                nowMs = nowMs,
                onPhone = { openDialer(context) },
                onCamera = { openCamera(context) },
                onSettings = {
                    com.ruwano.launcher.data.SystemScreens.open(context, listOf(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)))
                },
            )
        } else {
            when (screen) {
                Screen.Ready -> ReadyPage(
                    items = listOfNotNull(
                        ReadyItem(
                            stringResource(R.string.ready_item_home), stringResource(R.string.ready_item_home_off),
                            isHome, requestHome,
                        ),
                        ReadyItem(
                            stringResource(R.string.ready_item_uninstall), stringResource(R.string.ready_item_uninstall_off),
                            input.guard != UninstallGuard.Off, input.onEnableGuard,
                        ),
                        if (mode == Mode.Guardian) {
                            val total = apps.count { !it.essential }
                            val approved = apps.count { !it.essential && it.packageName in prefs.allowed }
                            ReadyItem(
                                stringResource(R.string.approved_count, approved, total),
                                stringResource(R.string.ready_item_apps_none),
                                approved > 0, input.onOpenProtection,
                            )
                        } else {
                            null
                        },
                        if (mode == Mode.Guardian) {
                            ReadyItem(
                                stringResource(R.string.ready_item_guard), stringResource(R.string.ready_item_guard_off),
                                input.guardOn == true, input.onOpenProtection,
                            )
                        } else {
                            null
                        },
                        // Observed tunnel state, not the saved preference (P5). Optional: off is neutral.
                        ReadyItem(
                            stringResource(R.string.ready_item_dns), stringResource(R.string.ready_item_dns_off),
                            dnsRunning, { fixVpn() }, optional = true, fixLabel = R.string.ready_turn_on,
                        ),
                    ),
                    extra = if (mode == Mode.Guardian && input.guardOn == false) {
                        {
                            Text(
                                stringResource(R.string.lock_partial),
                                fontSize = 15.sp,
                                lineHeight = 21.sp,
                                color = RuwanoAmber,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onDone = {
                        Onboarding.setReadyDone(context)
                        screen = Screen.Home
                    },
                )
                Screen.Home -> HomeScreen(
                    nowMs = wallNow,
                    showHomeNotice = !isHome,
                    removal = input.removal,
                    health = input.health,
                    favorites = favorites,
                    onOpenApp = ::open,
                    onLongPressApp = { menuApp = it },
                    onOpenList = { enterScreen(Screen.List) },
                    onOpenSettings = { enterScreen(Screen.Settings) },
                    onOpenProtection = input.onOpenProtection,
                    onOpenFinish = input.onOpenFinish,
                    onKeepProtection = input.onKeepProtection,
                    guard = input.guard,
                    newAppsWaiting = mode == Mode.Guardian && prefs.seen.isNotEmpty() &&
                        apps.any { !it.essential && it.packageName !in prefs.seen && it.packageName !in prefs.allowed },
                    onEnableGuard = input.onEnableGuard,
                    guardStuck = input.guardStuck,
                    onFixVpn = fixVpn,
                    onRequestHome = requestHome,
                )
                // Drawn below: the list is kept composed so that it opens without being built again.
                Screen.List -> Unit
                Screen.Settings -> settingsState.SaveableStateProvider(SETTINGS_STATE_KEY) {
                    SettingsPage(
                        mode = mode,
                        dnsEnabled = prefs.dnsEnabled,
                        dnsRunning = dnsRunning,
                        dnsReachable = dnsReachable,
                        lookupsBypass = (input.health as? ProtectionStatus.NeedsAttention)?.reasons.orEmpty()
                            .contains(Reason.LookupsBypassFilter),
                        showIcons = prefs.showIcons,
                        onShowIcons = { on -> AppPrefsStore.update { it.setShowIcons(on) } },
                        // Turning the filter on adds protection: free in both modes. Turning it off is on the
                        // Protection page only (PIN in Guardian mode, a day's wait in Self-lock mode).
                        onTurnOnDns = fixVpn,
                        onSupport = { enterScreen(Screen.Support) },
                        onHidden = { enterScreen(Screen.Hidden) },
                        onHelp = { enterScreen(Screen.Help) },
                        onLanguage = { languageOpen = true },
                        // Shown inside the app: the web page was empty, and a child phone may have no browser (P3).
                        onPrivacy = { enterScreen(Screen.Privacy) },
                        onProtection = input.onOpenProtection,
                        onCover = { enterScreen(Screen.Cover) },
                        onReplayTutorial = {
                            screen = Screen.Home
                            tutorialStep = 0
                        },
                        onBack = { screen = Screen.Home },
                    )
                }
                Screen.Privacy -> PrivacyPage(onBack = { screen = Screen.Settings })
                Screen.Cover -> com.ruwano.launcher.ui.launcher.CoverPage(onBack = { screen = Screen.Settings })
                Screen.Support -> SupportPage(
                    prefs = prefs,
                    nowMs = nowMs,
                    onStepAway = { m -> AppPrefsStore.update { it.startStepAway(m, System.currentTimeMillis()) } },
                    onStartCounter = { AppPrefsStore.update { it.startCounter(System.currentTimeMillis()) } },
                    onResetCounter = { AppPrefsStore.update { it.restartCounter(System.currentTimeMillis()) } },
                    onBack = { screen = Screen.Settings },
                    onJournal = { screen = Screen.Journal },
                    onReminder = { on ->
                        AppPrefsStore.update { it.setDailyReminder(on) }
                        com.ruwano.launcher.data.DailyReminderWorker.set(context, on)
                    },
                )
                Screen.Journal -> com.ruwano.launcher.ui.launcher.JournalPage(onBack = { screen = Screen.Support })
                Screen.Help -> HelpPage(onBack = { screen = Screen.Settings }, guardian = mode == Mode.Guardian)
                Screen.Hidden -> HiddenAppsPage(
                    apps = apps,
                    prefs = prefs,
                    onShow = { app -> com.ruwano.launcher.data.UnhideWaits.request(context, app.packageName) },
                    onBack = { screen = Screen.Settings },
                )
            }
            // The app list is built once, shortly after Home is shown, and then only shown or hidden. Building it
            // on every swipe up took 100-130 ms a time on a slow phone (owner's phone, 2026-11-16).
            if (listBuilt || screen == Screen.List) {
                AppListScreen(
                    apps = listed,
                    recent = recent,
                    loading = catalogLoading,
                    loadError = catalogLoadError,
                    onRetry = {},
                    mode = mode,
                    onOpenApp = ::open,
                    onLongPressApp = { menuApp = it },
                    onSettings = { enterScreen(Screen.Settings) },
                    onOpenProtection = input.onOpenProtection,
                    onClose = { if (screen == Screen.List) screen = Screen.Home },
                    visible = screen == Screen.List,
                )
            }
        }

        if (languageOpen) LanguageDialog(onDismiss = { languageOpen = false })

        menuApp?.let { app ->
            val homeOrder = favorites.map { it.packageName }
            AppMenuDialog(
                app = app,
                isFavorite = app.packageName in prefs.favorites,
                favoritesFull = prefs.favorites.size >= AppPrefs.MAX_FAVORITES,
                canMoveUp = homeOrder.indexOf(app.packageName) > 0,
                onMoveUp = {
                    AppPrefsStore.update { it.moveFavoriteUp(app.packageName, homeOrder) }
                    menuApp = null
                },
                guardian = mode == Mode.Guardian,
                canUninstall = remember(app.packageName) { canUninstall(context, app.packageName) },
                onGuardianOptions = {
                    menuApp = null
                    input.onAppOptions(app.packageName)
                },
                limitMin = prefs.limitFor(app.packageName, nowMs),
                limitWaiting = prefs.waitingLimit(app.packageName, nowMs),
                limitsWait = mode == Mode.SelfLock,
                onLimit = { m ->
                    // Self-lock: a longer limit, or none, starts tomorrow (asymmetric locking). Test mode: at once (X-01).
                    val now = System.currentTimeMillis()
                    val instant = com.ruwano.launcher.core.FrictionPolicy.of(com.ruwano.launcher.core.Change.Loosen, mode) ==
                        com.ruwano.launcher.core.Friction.Instant
                    AppPrefsStore.update {
                        it.setDailyLimit(
                            app.packageName, m, immediate = instant, nowMs = now,
                            effectiveAtMs = com.ruwano.launcher.data.UsageToday.nextMidnight(now),
                        )
                    }
                    menuApp = null
                },
                onFavorite = {
                    AppPrefsStore.update { it.toggleFavorite(app.packageName) }
                    menuApp = null
                },
                onPause = { d ->
                    AppPrefsStore.update { it.pause(app.packageName, d, System.currentTimeMillis()) }
                    menuApp = null
                },
                onHide = {
                    AppPrefsStore.update { it.hide(app.packageName) }
                    menuApp = null
                },
                onUninstall = {
                    menuApp = null
                    startSafely(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)))
                },
                onInfo = {
                    menuApp = null
                    startSafely(
                        context,
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)),
                    )
                },
                onDismiss = { menuApp = null },
            )
        }
        input.unlockedApp?.let { pkg ->
            val app = apps.firstOrNull { it.packageName == pkg }
            if (app == null) {
                // Removed meanwhile (for example just uninstalled): nothing left to show.
                LaunchedEffect(pkg) { input.onAppOptionsDone() }
            } else {
                com.ruwano.launcher.ui.launcher.GuardianAppOptionsDialog(
                    app = app,
                    limitMin = prefs.limitFor(app.packageName, nowMs),
                    canUninstall = remember(app.packageName) { canUninstall(context, app.packageName) },
                    onPause = { d ->
                        AppPrefsStore.update { it.pause(app.packageName, d, System.currentTimeMillis()) }
                        input.onAppOptionsDone()
                    },
                    // The guardian's limits apply at once, as on the Approved apps page.
                    onLimit = { m ->
                        AppPrefsStore.update { it.setDailyLimit(app.packageName, m, immediate = true, nowMs = System.currentTimeMillis()) }
                        input.onAppOptionsDone()
                    },
                    onRemoveFromChild = {
                        AppPrefsStore.update { it.setAllowed(app.packageName, false).copy(favorites = it.favorites - app.packageName) }
                        input.onAppOptionsDone()
                    },
                    onUninstall = {
                        input.onAppOptionsDone()
                        startSafely(context, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)))
                    },
                    onInfo = {
                        input.onAppOptionsDone()
                        startSafely(
                            context,
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)),
                        )
                    },
                    onDismiss = input.onAppOptionsDone,
                )
            }
        }
        pausedApp?.let { app ->
            PausedCover(
                app = app,
                untilMs = prefs.pausedUntil(app.packageName, nowMs) ?: nowMs,
                nowMs = nowMs,
                guardian = mode == Mode.Guardian,
                onAskParent = {
                    pausedApp = null
                    input.onOpenProtection()
                },
            ) { pausedApp = null }
        }
        if (gateNotice) GateClosedDialog { gateNotice = false }
        if (tutorialStep >= 0 && screen == Screen.Home) {
            TutorialDialog(
                step = tutorialStep,
                guardian = mode == Mode.Guardian,
                onNext = {
                    if (tutorialStep >= TUTORIAL_LAST_STEP) {
                        Onboarding.setTutorialDone(context)
                        tutorialStep = -1
                    } else {
                        tutorialStep++
                    }
                },
                onSkip = {
                    Onboarding.setTutorialDone(context)
                    tutorialStep = -1
                },
            )
        }
    }
}

private fun startSafely(context: Context, intent: Intent, missing: Int? = null) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        // Not the error itself: its message can name the app (package:...).
        Log.w(TAG, "No activity for ${intent.action}: ${e.javaClass.simpleName}")
        // A tap that does nothing looks broken (phone test: no clock app answered SHOW_ALARMS). Say why.
        if (missing != null) android.widget.Toast.makeText(context, missing, android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** Apps that came with the phone cannot be uninstalled; the menu does not offer what Android would refuse. */
private fun canUninstall(context: Context, pkg: String): Boolean = try {
    val flags = context.packageManager.getApplicationInfo(pkg, 0).flags
    pkg != context.packageName && flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0
} catch (expected: android.content.pm.PackageManager.NameNotFoundException) {
    false
}

private fun openDialer(context: Context) = startSafely(context, Intent(Intent.ACTION_DIAL))

private fun openCamera(context: Context) = startSafely(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

private fun openAlarms(context: Context) = startSafely(context, Intent(AlarmClock.ACTION_SHOW_ALARMS), R.string.no_clock_app)

private fun openCalendar(context: Context) =
    startSafely(
        context,
        Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR),
        R.string.no_calendar_app,
    )

/**
 * G-01: the language is chosen here, not on Android's page for the whole phone. Each language is named in its own
 * script. It applies at once; changing how Ruwano reads needs no PIN.
 */
@Composable
private fun LanguageDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = remember { com.ruwano.launcher.data.AppLanguage.current(context) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.language_title), color = RuwanoWhite) },
        text = {
            Column {
                com.ruwano.launcher.data.AppLanguage.CHOICES.forEach { tag ->
                    val label = when (tag) {
                        null -> stringResource(R.string.language_system)
                        "ar" -> "العربية"
                        else -> "English"
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(selected = tag == current, role = androidx.compose.ui.semantics.Role.RadioButton) {
                                onDismiss()
                                if (tag != current && com.ruwano.launcher.data.AppLanguage.set(context, tag)) {
                                    (context as? android.app.Activity)?.recreate()
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = tag == current, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge, color = RuwanoWhite)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = RuwanoWhite) }
        },
        containerColor = com.ruwano.launcher.ui.RuwanoSurface,
    )
}

/** Index of the last tutorial card (three cards: the ring and the side letters are gone). */
private const val TUTORIAL_LAST_STEP = 2

@Composable
internal fun HomeScreen(
    nowMs: Long,
    showHomeNotice: Boolean,
    removal: RemovalStatus,
    health: ProtectionStatus,
    favorites: List<AppInfo>,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenList: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProtection: () -> Unit,
    onOpenFinish: () -> Unit,
    onKeepProtection: () -> Unit,
    guard: UninstallGuard,
    newAppsWaiting: Boolean,
    onEnableGuard: () -> Unit,
    guardStuck: Boolean,
    onFixVpn: () -> Unit,
    onRequestHome: () -> Unit,
) {
    val context = LocalContext.current
    val locale = Locale.getDefault()
    val timeFormat = remember(locale) { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale) }
    // Short and in each locale's own order and words: weekday, day and month, no year ("Mon, Nov 16").
    val dateFormat = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
    }
    val (time, date) = remember(nowMs, timeFormat, dateFormat) {
        val now = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), ZoneId.systemDefault())
        now.format(timeFormat) to now.format(dateFormat)
    }

    var dragAccumulated by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val openAtEnd = with(density) { SWIPE_OPEN_END.toPx() }
    val openAtOnce = with(density) { SWIPE_OPEN_AT_ONCE.toPx() }
    // The clock and favorites scroll when they do not fit (a large font, eight favorites, banners). A swipe up
    // that has nothing left to scroll opens the app list, as a swipe anywhere else on the page does.
    // Kept for the page's life (a new one mid-swipe would start counting again); it calls the newest onOpenList.
    val openList by rememberUpdatedState(onOpenList)
    val upToList = remember(openAtEnd, openAtOnce) { SwipeUpToList(openAtEnd, openAtOnce) { openList() } }
    // The page sits inside the system bars, but its glow starts behind the status bar: drawn from the page's top
    // only, it ended in a hard line under the bar (phone test of the Nocturne build).
    val barTop = WindowInsets.statusBars.getTop(density).toFloat()
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

    Column(
        Modifier
            .fillMaxSize()
            // A faint violet glow from the top corner on the clock's far side: depth without a picture behind the text.
            .drawBehind {
                val top = -barTop
                drawRect(
                    Brush.radialGradient(
                        listOf(RuwanoBrand.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(if (rtl) size.width * 0.1f else size.width * 0.9f, top),
                        radius = size.width * 1.1f,
                    ),
                    topLeft = Offset(0f, top),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height - top),
                )
            }
            // H-04: a long press on any empty spot opens Settings. The clock, date and apps take their own presses.
            .pointerInput(Unit) { detectTapGestures(onLongPress = { onOpenSettings() }) }
            .pointerInput(openAtEnd, openAtOnce) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccumulated = 0f },
                    onDragEnd = {
                        if (dragAccumulated < -openAtEnd) onOpenList()
                        dragAccumulated = 0f
                    },
                    onDragCancel = { dragAccumulated = 0f },
                ) { _, dragAmount ->
                    dragAccumulated += dragAmount
                    if (dragAccumulated < -openAtOnce) {
                        dragAccumulated = 0f
                        onOpenList()
                    }
                }
            }
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Main content: clock, date, favorites with app icons. Nothing sits beside the clock: the status
        // ring that used to be there was pushed off the edge by the date and covered its last digits
        // (user test 2, P5). What needs attention is said in words at the bottom of the page instead.
        Column(Modifier.weight(1f).nestedScroll(upToList).verticalScroll(rememberScrollState())) {
            val settingsLabel = stringResource(R.string.a11y_open_settings)
            val alarmsLabel = stringResource(R.string.a11y_open_alarms)
            val calendarLabel = stringResource(R.string.a11y_open_calendar)
            // TalkBack takes one-finger swipes for itself, so swiping up cannot open the app list. The same
            // action sits on the clock and on every favorite, in TalkBack's actions menu.
            val allAppsLabel = stringResource(R.string.a11y_all_apps)
            val allAppsAction = remember(allAppsLabel, settingsLabel) {
                listOf(
                    CustomAccessibilityAction(allAppsLabel) { openList(); true },
                    CustomAccessibilityAction(settingsLabel) { onOpenSettings(); true },
                )
            }
            val openLabel = stringResource(R.string.a11y_open_app)
            val optionsLabel = stringResource(R.string.a11y_app_options)
            Spacer(Modifier.height(20.dp))
            // The state of protection in words, from the real health check (never "on" without one).
            // Home stays clean (owner's choice): the line shows only when something needs a look, never "on".
            if (health is ProtectionStatus.NeedsAttention) StatusChip(health, onOpenProtection)
            // H-03: the clock opens the clock app, the date opens the calendar. Neither opens settings.
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
            ) {
                var clockScale by remember { mutableFloatStateOf(1f) }
                Text(
                    clockText(time, clockScale),
                    style = MaterialTheme.typography.displayLarge,
                    color = RuwanoWhite,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .semantics {
                            onClick(label = alarmsLabel) { openAlarms(context); true }
                            customActions = allAppsAction
                        }
                        .pointerInput(Unit) { detectTapGestures(onTap = { openAlarms(context) }, onLongPress = { onOpenSettings() }) },
                    onTextLayout = { result ->
                        if (result.didOverflowWidth && clockScale > MIN_CLOCK_SCALE) {
                            clockScale = (clockScale - 0.1f).coerceAtLeast(MIN_CLOCK_SCALE)
                        }
                    },
                )
                Text(
                    date,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Normal),
                    color = RuwanoLightGray,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .semantics { onClick(label = calendarLabel) { openCalendar(context); true } }
                        .pointerInput(Unit) { detectTapGestures(onTap = { openCalendar(context) }, onLongPress = { onOpenSettings() }) },
                )
            }
            Spacer(Modifier.height(40.dp))
            favorites.forEach { app ->
                // Name first; its icon only when "Show app icons" is on. Same size as the app list.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .combinedClickable(
                            onClickLabel = openLabel,
                            onLongClickLabel = optionsLabel,
                            onClick = { onOpenApp(app) },
                            onLongClick = { onLongPressApp(app) },
                        )
                        .semantics { customActions = allAppsAction }
                        .padding(vertical = 9.dp),
                ) {
                    AppIcon(app.packageName)
                    Text(app.label, style = HomeAppStyle, color = RuwanoWhite)
                }
            }
        }

        // Pinned bottom: what needs attention, then the way to every app.
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            // The website filter was switched on but is not running (stopped, replaced, or its permission taken away).
            val dnsDown = (health as? ProtectionStatus.NeedsAttention)?.reasons.orEmpty().any {
                it == Reason.VpnStopped || it == Reason.VpnRevoked || it == Reason.VpnNotConsented
            }
            Banner(
                removal, showHomeNotice, guard, newAppsWaiting, dnsDown, guardStuck,
                onOpenProtection, onOpenFinish, onEnableGuard, onRequestHome, onFixVpn,
            )
            if (removal is RemovalStatus.Counting) {
                // Right under the countdown: taking it back needs nothing, so a weak moment is easy to undo.
                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.keep_protection), onKeepProtection)
            }
            // No handle (owner's choice): swiping up opens every app; TalkBack has the action on the clock.
        }
    }
}

/**
 * The protection state in words, from [ProtectionStatus] (a real check), and the way into Protection. A line, not a
 * pill: the pill's fill barely showed on the glow and its dot sat inset from the clock's edge (phone test of the
 * Nocturne build). The dot lines up with the date; the touch area reaches past it so the line stays easy to tap.
 */
@Composable
private fun StatusChip(health: ProtectionStatus, onClick: () -> Unit) {
    val (color, text) = when (health) {
        ProtectionStatus.Active -> RuwanoGood to R.string.home_status_on
        ProtectionStatus.Checking -> RuwanoAmber to R.string.home_status_checking
        is ProtectionStatus.NeedsAttention -> RuwanoCoral to R.string.home_status_attention
    }
    Row(
        Modifier
            .offset(x = (-STATUS_TOUCH_PAD + 4.dp))
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = STATUS_TOUCH_PAD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(color)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(text), style = MaterialTheme.typography.labelLarge, color = RuwanoLightGray)
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = RuwanoMuted,
            modifier = Modifier.padding(start = 2.dp).size(18.dp),
        )
    }
}

private val STATUS_TOUCH_PAD = 12.dp

@Composable
private fun Banner(
    removal: RemovalStatus,
    showHomeNotice: Boolean,
    guard: UninstallGuard,
    newAppsWaiting: Boolean,
    dnsDown: Boolean,
    guardStuck: Boolean,
    onOpenProtection: () -> Unit,
    onOpenFinish: () -> Unit,
    onEnableGuard: () -> Unit,
    onRequestHome: () -> Unit,
    onFixVpn: () -> Unit,
) {
    val banners = buildList {
        if (newAppsWaiting) add(stringResource(R.string.banner_new_apps) to onOpenProtection)
        if (showHomeNotice) add(stringResource(R.string.home_notice) to onRequestHome)
        if (dnsDown) add(stringResource(R.string.banner_dns_down) to onFixVpn)
        if (guardStuck) add(stringResource(R.string.banner_guard_stuck) to onOpenProtection)
        if (guard == UninstallGuard.Off) add(stringResource(R.string.banner_guard_off) to onEnableGuard)
        when (removal) {
            RemovalStatus.NotStarted -> Unit
            is RemovalStatus.Counting -> {
                val t = RemainingTime.of(removal.remainingMs)
                add(stringResource(R.string.banner_counting, com.ruwano.launcher.ui.durationText(DurationParts.hoursMinutes(t))) to onOpenProtection)
            }
            RemovalStatus.Eligible -> add(stringResource(R.string.banner_eligible) to onOpenFinish)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        banners.forEach { (text, onClick) ->
            // A button for TalkBack, not a line of text that happens to react.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(RuwanoSurface)
                    .clickable(role = Role.Button, onClick = onClick)
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(RuwanoAmber)
                Spacer(Modifier.width(12.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = RuwanoWhite, modifier = Modifier.weight(1f))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = RuwanoMuted,
                    modifier = Modifier.padding(start = 8.dp).size(20.dp),
                )
            }
        }
    }
}

/** A favorite on Home: large, light and slightly tight, the launcher's signature line. */
private val HomeAppStyle = TextStyle(
    fontFamily = com.ruwano.launcher.ui.RuwanoFont,
    fontWeight = FontWeight.Light,
    fontSize = 27.sp,
    lineHeight = 34.sp,
    letterSpacing = (-0.3).sp,
)

/** The hours and minutes, in Latin or Arabic-Indic digits. */
private val CLOCK_DIGITS = Regex("[0-9\\u0660-\\u0669]+[:.][0-9\\u0660-\\u0669]+")

/**
 * The digits large, AM/PM small. Some languages put AM/PM before the time ("\uC624\uC804 10:30"), so the digits are
 * found, not taken as everything before the last space.
 */
private fun clockText(time: String, scale: Float = 1f): AnnotatedString = buildAnnotatedString {
    val digits = CLOCK_DIGITS.find(time)
    if (digits == null) {
        withStyle(SpanStyle(fontSize = 88.sp * scale)) { append(time) }
        return@buildAnnotatedString
    }
    val small = SpanStyle(fontSize = 22.sp * scale, fontWeight = FontWeight.Normal, letterSpacing = 0.sp)
    val before = time.substring(0, digits.range.first).trim()
    val after = time.substring(digits.range.last + 1).trim()
    if (before.isNotEmpty()) withStyle(small) { append("$before ") }
    withStyle(SpanStyle(fontSize = 88.sp * scale)) { append(digits.value) }
    if (after.isNotEmpty()) withStyle(small) { append(" $after") }
}

private const val MIN_CLOCK_SCALE = 0.6f

/** A swipe up this long opens the app list when the finger lifts... */
private val SWIPE_OPEN_END = 20.dp

/** ...and this long opens it while the finger is still moving. */
private val SWIPE_OPEN_AT_ONCE = 50.dp

/**
 * Home's content scrolls when it does not fit. What a swipe up leaves over once nothing is left to scroll opens the
 * app list, by the same distances as a swipe on the rest of the page. One swipe opens it once.
 */
private class SwipeUpToList(private val atEnd: Float, private val atOnce: Float, private val open: () -> Unit) : NestedScrollConnection {
    private var left = 0f
    private var opened = false

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y < 0f) {
            left += available.y
            if (!opened && left < -atOnce) {
                opened = true
                open()
            }
        }
        // Home does not stretch at its ends: what is left over is used here.
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (!opened && left < -atEnd) open()
        left = 0f
        opened = false
        return Velocity.Zero
    }
}

/**
 * The app list, while it is shown: a drag hides the keyboard (the rows under it can be reached), and a pull down
 * at the top of the list goes back Home. One pull closes it once.
 */
private class ListGestures(private val closeAt: Float, private val hideKeyboard: () -> Unit, private val close: () -> Unit) :
    NestedScrollConnection {
    private var pulled = 0f
    private var closed = false

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && available.y != 0f) hideKeyboard()
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (available.y <= 0f) {
            if (consumed.y != 0f) pulled = 0f
            return Offset.Zero
        }
        pulled += available.y
        if (!closed && pulled > closeAt) {
            closed = true
            close()
        }
        // Used here: left to the list, the pull would stretch it, and the stretch takes the rest of the pull.
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        pulled = 0f
        closed = false
        return Velocity.Zero
    }
}

/** A pull this long at the top of the app list goes back Home. */
private val PULL_TO_CLOSE = 96.dp

private fun openHomeSettings(context: Context) = startSafely(context, Intent(Settings.ACTION_HOME_SETTINGS))

@RequiresApi(29)
private fun homeRoleIntent(context: Context): Intent? {
    val roles = context.getSystemService(RoleManager::class.java) ?: return null
    if (!roles.isRoleAvailable(RoleManager.ROLE_HOME) || roles.isRoleHeld(RoleManager.ROLE_HOME)) return null
    return roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
}

@Composable
private fun rememberWallClock(): State<Long> {
    val context = LocalContext.current
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                now.longValue = System.currentTimeMillis()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { now.longValue = System.currentTimeMillis() }
    return now
}

@Composable
private fun rememberHomeRoleRequest(onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK && !AppRepository.isDefaultHome(context)) openHomeSettings(context)
        onResult()
    }
    return remember(context, launcher) {
        {
            val roleIntent = if (Build.VERSION.SDK_INT >= 29) homeRoleIntent(context) else null
            if (roleIntent != null) {
                try {
                    launcher.launch(roleIntent)
                } catch (e: ActivityNotFoundException) {
                    Log.w(TAG, "Home role dialog missing; opening Home settings", e)
                    openHomeSettings(context)
                }
            } else {
                openHomeSettings(context)
            }
        }
    }
}

@Composable
internal fun AppListScreen(
    apps: List<AppInfo>,
    recent: List<AppInfo>,
    loading: Boolean,
    loadError: Throwable?,
    onRetry: () -> Unit,
    mode: Mode,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onSettings: () -> Unit,
    onOpenProtection: () -> Unit,
    onClose: () -> Unit = {},
    visible: Boolean = true,
) {
    val context = LocalContext.current
    // Saveable: a rotation kept the list but emptied the search field.
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(query, apps) { AppListModel.search(apps, query) }
    val showRecent = query.isBlank() && recent.isNotEmpty()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val closeAt = with(LocalDensity.current) { PULL_TO_CLOSE.toPx() }
    val close by rememberUpdatedState(onClose)
    val gestures = remember(focus, closeAt) { ListGestures(closeAt, { focus.clearFocus() }) { close() } }
    // Hidden again: it opens next time as a new list did before (empty search, at the top, no keyboard).
    LaunchedEffect(visible) {
        if (!visible) {
            focus.clearFocus()
            query = ""
            listState.scrollToItem(0)
        }
    }

    // One column on the page margins (user test 2, P7): the search field and the Settings button share the
    // top row, and the list uses the full width and height below them. The side strip of letters is gone:
    // testers did not know what it was for, and search does the same job.
    Column(Modifier.fillMaxSize().shownWhen(visible).readingWidth().padding(horizontal = 20.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.search_apps), color = RuwanoMuted) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = RuwanoMuted) },
                textStyle = MaterialTheme.typography.bodyLarge,
                singleLine = true,
                // The keyboard's action key opens the first app found, so a search ends in one tap.
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (query.isNotBlank()) shown.firstOrNull()?.let(onOpenApp) }),
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = RuwanoSurfaceHigh,
                    unfocusedContainerColor = RuwanoSurface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = com.ruwano.launcher.ui.RuwanoAccent,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onSettings, modifier = Modifier.size(56.dp).clip(CircleShape).background(RuwanoSurface)) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.home_settings),
                    tint = RuwanoWhite,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        // Once rows have scrolled under the search row, a hairline marks the edge so they do not look cut off.
        val listScrolled by remember { androidx.compose.runtime.derivedStateOf { listState.canScrollBackward } }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (listScrolled) com.ruwano.launcher.ui.RuwanoHairline else Color.Transparent),
        )
        // App list. The bottom padding lets the last row scroll fully clear of the screen edge.
        LazyColumn(
            modifier = Modifier.weight(1f).nestedScroll(gestures),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            if (showRecent) {
                item(key = "recent-title") {
                    Text(
                        stringResource(R.string.recent_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = RuwanoAccent,
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                    )
                }
                items(recent, key = { "recent-" + it.packageName }, contentType = { "app" }) { app ->
                    AppRow(app, onOpenApp, onLongPressApp)
                }
                item(key = "recent-gap") {
                    Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(1.dp).background(com.ruwano.launcher.ui.RuwanoHairline))
                }
            }
            items(shown, key = { it.packageName }, contentType = { "app" }) { app ->
                AppRow(app, onOpenApp, onLongPressApp)
            }
            if (shown.isEmpty()) {
                item(key = "empty") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when {
                            loading -> {
                                CircularProgressIndicator(modifier = Modifier.height(24.dp))
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.loading_apps),
                                    color = RuwanoLightGray,
                                    fontSize = 16.sp,
                                )
                            }
                            loadError != null -> {
                                // Visual only: the message below says it in words (DESIGN.md: marks hidden from TalkBack).
                                Text(
                                    "\u26A0",
                                    color = RuwanoCoral,
                                    fontSize = 24.sp,
                                    modifier = Modifier.size(24.dp).clearAndSetSemantics {},
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    stringResource(R.string.apps_load_failed),
                                    color = RuwanoCoral,
                                    fontSize = 16.sp,
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { AppCatalog.refresh(context); onRetry() },
                                    colors = ruwanoAccentButtonColors(),
                                ) {
                                    Text(stringResource(R.string.retry))
                                }
                            }
                            // The guardian's hint is for a list with nothing approved. A search that finds
                            // nothing (phone test, 0.6.9) says only that, on the child's phone too.
                            mode == Mode.Guardian && query.isBlank() -> {
                                Text(
                                    stringResource(R.string.no_apps_found),
                                    color = com.ruwano.launcher.ui.RuwanoMuted,
                                    fontSize = 16.sp,
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    stringResource(R.string.approved_hint),
                                    fontSize = 14.sp,
                                    color = RuwanoLightGray,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = onOpenProtection,
                                    colors = ruwanoAccentButtonColors(),
                                ) {
                                    Text(stringResource(R.string.protection_approved))
                                }
                            }
                            else -> Text(
                                stringResource(R.string.no_apps_found),
                                color = com.ruwano.launcher.ui.RuwanoMuted,
                                fontSize = 16.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, onOpen: (AppInfo) -> Unit, onLongPress: (AppInfo) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClickLabel = stringResource(R.string.a11y_open_app),
                onLongClickLabel = stringResource(R.string.a11y_app_options),
                onClick = { onOpen(app) },
                onLongClick = { onLongPress(app) },
            )
            // No side inset: names (or icons) start on the search field's edge, one column down the page.
            .padding(vertical = 10.dp),
    ) {
        AppIcon(app.packageName)
        Text(app.label, style = ListAppStyle, color = RuwanoWhite)
    }
}

/** A row of the app list: a little smaller than Home, so more apps fit on a screen. */
private val ListAppStyle = TextStyle(
    fontFamily = com.ruwano.launcher.ui.RuwanoFont,
    fontWeight = FontWeight.Normal,
    fontSize = 21.sp,
    lineHeight = 28.sp,
    letterSpacing = (-0.1).sp,
)

/** How long after Home appears the app list is built in the background (Home is drawn first). */
private const val LIST_PREBUILD_MS = 600L

/**
 * Measured always, placed only when [visible]: a hidden screen stays composed (so it shows at once) but is not
 * drawn, cannot be touched and is not read by TalkBack.
 */
private fun Modifier.shownWhen(visible: Boolean): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) { if (visible) placeable.place(0, 0) }
    },
)
