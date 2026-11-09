@file:OptIn(ExperimentalFoundationApi::class)

package com.ruwano.launcher

import android.app.Activity
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.util.Log
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import com.ruwano.launcher.core.AppVisibility
import com.ruwano.launcher.core.Decision
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.RemainingTime
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.TAG
import com.ruwano.launcher.data.Onboarding
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.VpnController
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.launcher.AppMenuDialog
import com.ruwano.launcher.ui.launcher.GateClosedDialog
import com.ruwano.launcher.ui.launcher.HelpPage
import com.ruwano.launcher.ui.launcher.HiddenAppsPage
import com.ruwano.launcher.ui.launcher.PausedDialog
import com.ruwano.launcher.ui.launcher.ReadyItem
import com.ruwano.launcher.ui.launcher.ReadyPage
import com.ruwano.launcher.ui.launcher.TutorialDialog
import com.ruwano.launcher.ui.launcher.VpnDisclosureDialog
import com.ruwano.launcher.ui.launcher.ProtectionRing
import com.ruwano.launcher.ui.launcher.SettingsPage
import com.ruwano.launcher.ui.launcher.StatusPage
import com.ruwano.launcher.ui.launcher.StepAwayPage
import com.ruwano.launcher.ui.launcher.SupportPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val SWIPE_UP_DISTANCE = 64.dp // estimated; tune on a real device

private enum class Screen { Home, List, Settings, Support, Help, Hidden, Status, Ready }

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
    val onOpenProtection: () -> Unit,
    val onOpenFinish: () -> Unit,
    val onEnableGuard: () -> Unit,
    /** The person may have changed the default Home app: re-run the system checks now. */
    val onDefaultsChanged: () -> Unit,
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
    var screen by remember { mutableStateOf(Screen.Home) }
    var isHome by remember { mutableStateOf(true) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    var pausedApp by remember { mutableStateOf<AppInfo?>(null) }
    var gateNotice by remember { mutableStateOf(false) }
    var tutorialStep by remember { mutableIntStateOf(if (Onboarding.tutorialDone(context)) -1 else 0) }
    var isBrowser by remember { mutableStateOf(false) }
    var defaultsCheck by remember { mutableIntStateOf(0) }
    val prefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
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
    // First launch: everything already installed counts as seen. Afterwards drop entries for removed apps.
    LaunchedEffect(apps) {
        if (apps.isEmpty()) return@LaunchedEffect
        val installed = apps.map { it.packageName }.toSet()
        AppPrefsStore.update { p ->
            val seeded = if (p.seen.isEmpty()) p.markSeen(installed) else p
            seeded.prune(installed, System.currentTimeMillis())
        }
    }
    LaunchedEffect(homeSignal) {
        screen = Screen.Home
        menuApp = null
    }
    // Re-check on every Home press and every screen change: the person may have just changed the default.
    LaunchedEffect(homeSignal, screen, defaultsCheck) {
        isHome = withContext(Dispatchers.IO) { AppRepository.isDefaultHome(context) }
        isBrowser = withContext(Dispatchers.IO) { AppRepository.isDefaultBrowser(context) }
    }
    // The Ready screen opens once, right after setup.
    LaunchedEffect(Unit) {
        if (!Onboarding.readyDone(context)) screen = Screen.Ready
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
        when (AppVisibility.decide(app, prefs, mode, input.gateHealthy, System.currentTimeMillis())) {
            Decision.Open -> {
                AppPrefsStore.update { it.markSeen(listOf(app.packageName)) }
                AppRepository.launch(context, app)
            }
            Decision.ShowPause -> pausedApp = app
            Decision.GateClosed -> gateNotice = true
            Decision.Hidden -> Unit
        }
    }

    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        VpnController.start(context)
    }
    var showVpnDisclosure by remember { mutableStateOf(false) }
    val fixVpn = { showVpnDisclosure = true }
    val proceedVpn = {
        showVpnDisclosure = false
        val consent = VpnService.prepare(context)
        if (consent == null) VpnController.start(context) else vpnLauncher.launch(consent)
    }

    BackHandler(enabled = screen != Screen.Home) {
        screen = when (screen) {
            Screen.Status, Screen.Support, Screen.Help, Screen.Hidden -> Screen.Settings
            else -> Screen.Home
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        if (prefs.stepAwayActive(nowMs)) {
            StepAwayPage(
                untilMs = prefs.stepAwayUntil ?: nowMs,
                nowMs = nowMs,
                onPhone = { openDialer(context) },
                onCamera = { openCamera(context) },
            )
        } else {
            when (screen) {
                Screen.Ready -> ReadyPage(
                    items = listOfNotNull(
                        ReadyItem(R.string.ready_item_home, isHome, requestHome),
                        ReadyItem(R.string.ready_item_dns, input.health !is ProtectionStatus.NeedsAttention && input.gateHealthy) { fixVpn() },
                        ReadyItem(R.string.ready_item_uninstall, input.guard != UninstallGuard.Off, input.onEnableGuard),
                        ReadyItem(R.string.ready_item_browser, isBrowser) { openDefaultApps(context) },
                        if (mode == Mode.Guardian) {
                            ReadyItem(R.string.protection_approved, prefs.allowed.isNotEmpty(), input.onOpenProtection)
                        } else null,
                    ),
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
                    onOpenList = { screen = Screen.List },
                    onOpenProtection = input.onOpenProtection,
                    onOpenFinish = input.onOpenFinish,
                    guard = input.guard,
                    onEnableGuard = input.onEnableGuard,
                    onStatus = { screen = Screen.Status },
                    onSettings = { screen = Screen.Settings },
                    onRequestHome = requestHome,
                )
                Screen.List -> AppListScreen(
                    apps = listed,
                    recent = recent,
                    mode = mode,
                    onOpenApp = ::open,
                    onLongPressApp = { menuApp = it },
                    onSettings = { screen = Screen.Settings },
                )
                Screen.Settings -> SettingsPage(
                    mode = mode,
                    onStatus = { screen = Screen.Status },
                    onSupport = { screen = Screen.Support },
                    onHidden = { screen = Screen.Hidden },
                    onHelp = { screen = Screen.Help },
                    onLanguage = { openLanguage(context) },
                    onProtection = input.onOpenProtection,
                    onBrowser = { openBrowser(context) },
                    onDefaultBrowser = { openDefaultApps(context) },
                    onReplayTutorial = {
                        screen = Screen.Home
                        tutorialStep = 0
                    },
                    onBack = { screen = Screen.Home },
                )
                Screen.Status -> StatusPage(
                    status = input.health,
                    onFixHome = requestHome,
                    onFixVpn = fixVpn,
                    onFixPin = input.onOpenProtection,
                    onBack = { screen = Screen.Settings },
                )
                Screen.Support -> SupportPage(
                    prefs = prefs,
                    nowMs = nowMs,
                    onStepAway = { m -> AppPrefsStore.update { it.startStepAway(m, System.currentTimeMillis()) } },
                    onStartCounter = { AppPrefsStore.update { it.startCounter(System.currentTimeMillis()) } },
                    onResetCounter = { AppPrefsStore.update { it.resetCounter() } },
                    onBack = { screen = Screen.Settings },
                )
                Screen.Help -> HelpPage(onBack = { screen = Screen.Settings })
                Screen.Hidden -> HiddenAppsPage(
                    apps = apps,
                    prefs = prefs,
                    onShow = { app -> AppPrefsStore.update { it.unhide(app.packageName) } },
                    onBack = { screen = Screen.Settings },
                )
            }
        }

        menuApp?.let { app ->
            AppMenuDialog(
                app = app,
                isFavorite = app.packageName in prefs.favorites,
                guardian = mode == Mode.Guardian,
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
        pausedApp?.let { app ->
            PausedDialog(app, prefs.pausedUntil(app.packageName, nowMs) ?: nowMs) { pausedApp = null }
        }
        if (gateNotice) GateClosedDialog { gateNotice = false }
        if (showVpnDisclosure) {
            VpnDisclosureDialog(onContinue = proceedVpn, onDismiss = { showVpnDisclosure = false })
        }
        if (tutorialStep >= 0 && screen == Screen.Home) {
            TutorialDialog(
                step = tutorialStep,
                onNext = {
                    if (tutorialStep >= 3) {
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

private fun startSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        // Nothing on this device handles it; the screen stays as it is.
        Log.w(TAG, "No activity for ${intent.action}", e)
    }
}

private fun openDialer(context: Context) = startSafely(context, Intent(Intent.ACTION_DIAL))

private fun openCamera(context: Context) = startSafely(context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))

private fun openBrowser(context: Context) = startSafely(context, Intent(context, BrowserActivity::class.java))

private fun openDefaultApps(context: Context) =
    startSafely(context, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))

private fun openAlarms(context: Context) = startSafely(context, Intent(AlarmClock.ACTION_SHOW_ALARMS))

private fun openLanguage(context: Context) {
    val newApi = android.os.Build.VERSION.SDK_INT >= 33
    val intent = Intent(if (newApi) Settings.ACTION_APP_LOCALE_SETTINGS else Settings.ACTION_LOCALE_SETTINGS)
    if (newApi) intent.data = Uri.fromParts("package", context.packageName, null)
    startSafely(context, intent)
}

@Composable
private fun HomeScreen(
    nowMs: Long,
    showHomeNotice: Boolean,
    removal: RemovalStatus,
    health: ProtectionStatus,
    favorites: List<AppInfo>,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenList: () -> Unit,
    onOpenProtection: () -> Unit,
    onOpenFinish: () -> Unit,
    guard: UninstallGuard,
    onEnableGuard: () -> Unit,
    onStatus: () -> Unit,
    onSettings: () -> Unit,
    onRequestHome: () -> Unit,
) {
    val context = LocalContext.current
    val now = remember(nowMs) { LocalDateTime.ofInstant(Instant.ofEpochMilli(nowMs), ZoneId.systemDefault()) }
    val locale = Locale.getDefault()
    val time = now.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    val date = now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))

    val thresholdPx = with(LocalDensity.current) { SWIPE_UP_DISTANCE.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember(thresholdPx) {
        object : NestedScrollConnection {
            var accumulated = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f) {
                    accumulated += available.y
                    if (accumulated < -thresholdPx) {
                        accumulated = 0f
                        onOpenList()
                    }
                } else if (available.y > 0f) {
                    accumulated = 0f
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y < 0f) {
                    accumulated += available.y
                    if (accumulated < -thresholdPx) {
                        accumulated = 0f
                        onOpenList()
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                accumulated = 0f
                if (available.y < -300f) {
                    onOpenList()
                }
                return Velocity.Zero
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .nestedScroll(nestedScrollConnection)
            .pointerInput(thresholdPx) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = { if (drag < -thresholdPx) onOpenList() },
                    onDragCancel = { if (drag < -thresholdPx) onOpenList() },
                ) { _, dy -> drag += dy }
            }
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Main scrollable content: clock, date, ring, favorites
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            // Tap the clock: alarms. Long-press: Protection (Guardian mode asks for the PIN first).
            val protectionLabel = stringResource(R.string.open_protection)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 46.dp)) {
                Column(
                    Modifier
                        .semantics { onLongClick(label = protectionLabel) { onOpenProtection(); true } }
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { openAlarms(context) }, onLongPress = { onOpenProtection() })
                        },
                ) {
                    // Shrinks only as far as needed to stay on one line, so a large system font
                    // scale (accessibility setting) never clips the AM/PM marker off-screen.
                    var clockScale by remember { mutableFloatStateOf(1f) }
                    Text(
                        clockText(time, clockScale),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        onTextLayout = { result ->
                            if (result.didOverflowWidth && clockScale > MIN_CLOCK_SCALE) {
                                clockScale = (clockScale - 0.1f).coerceAtLeast(MIN_CLOCK_SCALE)
                            }
                        },
                    )
                    Text(date, fontSize = 20.sp, color = Color.Gray)
                }
                ProtectionRing(health, onStatus)
            }
            Spacer(Modifier.height(40.dp))
            favorites.forEach { app ->
                Text(
                    app.label,
                    fontSize = 26.sp,
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onOpenApp(app) }, onLongClick = { onLongPressApp(app) })
                        .padding(vertical = 10.dp),
                )
            }
        }
        // Pinned bottom: banners + phone/camera icons
        Column(Modifier.fillMaxWidth()) {
            Banner(removal, showHomeNotice, guard, onOpenProtection, onOpenFinish, onEnableGuard, onRequestHome)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { openDialer(context) }) {
                    Icon(
                        Icons.Outlined.Call,
                        contentDescription = stringResource(R.string.home_phone),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                IconButton(onClick = { openCamera(context) }) {
                    Icon(
                        Icons.Outlined.CameraAlt,
                        contentDescription = stringResource(R.string.home_camera),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Banner(
    removal: RemovalStatus,
    showHomeNotice: Boolean,
    guard: UninstallGuard,
    onOpenProtection: () -> Unit,
    onOpenFinish: () -> Unit,
    onEnableGuard: () -> Unit,
    onRequestHome: () -> Unit,
) {
    // Ordered by what the user should act on first: Ruwano not being the home screen or the
    // uninstall guard being off are real, present protection gaps; a removal countdown the user
    // started themselves is the least urgent of the three. Only the most urgent visible banner is
    // sized up (never a new color: see The No-Weight Rule) so a stack never reads as equally loud.
    val banners = buildList {
        if (showHomeNotice) add(stringResource(R.string.home_notice) to onRequestHome)
        if (guard == UninstallGuard.Off) add(stringResource(R.string.banner_guard_off) to onEnableGuard)
        when (removal) {
            RemovalStatus.NotStarted -> Unit
            is RemovalStatus.Counting -> {
                val t = RemainingTime.of(removal.remainingMs)
                add(stringResource(R.string.banner_counting, t.hours, t.minutes) to onOpenProtection)
            }
            RemovalStatus.Eligible -> add(stringResource(R.string.banner_eligible) to onOpenFinish)
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        banners.forEachIndexed { index, (text, onClick) ->
            Text(
                text,
                color = RuwanoAmber,
                fontSize = if (index == 0) 16.sp else 15.sp,
                modifier = Modifier.clickable(onClick = onClick).padding(12.dp),
            )
        }
    }
}

/**
 * Big digits, small AM/PM marker, on one line. A 12-hour time such as "10:10 PM" at one large size is wider
 * than a phone screen and wrapped onto two overlapping lines. 24-hour times have no marker and stay large.
 */
private fun clockText(time: String, scale: Float = 1f): AnnotatedString = buildAnnotatedString {
    val split = time.indexOfLast { it == ' ' || it == '\u00A0' || it == '\u202F' }
    if (split > 0) {
        withStyle(SpanStyle(fontSize = 72.sp * scale)) { append(time.substring(0, split)) }
        withStyle(SpanStyle(fontSize = 24.sp * scale)) {
            append(" ")
            append(time.substring(split + 1))
        }
    } else {
        withStyle(SpanStyle(fontSize = 72.sp * scale)) { append(time) }
    }
}

/** The clock never shrinks past this fraction of its base size, even on an overflowing line. */
private const val MIN_CLOCK_SCALE = 0.6f

private fun openHomeSettings(context: Context) = startSafely(context, Intent(Settings.ACTION_HOME_SETTINGS))

/** The Home role request (Android 10+), or null when the role is unavailable or already held. */
@RequiresApi(29)
private fun homeRoleIntent(context: Context): Intent? {
    val roles = context.getSystemService(RoleManager::class.java) ?: return null
    if (!roles.isRoleAvailable(RoleManager.ROLE_HOME) || roles.isRoleHeld(RoleManager.ROLE_HOME)) return null
    return roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
}

/** Current wall time, updated by the system minute tick, time and time-zone changes, and on every app start. */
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

/**
 * Asks to become the default Home app. Android 10+ uses the Home role dialog (one tap, no hunting in settings);
 * older versions, or a role that is unavailable or was refused, fall back to the Home settings screen.
 * [onResult] runs when the person comes back, so the caller can check again.
 */
@Composable
private fun rememberHomeRoleRequest(onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // After "don't ask again" the dialog closes at once with RESULT_CANCELED: open the settings screen
        // instead, so the tap is never a dead end.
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
private fun AppListScreen(
    apps: List<AppInfo>,
    recent: List<AppInfo>,
    mode: Mode,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val shown = remember(query, apps) { AppListModel.search(apps, query) }
    val letters = remember(apps) { AppListModel.scrollerLetters(apps) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showRecent = query.isBlank() && recent.isNotEmpty()

    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 0.dp)) {
        // Search bar at the top
        TextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.search_apps)) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF111111),
                unfocusedContainerColor = Color(0xFF111111),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp, end = 16.dp),
        )

        // App list with alphabet scroller on the side
        Row(Modifier.weight(1f)) {
            // App list takes available space
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
            ) {
                if (showRecent) {
                    item(key = "recent-title") {
                        Text(
                            stringResource(R.string.recent_title),
                            fontSize = 14.sp,
                            color = RuwanoAccent,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                    }
                    items(recent, key = { "recent-" + it.packageName }) { app -> AppRow(app, onOpenApp, onLongPressApp) }
                    item(key = "recent-gap") { Text("", modifier = Modifier.padding(6.dp)) }
                }
                items(shown, key = { it.packageName }) { app -> AppRow(app, onOpenApp, onLongPressApp) }
                if (shown.isEmpty()) {
                    item(key = "empty") {
                        Column {
                            Text(stringResource(R.string.no_apps_found), color = Color.Gray, modifier = Modifier.padding(top = 20.dp))
                            if (mode == Mode.Guardian && apps.isEmpty()) {
                                Text(
                                    stringResource(R.string.approved_hint),
                                    fontSize = 14.sp,
                                    color = Color.Gray,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Alphabet scroller on the right edge
            if (letters.isNotEmpty() && query.isBlank()) {
                Column(
                    Modifier
                        .width(32.dp)
                        .fillMaxHeight()
                        .padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    letters.forEach { letter ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clickable {
                                    val offset = if (showRecent) recent.size + 2 else 0
                                    val index = shown.indexOfFirst { AppListModel.initialOf(it.label) == letter }
                                    if (index >= 0) scope.launch { listState.scrollToItem(index + offset) }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(letter.toString(), fontSize = 12.sp, color = RuwanoAccent)
                        }
                    }
                }
            }
        }

        // Bottom bar: Camera text (left) + Settings gear icon (right)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.home_camera),
                fontSize = 15.sp,
                color = Color.Gray,
                modifier = Modifier.clickable { openCamera(context) }.padding(8.dp),
            )
            IconButton(onClick = onSettings) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.home_settings),
                    tint = Color.Gray,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, onOpen: (AppInfo) -> Unit, onLongPress: (AppInfo) -> Unit) {
    Text(
        app.label,
        fontSize = 26.sp,
        color = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = { onOpen(app) }, onLongClick = { onLongPress(app) })
            .padding(vertical = 10.dp),
    )
}
