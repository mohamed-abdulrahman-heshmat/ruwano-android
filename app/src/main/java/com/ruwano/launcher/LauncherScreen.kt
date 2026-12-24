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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.drawWithCache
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
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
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
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.ProtectionStatus
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.AppPrefsStore
import com.ruwano.launcher.data.CalendarTime
import com.ruwano.launcher.data.Onboarding
import com.ruwano.launcher.data.TAG
import com.ruwano.launcher.data.UninstallGuard
import com.ruwano.launcher.data.WaitClock
import com.ruwano.launcher.ui.AppIcon
import com.ruwano.launcher.ui.RuwanoAccent
import com.ruwano.launcher.ui.RuwanoAmber
import com.ruwano.launcher.ui.RuwanoBlack
import com.ruwano.launcher.ui.RuwanoBrand
import com.ruwano.launcher.ui.RuwanoCoral
import com.ruwano.launcher.ui.RuwanoLightGray
import com.ruwano.launcher.ui.RuwanoMuted
import com.ruwano.launcher.ui.RuwanoSurface
import com.ruwano.launcher.ui.RuwanoWhite
import com.ruwano.launcher.ui.launcher.AppMenuDialog
import com.ruwano.launcher.ui.launcher.GateClosedDialog
import com.ruwano.launcher.ui.launcher.HelpPage
import com.ruwano.launcher.ui.launcher.HiddenAppsPage
import com.ruwano.launcher.ui.launcher.PausedCover
import com.ruwano.launcher.ui.launcher.PrivacyPage
import com.ruwano.launcher.ui.launcher.ReadyItem
import com.ruwano.launcher.ui.launcher.ReadyPage
import com.ruwano.launcher.ui.launcher.SettingsPage
import com.ruwano.launcher.ui.launcher.StepAwayHeader
import com.ruwano.launcher.ui.launcher.SupportPage
import com.ruwano.launcher.ui.launcher.TutorialDialog
import com.ruwano.launcher.ui.readingWidth
import com.ruwano.launcher.ui.spokenWhenShown
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Screen { Home, List, Settings, Support, Help, Hidden, Privacy, Ready, Journal }

private const val SETTINGS_STATE_KEY = "settings"

/**
 * What the launcher needs from the protection layer; the router builds it from the ViewModel state.
 * A data class with remembered callbacks, so an unchanged value does not recompose the launcher.
 */
data class LauncherInputs(
    val mode: Mode,
    /** Protection was turned off on purpose: Settings says so on its Protection row. */
    val protectionOff: Boolean = false,
    val removal: RemovalStatus,
    val health: ProtectionStatus,
    val gateHealthy: Boolean,
    val guard: UninstallGuard,
    /** Settings guard on and really running; `null` until checked. Without it the Guardian lock is partial (P2, P3). */
    val guardOn: Boolean? = null,
    val onOpenProtection: () -> Unit,
    val onEnableGuard: () -> Unit,
    /** The person may have changed the default Home app: re-run the system checks now. */
    val onDefaultsChanged: () -> Unit,
    /** Guardian: the PIN was entered from this app's menu; its full options are shown. */
    val unlockedApp: String? = null,
    /** Guardian: ask for the PIN, then show this app's full options. */
    val onAppOptions: (String) -> Unit = {},
    val onAppOptionsDone: () -> Unit = {},
    /** An Android settings screen is about to open from here, behind the PIN: see `ProtectionViewModel.expectSystemScreen`. */
    val onSystemScreen: () -> Unit = {},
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
    // Home's "Just for today" line: the page opens with the breathing minute already running.
    var breatheOnOpen by rememberSaveable { mutableStateOf(false) }
    // The Ready page's bedtime line asks to turn bedtime on with its usual hours.
    var bedtimeAsk by rememberSaveable { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }

    // A favorite just taken off Home, with the place it had: the short note at the bottom offers Undo.
    var removedFavorite by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var languageOpen by remember { mutableStateOf(false) }
    var pausedApp by remember { mutableStateOf<AppInfo?>(null) }
    // An app marked "Breathe before it opens", with how it opens once the breath is over.
    var breatheApp by remember { mutableStateOf<Pair<AppInfo, () -> Unit>?>(null) }
    var gateNotice by remember { mutableStateOf(false) }
    // Saveable: a rotation in the middle of the first-run tips started them again at the first one.
    var tutorialStep by rememberSaveable { mutableIntStateOf(if (Onboarding.tutorialDone(context)) -1 else 0) }
    var defaultsCheck by remember { mutableIntStateOf(0) }
    val savedPrefs by AppPrefsStore.prefs.collectAsStateWithLifecycle()
    val prefs = remember(savedPrefs, input.protectionOff) { if (input.protectionOff) savedPrefs.whileOff() else savedPrefs }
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
        val left = (prefs.stepAwayUntil ?: return@LaunchedEffect) - WaitClock.now(context)
        if (left > 0) {
            delay(left)
            awayEnded = WaitClock.now(context)
        }
    }
    // Pauses, breaks and limit waits are measured on the guarded clock: moving the phone's date ahead ends none of them.
    val nowMs = remember(wallNow, awayEnded) { WaitClock.now(context) }
    // The counter of days counts on the phone's date without jumps made in settings (see CalendarTime).
    val calendarNow = remember(wallNow) { CalendarTime.now(context) }
    // Self-lock: a "turn the filter off" wait that is over ends here.
    LaunchedEffect(nowMs / 60_000, prefs.dnsOffAtMs) {
        com.ruwano.launcher.ui.settleDnsOff(context)
        com.ruwano.launcher.data.screen.CoverSettingsStore.settle(context)
        com.ruwano.launcher.data.UnhideWaits.settle(context)
        com.ruwano.launcher.data.CloseWaits.settle(context)
        com.ruwano.launcher.data.BedtimeNow.settle(context)
    }
    // First launch: everything already installed counts as seen. Afterwards drop entries for removed apps.
    LaunchedEffect(apps) {
        if (apps.isEmpty()) return@LaunchedEffect
        val installed = apps.map { it.packageName }.toSet()
        AppPrefsStore.update { p ->
            val seeded = if (p.seen.isEmpty()) p.markSeen(installed) else p
            seeded.prune(installed, WaitClock.now(context))
        }
    }
    // Only a new Home press returns to the home page. Coming back from Protection, or after a rotation, the
    // effect runs again with a signal already handled, and the page stays.
    var homeHandled by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(homeSignal) {
        if (homeSignal == homeHandled) return@LaunchedEffect
        homeHandled = homeSignal
        // Guardian mode without uninstall protection: Home keeps the Ready page until it is turned on.
        val readyRequired = screen == Screen.Ready && mode == Mode.Guardian && input.guard == UninstallGuard.Off
        if (!readyRequired) {
            screen = Screen.Home
            // Home starts a new way through the pages: an origin left from before it no longer applies.
            screenEnteredFrom = null
        }
        menuApp = null
        pausedApp = null
        breatheApp = null
    }
    // A locked journal closes when Ruwano leaves the screen (Recents, screen off): coming back asks for the lock again
    // (audit G20). What was typed is kept by the editor itself.
    // A rotation or resize also stops the activity; that is not leaving, so the journal stays open.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if ((context as? android.app.Activity)?.isChangingConfigurations == true) return@LifecycleEventEffect
        if (screen == Screen.Journal && com.ruwano.launcher.ui.launcher.JournalLock.on(context)) {
            com.ruwano.launcher.ui.launcher.JournalLock.opened = false
            screen = Screen.Support
        }
    }
    // The Ready screen opens once, right after setup. Before the request below, which has to see it open.
    LaunchedEffect(Unit) {
        if (!Onboarding.readyDone(context)) screen = Screen.Ready
    }
    // Protection was turned off from the page that Ready opens: Back came to "Almost ready", and its button would have
    // turned uninstall protection on with nothing to protect (council, 2026-12-24).
    LaunchedEffect(input.protectionOff) {
        if (input.protectionOff && screen == Screen.Ready) screen = Screen.Home
    }
    // SU-02: the Quick Settings tile and the "not available" page ask for the Support page. After the Home handling
    // above, so it wins. With a Guardian it waits until the Ready page is left: it took that page's place, and with it
    // the uninstall protection step that must not be skipped (council, 2026-12-23).
    val readyHolds = mode == Mode.Guardian && screen == Screen.Ready
    val supportAsked by com.ruwano.launcher.data.SupportRequest.asked.collectAsStateWithLifecycle()
    LaunchedEffect(supportAsked, homeSignal, readyHolds) {
        // Read again here: the effect above may have opened the Ready page in this same pass.
        if (!supportAsked || (mode == Mode.Guardian && screen == Screen.Ready)) return@LaunchedEffect
        com.ruwano.launcher.data.SupportRequest.asked.value = false
        // From the tile, Back returns Home, not to a page left open earlier (council review).
        screenEnteredFrom = Screen.Home
        screen = Screen.Support
    }
    // Re-check on every Home press and every screen change: the person may have just changed the default.
    LaunchedEffect(homeSignal, screen, defaultsCheck) {
        isHome = withContext(Dispatchers.IO) { AppRepository.isDefaultHome(context) }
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

    /**
     * [breathe] false: the breath before an app (BreatheFirst) is skipped. Shortcuts skip it, so the trusted person's
     * chat or Phone on a break is never held back; the open after the breath skips it so it is not asked twice.
     */
    fun open(app: AppInfo, breathe: Boolean = true, launch: () -> Unit = { AppRepository.launch(context, app) }) {
        // The tap decides with the guarded time, so a pause that just ended never shows its screen.
        val now = WaitClock.now(context)
        when (AppVisibility.decide(app, prefs, mode, input.gateHealthy, now)) {
            Decision.Open -> {
                AppPrefsStore.update { it.markSeen(listOf(app.packageName)) }
                // A daily limit that is used up closes the app from Home too, not only when the watcher or the
                // guard runs. The counts are the last ones read (main thread); without Usage access they are 0.
                val limit = com.ruwano.launcher.core.TimeLimits.applies(app.packageName, context.packageName, prefs, now)
                val used = limit != null && com.ruwano.launcher.core.TimeLimits.state(
                    limit,
                    com.ruwano.launcher.data.UsageToday.usedMsCached(context, app.packageName),
                ) == com.ruwano.launcher.core.TimeLimits.State.Used
                if (used) {
                    startSafely(context, BlockedActivity.intent(context, BlockKind.TimeUp, mode == Mode.Guardian, app))
                } else if (breathe && com.ruwano.launcher.core.BreatheFirst.asks(prefs, app.packageName)) {
                    breatheApp = app to launch
                } else {
                    launch()
                }
            }
            Decision.ShowPause -> pausedApp = app
            Decision.GateClosed -> gateNotice = true
            // Only a shortcut gets here (the clock, the date, the trusted person's WhatsApp): a hidden app has no row. The
            // tap did nothing at all, in a hard moment too (council, 2026-12-23).
            Decision.Hidden -> {
                val guardian = mode == Mode.Guardian
                val kind = if (AppVisibility.rule(app, prefs).closed) BlockKind.Closed else BlockKind.App
                val next = if (guardian && kind == BlockKind.App) {
                    com.ruwano.launcher.core.PendingScreen.ApprovedApps
                } else {
                    com.ruwano.launcher.core.PendingScreen.None
                }
                startSafely(context, BlockedActivity.intent(context, kind, guardian, app, screen = next))
            }
        }
    }

    /**
     * A shortcut into an app (the clock, the date, Phone and Camera on a break, the trusted person's WhatsApp): the
     * app it lands in follows that app's rules, as from its icon. They opened it without asking (council review,
     * 2026-12-09). A target that is not one of the listed apps (Android's chooser) opens as before.
     */
    fun openShortcut(intent: Intent, missing: Int?) {
        val pkg = runCatching { intent.resolveActivity(context.packageManager)?.packageName }.getOrNull()
        val app = pkg?.let { p -> apps.firstOrNull { it.packageName == p } }
        if (app == null) startSafely(context, intent, missing) else open(app, breathe = false) { startSafely(context, intent, missing) }
    }

    /** Remember where we entered each screen from, so Back can return instead of always going to Settings. */
    fun enterScreen(to: Screen) {
        screenEnteredFrom = screen
        screen = to
    }

    /**
     * One step back: the page this one was entered from, else Home. The system Back and every page's back arrow use it,
     * so the two always agree. An arrow that set the page itself left the old origin behind: after Privacy's arrow,
     * the next system Back on Settings went to Settings again and did nothing, and Settings opened from the app list
     * went back to the list by Back but Home by its arrow.
     */
    fun goBack() {
        val from = screenEnteredFrom ?: Screen.Home
        screenEnteredFrom = null
        screen = from
    }

    // The disclosure, then Android's consent. The tunnel starts, and the filter is saved as on, only if Android
    // really granted the VPN (P5). A refusal leaves the saved choice as it was (see rememberDnsEnabler).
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
        goBack()
    }

    // Settings keeps its scroll while one of its pages is open (Privacy, Help, Support), and starts at the top
    // again once the person has left it for Home or the app list.
    val settingsState = rememberSaveableStateHolder()
    LaunchedEffect(screen) {
        if (screen == Screen.Home || screen == Screen.List) settingsState.removeState(SETTINGS_STATE_KEY)
    }

    // Bedtime, read on the calendar clock at each minute tick: it starts and ends on a whole minute.
    val bedtimeEnds = remember(calendarNow, prefs.bedtime) {
        com.ruwano.launcher.core.BedtimeRules.endsAt(prefs.bedtime, calendarNow, ZoneId.systemDefault())
    }

    /** Just for today; with [bedtime], the page Ruwano shows all night instead of Home. */
    @Composable
    fun SupportScreen(
        bedtimeLink: Int? = null,
        onBedtimeLink: () -> Unit = input.onOpenProtection,
        bedtime: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)?,
    ) {
        // A phone with a PIN, pattern or fingerprint lock has Android's own Emergency button on its lock screen, which
        // Ruwano never covers: a second one here read as a repeat of the trusted person's Call (owner, 2026-12-17).
        // Only a phone with no screen lock gets it, since there it is the one way to reach an ambulance at night.
        val lockHasEmergency = remember {
            context.getSystemService(android.app.KeyguardManager::class.java)?.isDeviceSecure == true
        }
        SupportPage(
            bedtimeLink = bedtimeLink?.let { stringResource(it) },
            onBedtimeLink = onBedtimeLink,
            onEmergency = if (bedtime != null && !lockHasEmergency) ({ openEmergencyDialer(context) }) else null,
            prefs = prefs,
            nowMs = calendarNow,
            onStepAway = { m -> AppPrefsStore.update { it.startStepAway(m, WaitClock.now(context)) } },
            onStartCounter = { AppPrefsStore.update { it.startCounter(CalendarTime.now(context)) } },
            // Opened from Home's link or the tile, Back goes back Home; from Settings, to Settings: as the system Back does.
            onBack = ::goBack,
            breatheNow = breatheOnOpen && bedtime == null,
            onBreatheShown = { breatheOnOpen = false },
            onJournal = {
                com.ruwano.launcher.ui.launcher.JournalLock.opened = true
                screen = Screen.Journal
            },
            onReminder = { on ->
                AppPrefsStore.update { it.setDailyReminder(on) }
                com.ruwano.launcher.data.DailyReminderWorker.set(context, on)
            },
            onSetback = { kind ->
                val now = CalendarTime.now(context)
                AppPrefsStore.update {
                    when (kind) {
                        com.ruwano.launcher.ui.launcher.Setback.SLIP -> it.slip()
                        com.ruwano.launcher.ui.launcher.Setback.RELAPSE -> it.relapse(now)
                        com.ruwano.launcher.ui.launcher.Setback.REVERSAL -> it.reversal(now)
                    }
                }
            },
            onCounterFrom = { start ->
                val now = CalendarTime.now(context)
                AppPrefsStore.update { it.counterFrom(start, now) ?: it }
            },
            bedtime = bedtime,
            // The trusted person's Call opens the phone app past a break as past bedtime (StrongLayer.heldPass).
            onTrustedCall = {
                if (bedtimeEnds != null || prefs.stepAwayActive(nowMs)) com.ruwano.launcher.data.BedtimeNow.grantCall()
            },
            onOpenShortcut = ::openShortcut,
            breakEndsEarly = mode == Mode.Test,
            onProtection = input.onOpenProtection.takeIf { mode == Mode.Test },
        )
    }

    // A break or bedtime takes over Home: the page under it and its open menus close, so Back cannot move a page no one
    // sees, the break does not end on that page, and no app menu stays drawn over the countdown (council review).
    val heldHome = prefs.stepAwayActive(nowMs) || bedtimeEnds != null
    LaunchedEffect(heldHome) {
        if (!heldHome) return@LaunchedEffect
        // Tapped just as the break began: kept, it would start the breathing unasked on a later visit.
        breatheOnOpen = false
        if (screen != Screen.Journal && screen != Screen.Ready) screen = Screen.Home
        menuApp = null
        languageOpen = false
        breatheApp = null
        pausedApp = null
        gateNotice = false
        input.onAppOptionsDone()
    }

    // A break that ran to its end says so once, with how long the person held on, and offers the journal (owner,
    // 2026-12-11). It stays until closed, so a phone left asleep through the end still shows it on return.
    // Outside the dialog: the dialog leaves as soon as the break is closed, and on Android 9 the phone-lock screen's
    // answer then came back to no one, so the journal never opened (council review, 2026-12-15).
    val openJournalAfterBreak = com.ruwano.launcher.ui.launcher.rememberJournalOpener {
        com.ruwano.launcher.ui.launcher.JournalLock.opened = true
        screen = Screen.Journal
    }
    prefs.stepAwayDone(nowMs)?.let { minutes ->
        val openJournal = openJournalAfterBreak
        com.ruwano.launcher.ui.DecisionDialog(
            title = stringResource(R.string.away_done_title),
            confirmLabel = stringResource(R.string.journal_open),
            onConfirm = {
                AppPrefsStore.update { it.endStepAway() }
                openJournal()
            },
            dismissLabel = stringResource(R.string.menu_close),
            onDismiss = { AppPrefsStore.update { it.endStepAway() } },
        ) {
            com.ruwano.launcher.ui.DialogText(
                stringResource(R.string.away_done_body, com.ruwano.launcher.ui.quantityString(R.plurals.away_minutes, minutes.toLong())),
            )
        }
    }

    Box(Modifier.fillMaxSize().background(RuwanoBlack).safeDrawingPadding()) {
        if (prefs.stepAwayActive(nowMs) && screen != Screen.Journal) {
            // A break: Home is the Just for today page under the countdown, the same page as bedtime (owner, 2026-12-11).
            // Every app is closed, Phone and Camera too. The journal opens from it and comes back to it.
            // The way out, by mode (council review): the guardian ends it from Protection behind the PIN, the trial ends it
            // here at once (a test must never close Phone and Camera for an hour).
            val awayLink = when (mode) {
                Mode.Guardian -> R.string.paused_ask
                Mode.Test -> R.string.away_end
            }
            SupportScreen(
                bedtimeLink = awayLink,
                onBedtimeLink = if (mode == Mode.Test) ({ AppPrefsStore.update { it.endStepAway() } }) else input.onOpenProtection,
            ) {
                StepAwayHeader(untilMs = prefs.stepAwayUntil ?: nowMs, nowMs = nowMs)
            }
        } else if (bedtimeEnds != null && screen != Screen.Journal) {
            // Bedtime: every app is closed (StrongLayer) and Home is the Just for today page. The journal opens from it
            // and comes back to it.
            // The way to the hours, by mode (owner's review, 2026-12-11). Guardian: the same quiet "Guardian unlock" as
            // the cover pages, to the PIN. Self-lock: none at night; a shorter bedtime waits anyway, so the link only
            // invited loosening at the weakest moment, and the hours change from Protection in the day. Trial: a quiet
            // link stays, since a test set at the wrong hours must never close the phone until morning.
            val bedtimeLink = when (mode) {
                Mode.Guardian -> R.string.paused_ask
                Mode.Test -> R.string.bedtime_change
            }
            SupportScreen(bedtimeLink) {
                com.ruwano.launcher.ui.launcher.BedtimeHeader(
                    endsAtMs = bedtimeEnds,
                    nowMs = calendarNow,
                    endText = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(bedtimeEnds)),
                )
            }
        } else {
            when (screen) {
                Screen.Ready -> ReadyPage(
                    onShown = { shown ->
                        val pass = com.ruwano.launcher.data.SystemScreenPass
                        // The Ready page left: its steps' Settings pass ends with it (council review).
                        if (pass.readyOpen && !shown) pass.end()
                        pass.readyOpen = shown
                    },
                    onLeft = { Onboarding.setReadyDone(context) },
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
                            val total = apps.size
                            val approved = apps.count { it.packageName in prefs.allowed }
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
                        // A protected night (benchmark, 2026-12-14): late night, 11 PM to 1 AM, is when urges peak, so
                        // bedtime is offered here, optional. Turning it on is a tightening and applies at once; the
                        // usual hours (10 PM to 6 AM) are read back first. A bedtime that leaves part of the window
                        // open is changed on Protection, where its hours are. Not in the trial, which stays light.
                        if (mode != Mode.Test) {
                            val from = com.ruwano.launcher.ui.protection.timeText(context, com.ruwano.launcher.core.NightWindow.START_MIN)
                            val to = com.ruwano.launcher.ui.protection.timeText(context, com.ruwano.launcher.core.NightWindow.END_MIN)
                            // On but not covering all of it is said as such, with Change; off says off, with Turn on.
                            ReadyItem(
                                stringResource(R.string.ready_item_night, from, to),
                                stringResource(if (prefs.bedtime.on) R.string.ready_item_night_part else R.string.ready_item_night_off, from, to),
                                com.ruwano.launcher.core.NightWindow.coveredBy(prefs.bedtime),
                                if (prefs.bedtime.on) input.onOpenProtection else ({ bedtimeAsk = true }),
                                optional = true,
                                fixLabel = if (prefs.bedtime.on) R.string.ready_change else R.string.ready_turn_on,
                            )
                        } else {
                            null
                        },
                        // Said, not switched on here: that opened Android's VPN prompt in the middle of setup, so its
                        // button only leads to Protection (owner, 2026-12-24). Without the line, setup could end on
                        // "All set" with a filter that was never turned on.
                        filterReadyItem(input.onOpenProtection),
                    ),
                    // Guardian mode needs uninstall protection: without it Android's app page can force-stop Ruwano,
                    // clear its data (back to first run) or remove it, and the Settings guard cannot tell that page apart.
                    canContinue = mode != Mode.Guardian || input.guard != UninstallGuard.Off,
                    extra = if (mode == Mode.Guardian && (input.guardOn == false || input.guard == UninstallGuard.Off)) {
                        {
                            if (input.guard == UninstallGuard.Off) {
                                Text(
                                    stringResource(R.string.ready_uninstall_required),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RuwanoAmber,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
                            if (input.guardOn == false) {
                                Text(
                                    stringResource(R.string.lock_partial),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RuwanoAmber,
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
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
                    favorites = favorites,
                    onOpenApp = { open(it) },
                    onLongPressApp = { menuApp = it },
                    onOpenList = { enterScreen(Screen.List) },
                    onOpenSettings = { enterScreen(Screen.Settings) },
                    onOpenShortcut = ::openShortcut,
                    showAllApps = prefs.showAllAppsButton,
                    onSupport = if (prefs.showSupportOnHome) {
                        {
                            breatheOnOpen = true
                            enterScreen(Screen.Support)
                        }
                    } else {
                        null
                    },
                )
                // Drawn below: the list is kept composed so that it opens without being built again.
                Screen.List -> Unit
                Screen.Settings -> settingsState.SaveableStateProvider(SETTINGS_STATE_KEY) {
                    SettingsPage(
                        mode = mode,
                        protectionOff = input.protectionOff,
                        showIcons = prefs.showIcons,
                        onShowIcons = { on -> AppPrefsStore.update { it.setShowIcons(on) } },
                        showAllApps = prefs.showAllAppsButton,
                        onShowAllApps = { on -> AppPrefsStore.update { it.setShowAllAppsButton(on) } },
                        showSupport = prefs.showSupportOnHome,
                        onShowSupport = { on -> AppPrefsStore.update { it.setShowSupportOnHome(on) } },
                        ownReminders = prefs.ownReminders,
                        onOwnReminders = { on -> AppPrefsStore.update { it.setOwnReminders(on) } },
                        onSupport = { enterScreen(Screen.Support) },
                        onHidden = { enterScreen(Screen.Hidden) },
                        onHelp = { enterScreen(Screen.Help) },
                        onLanguage = { languageOpen = true },
                        // Shown inside the app: the web page was empty, and a child phone may have no browser (P3).
                        onPrivacy = { enterScreen(Screen.Privacy) },
                        onProtection = input.onOpenProtection,
                        onReplayTutorial = {
                            screen = Screen.Home
                            tutorialStep = 0
                        },
                        onBack = ::goBack,
                        onChannel = { openShortcut(it, R.string.channel_failed) },
                    )
                }
                Screen.Privacy -> PrivacyPage(onBack = ::goBack)
                Screen.Support -> SupportScreen(bedtime = null)
                // A restored screen (the app was recreated) never skips the lock: it must have been opened through it.
                Screen.Journal -> if (com.ruwano.launcher.ui.launcher.JournalLock.mayShow(context)) {
                    com.ruwano.launcher.ui.launcher.JournalPage(onBack = {
                        com.ruwano.launcher.ui.launcher.JournalLock.opened = false
                        screen = Screen.Support
                    })
                } else {
                    LaunchedEffect(Unit) { screen = Screen.Support }
                }
                Screen.Help -> HelpPage(onBack = ::goBack, guardian = mode == Mode.Guardian)
                Screen.Hidden -> HiddenAppsPage(
                    apps = apps,
                    prefs = prefs,
                    onShow = { app -> com.ruwano.launcher.data.UnhideWaits.request(context, app.packageName) },
                    onBack = ::goBack,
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
                    mode = mode,
                    closedApps = remember(apps, prefs) { apps.filter { AppVisibility.rule(it, prefs).closed } },
                    onOpenApp = { open(it) },
                    onLongPressApp = { menuApp = it },
                    onSettings = { enterScreen(Screen.Settings) },
                    onOpenProtection = input.onOpenProtection,
                    onClose = { if (screen == Screen.List) screen = Screen.Home },
                    visible = screen == Screen.List,
                )
            }
        }

        if (languageOpen) LanguageDialog(onDismiss = { languageOpen = false })
        if (bedtimeAsk) {
            com.ruwano.launcher.ui.protection.BedtimeConfirmDialog(
                next = prefs.bedtime.copy(on = true),
                plan = prefs.bedtime,
                onDone = { bedtimeAsk = false },
            )
        }

        menuApp?.let { app ->
            val homeOrder = favorites.map { it.packageName }
            AppMenuDialog(
                closed = AppVisibility.decide(app, prefs, mode, input.gateHealthy, WaitClock.now(context)) != Decision.Open,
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
                onLimit = { m ->
                    // Guardian mode (from Home, without the PIN): a longer limit, or none, starts tomorrow (asymmetric
                    // locking). Test mode: at once (X-01).
                    val now = WaitClock.now(context)
                    val instant = com.ruwano.launcher.core.FrictionPolicy.of(com.ruwano.launcher.core.Change.Loosen, mode) ==
                        com.ruwano.launcher.core.Friction.Instant
                    AppPrefsStore.update {
                        it.setDailyLimit(
                            app.packageName, m, immediate = instant, nowMs = now,
                            // Never sooner than 90 minutes: set at 23:58, it did not wait two minutes.
                            effectiveAtMs = maxOf(com.ruwano.launcher.data.UsageToday.nextMidnight(context, now), now + LIMIT_MIN_WAIT_MS),
                        )
                    }
                    // A looser limit that waits for tomorrow is said now: the menu closes, so the note in it went unseen.
                    if (!instant && AppPrefsStore.prefs.value.waitingLimit(app.packageName, now) != null) {
                        android.widget.Toast.makeText(context, R.string.limit_starts_tomorrow, android.widget.Toast.LENGTH_LONG).show()
                    }
                    menuApp = null
                },
                onFavorite = {
                    val wasAt = prefs.favorites.indexOf(app.packageName)
                    AppPrefsStore.update { it.toggleFavorite(app.packageName) }
                    // A wrong tap took it off Home with nothing said: now a short note says so and offers Undo.
                    removedFavorite = if (wasAt >= 0) app.packageName to wasAt else null
                    menuApp = null
                },
                onPause = { d ->
                    AppPrefsStore.update { it.pause(app.packageName, d, WaitClock.now(context)) }
                    menuApp = null
                },
                breatheFirst = com.ruwano.launcher.core.BreatheFirst.asks(prefs, app.packageName),
                onBreatheFirst = {
                    AppPrefsStore.update { it.setBreatheFirst(app.packageName, !com.ruwano.launcher.core.BreatheFirst.asks(it, app.packageName)) }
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
                onProtection = {
                    menuApp = null
                    input.onOpenProtection()
                },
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
                        AppPrefsStore.update { it.pause(app.packageName, d, WaitClock.now(context)) }
                        input.onAppOptionsDone()
                    },
                    // The guardian's limits apply at once, as on the Approved apps page.
                    onLimit = { m ->
                        AppPrefsStore.update { it.setDailyLimit(app.packageName, m, immediate = true, nowMs = WaitClock.now(context)) }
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
                        // Opened before the options close: the page's Settings pass is given only while they are open.
                        startSafely(
                            context,
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.packageName, null)),
                        )
                        input.onAppOptionsDone()
                    },
                    onDismiss = input.onAppOptionsDone,
                    onSystemScreen = input.onSystemScreen,
                )
            }
        }
        breatheApp?.let { (app, launch) ->
            // The calendar clock, like bedtime: moving the phone's time does not shorten the night breath.
            val minute = remember(app.packageName) {
                com.ruwano.launcher.core.BedtimeRules.minuteOfDay(CalendarTime.now(context), java.time.ZoneId.systemDefault())
            }
            com.ruwano.launcher.ui.launcher.BreatheFirstDialog(
                app = app,
                seconds = com.ruwano.launcher.core.BreatheFirst.seconds(minute),
                onOpen = {
                    breatheApp = null
                    // A break or bedtime that began during the breath holds every app (council review, 2026-12-15).
                    if (prefs.stepAwayActive(WaitClock.now(context)) || com.ruwano.launcher.data.BedtimeNow.active(context)) return@BreatheFirstDialog
                    // Decided again: a pause, a used-up limit or bedtime may have started during the breath.
                    open(app, breathe = false, launch = launch)
                },
                onDismiss = { breatheApp = null },
            )
        }
        pausedApp?.let { app ->
            // A pause that ended while this was open closes it: it said "1 minute left" and never let the app open.
            val until = prefs.pausedUntil(app.packageName, nowMs)
            if (until == null) LaunchedEffect(app.packageName) { pausedApp = null }
            PausedCover(
                app = app,
                untilMs = until ?: nowMs,
                nowMs = nowMs,
                guardian = mode == Mode.Guardian,
                onAskParent = {
                    pausedApp = null
                    input.onOpenProtection()
                },
                onSupport = {
                    pausedApp = null
                    screenEnteredFrom = Screen.Home
                    screen = Screen.Support
                },
            ) { pausedApp = null }
        }
        if (gateNotice) {
            val running by com.ruwano.launcher.data.VpnStatus.running.collectAsStateWithLifecycle()
            val lookupsReach by com.ruwano.launcher.data.VpnStatus.lookupsReachFilter.collectAsStateWithLifecycle()
            // The filter came back while the question was up: apps open again, so there is nothing left to say.
            LaunchedEffect(running, lookupsReach) { if (running && lookupsReach != false) gateNotice = false }
            GateClosedDialog(
                bypassed = running,
                onTurnOn = {
                    gateNotice = false
                    com.ruwano.launcher.data.FilterFix.ask()
                },
                onProtection = {
                    gateNotice = false
                    input.onOpenProtection()
                },
                onDismiss = { gateNotice = false },
            )
        }
        if (tutorialStep >= 0 && screen == Screen.Home && !heldHome) {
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
        removedFavorite?.let { (pkg, at) ->
            FavoriteUndoBar(
                key = pkg,
                onUndo = {
                    AppPrefsStore.update { it.restoreFavorite(pkg, at) }
                    removedFavorite = null
                },
                onGone = { removedFavorite = null },
            )
        }
    }
}

/**
 * "Removed from favorites" with Undo, at the bottom of Home for a few seconds after a favorite was taken off (Pencil
 * and Paper, user control and freedom). TalkBack reads it when it appears. Undo puts the app back at its old place.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.FavoriteUndoBar(key: String, onUndo: () -> Unit, onGone: () -> Unit) {
    LaunchedEffect(key) {
        delay(UNDO_SHOWN_MS)
        onGone()
    }
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .padding(16.dp)
            .fillMaxWidth()
            .clip(com.ruwano.launcher.ui.RuwanoButtonShape)
            .background(com.ruwano.launcher.ui.RuwanoSurface)
            .padding(start = 16.dp, end = 8.dp)
            .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.favorite_removed),
            style = MaterialTheme.typography.bodyMedium,
            color = com.ruwano.launcher.ui.RuwanoWhite,
            modifier = Modifier.weight(1f),
        )
        com.ruwano.launcher.ui.TextAction(stringResource(R.string.undo), onClick = onUndo)
    }
}

private const val UNDO_SHOWN_MS = 6_000L

private fun startSafely(context: Context, intent: Intent, missing: Int? = null) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        // Not the error itself: its message can name the app (package:...).
        Log.w(TAG, "No activity for ${intent.action}: ${e.javaClass.simpleName}")
        // A tap that does nothing looks broken (phone test: no clock app answered SHOW_ALARMS). Say why.
        // The long toast: it says why a tap did nothing, and two seconds was too short to read.
        if (missing != null) android.widget.Toast.makeText(context, missing, android.widget.Toast.LENGTH_LONG).show()
    }
}

/** Apps that came with the phone cannot be uninstalled; the menu does not offer what Android would refuse. */
private fun canUninstall(context: Context, pkg: String): Boolean = try {
    val flags = context.packageManager.getApplicationInfo(pkg, 0).flags
    pkg != context.packageName && flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0
} catch (expected: android.content.pm.PackageManager.NameNotFoundException) {
    false
}

private fun openAlarms(open: (Intent, Int?) -> Unit) = open(Intent(AlarmClock.ACTION_SHOW_ALARMS), R.string.no_clock_app)

private fun openCalendar(open: (Intent, Int?) -> Unit) =
    open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR), R.string.no_calendar_app)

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
            // One radio group for TalkBack ("1 of 3").
            Column(Modifier.selectableGroup()) {
                com.ruwano.launcher.data.AppLanguage.CHOICES.forEach { tag ->
                    val label = when (tag) {
                        null -> stringResource(R.string.language_system)
                        "ar" -> "العربية"
                        else -> "English"
                    }
                    com.ruwano.launcher.ui.ChoiceRow(label, tag == current) {
                        onDismiss()
                        if (tag != current && com.ruwano.launcher.data.AppLanguage.set(context, tag)) {
                            (context as? android.app.Activity)?.recreate()
                        }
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
    favorites: List<AppInfo>,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onOpenList: () -> Unit,
    onOpenSettings: () -> Unit,
    /** Opens a shortcut (the clock, the date) under the rules of the app it lands in. */
    onOpenShortcut: ((Intent, Int?) -> Unit)? = null,
    /** The "All apps" handle at the bottom, by the person's choice in Settings (off by default). */
    showAllApps: Boolean = false,
    /** The "Just for today" line at the bottom, by the person's choice in Settings; null (the default) shows none. */
    onSupport: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val shortcut: (Intent, Int?) -> Unit = onOpenShortcut ?: { intent, missing -> startSafely(context, intent, missing) }
    val locale = Locale.getDefault()
    // The phone's own 24-hour choice, read again each minute (Android sends a time change when it is switched): the
    // locale's short style ignored it, so Home said "9:41 PM" while Bedtime said "21:41" (council review).
    val is24 = remember(nowMs) { android.text.format.DateFormat.is24HourFormat(context) }
    val timeFormat = remember(locale, is24) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, if (is24) "Hm" else "hm"), locale)
    }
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
    // The gesture handlers below are set up once (pointerInput keys), so they call the newest callbacks through
    // these: a captured shortcut kept the app rules of when Home was first drawn (mode, the Guardian gate).
    val openSettings by rememberUpdatedState(onOpenSettings)
    val openShortcut by rememberUpdatedState(shortcut)
    val upToList = remember(openAtEnd, openAtOnce) { SwipeUpToList(openAtEnd, openAtOnce) { openList() } }
    // The page sits inside the system bars, but its glow starts behind the status bar: drawn from the page's top
    // only, it ended in a hard line under the bar (phone test of the Nocturne build).
    val barTop = WindowInsets.statusBars.getTop(density).toFloat()
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl

    Column(
        Modifier
            .fillMaxSize()
            // A faint violet glow from the top corner on the clock's far side: depth without a picture behind the text.
            // The gradient is built once per size (drawWithCache), not on every draw.
            .drawWithCache {
                val top = -barTop
                val glow = Brush.radialGradient(
                    listOf(RuwanoBrand.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(if (rtl) size.width * 0.1f else size.width * 0.9f, top),
                    radius = size.width * 1.1f,
                )
                val glowTopLeft = Offset(0f, top)
                val glowSize = androidx.compose.ui.geometry.Size(size.width, size.height - top)
                onDrawBehind { drawRect(glow, topLeft = glowTopLeft, size = glowSize) }
            }
            // H-04: a long press on any empty spot opens Settings. The clock, date and apps take their own presses.
            .pointerInput(Unit) { detectTapGestures(onLongPress = { openSettings() }) }
            .pointerInput(openAtEnd, openAtOnce) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccumulated = 0f },
                    onDragEnd = {
                        if (dragAccumulated < -openAtEnd) openList()
                        dragAccumulated = 0f
                    },
                    onDragCancel = { dragAccumulated = 0f },
                ) { _, dragAmount ->
                    dragAccumulated += dragAmount
                    if (dragAccumulated < -openAtOnce) {
                        dragAccumulated = 0f
                        openList()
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
                    CustomAccessibilityAction(settingsLabel) { openSettings(); true },
                )
            }
            val openLabel = stringResource(R.string.a11y_open_app)
            val optionsLabel = stringResource(R.string.a11y_app_options)
            // Home stays clean (owner's choice): no status line or notice here. Protection and the system
            // notifications say what needs a look.
            Spacer(Modifier.height(20.dp))
            // H-03: the clock opens the clock app, the date opens the calendar. Neither opens settings.
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
            ) {
                // Measured again when the time gets longer or shorter ("9:59" to "10:00"), so it can grow back too.
                var clockScale by remember(time.length) { mutableFloatStateOf(1f) }
                // Built once per minute and size step: the regex and spans are not run again on every recomposition.
                val clock = remember(time, clockScale) { clockText(time, clockScale) }
                Text(
                    clock,
                    style = MaterialTheme.typography.displayLarge,
                    color = RuwanoWhite,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .semantics {
                            onClick(label = alarmsLabel) { openAlarms(shortcut); true }
                            customActions = allAppsAction
                        }
                        .pointerInput(Unit) { detectTapGestures(onTap = { openAlarms(openShortcut) }, onLongPress = { openSettings() }) },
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
                        // The empty strip under the date takes the tap too, so the date is a 48dp target (it was about
                        // 28dp) while nothing on Home moves: the space below is taken from the gap that follows.
                        .padding(start = 4.dp, bottom = DATE_TAP_EXTRA)
                        .semantics { onClick(label = calendarLabel) { openCalendar(shortcut); true } }
                        .pointerInput(Unit) { detectTapGestures(onTap = { openCalendar(openShortcut) }, onLongPress = { openSettings() }) },
                )
            }
            Spacer(Modifier.height(40.dp - DATE_TAP_EXTRA))
            favorites.forEach { app ->
                // Keyed by the app: when a favorite moves up or leaves, its row moves with it instead of the rows below
                // taking on another app's name and press state.
                key(app.packageName) {
                    // Name first; its icon only when "Show app icons" is on. Same size as the app list.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .combinedClickable(
                                onClickLabel = openLabel,
                                role = androidx.compose.ui.semantics.Role.Button,
                                onLongClickLabel = optionsLabel,
                                onClick = { onOpenApp(app) },
                                onLongClick = { onLongPressApp(app) },
                            )
                            .semantics { customActions = allAppsAction }
                            .padding(vertical = 9.dp),
                    ) {
                        AppIcon(app.packageName, app.label)
                        Text(app.label, style = HomeAppStyle, color = RuwanoWhite)
                    }
                }
            }
        }

        // Outside the scrolling part, so it stays in sight with eight favorites and large text. Its name says nothing to
        // someone who looks at the phone (owner, 2026-12-24).
        // Only as wide as its words: the space beside them stays Home's own, where a long press opens Settings.
        if (onSupport != null) {
            com.ruwano.launcher.ui.QuietLink(
                stringResource(R.string.settings_support),
                onSupport,
                Modifier.align(Alignment.CenterHorizontally).width(androidx.compose.foundation.layout.IntrinsicSize.Max),
            )
        }

        // A quiet handle at the bottom: the swipe still works anywhere, but the page now shows that there is more
        // below and where. Without it, a Home with no favorites was a clock and nothing else (affordance review of
        // 0.6.14). One tap opens the list too, for people who never swipe. The owner asked for a cleaner Home: it shows
        // only when the person turns it on in Settings, an empty Home too: switched off, it showed there anyway and the
        // switch seemed broken (owner's phone test, 2026-12-16). The tutorial teaches the swipe. The "Hard moment?"
        // link left Home too (owner's UX review, 2026-12-16); the line above is its quieter form, for who asks for it.
        if (showAllApps) {
            Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onOpenList)
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.KeyboardArrowUp,
                contentDescription = null,
                tint = RuwanoMuted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.home_all_apps), style = MaterialTheme.typography.labelLarge, color = RuwanoMuted)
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

/** Tap space added under the Home date: its 28dp line plus this reaches the 48dp minimum touch target. */
private val DATE_TAP_EXTRA = 20.dp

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

/** The website filter as it is now, at the end of setup. Its button opens Protection and starts nothing. */
@Composable
private fun filterReadyItem(onOpen: () -> Unit): ReadyItem {
    val context = LocalContext.current
    val running by com.ruwano.launcher.data.VpnStatus.running.collectAsStateWithLifecycle()
    val lookups by com.ruwano.launcher.data.VpnStatus.lookupsReachFilter.collectAsStateWithLifecycle()
    val resolver by com.ruwano.launcher.data.VpnStatus.resolverReachable.collectAsStateWithLifecycle()
    val hasApps = remember(running, lookups) { com.ruwano.launcher.data.FilterScope.hasApps(context) }
    val line = com.ruwano.launcher.core.ProtectionSummary.filterLine(running, hasApps, lookups, resolver)
    return ReadyItem(
        stringResource(R.string.ready_item_filter),
        stringResource(
            when (line) {
                com.ruwano.launcher.core.ProtectionSummary.FilterLine.Off -> R.string.ready_item_filter_off
                com.ruwano.launcher.core.ProtectionSummary.FilterLine.Fault -> R.string.ready_item_filter_fault
                else -> R.string.ready_item_filter_unsure
            },
        ),
        ok = line == com.ruwano.launcher.core.ProtectionSummary.FilterLine.On,
        fix = onOpen,
        optional = true,
        fixLabel = R.string.ready_open,
    )
}

private fun openHomeSettings(context: Context) {
    val home = Intent(Settings.ACTION_HOME_SETTINGS)
    // Noted as opened, so that Protection stays open behind it; startSafely says it when the phone has no such screen.
    if (!com.ruwano.launcher.data.SystemScreens.open(context, listOf(home))) startSafely(context, home)
}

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
internal fun rememberHomeRoleRequest(onSystemScreen: () -> Unit = {}, onResult: () -> Unit): () -> Unit {
    val context = LocalContext.current
    // Protection passes [onSystemScreen]: Android's Home settings open full screen, and without it the page closed behind
    // them and asked for the PIN again (council, 2026-12-24).
    val armed by androidx.compose.runtime.rememberUpdatedState(onSystemScreen)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK && !AppRepository.isDefaultHome(context)) {
            armed()
            openHomeSettings(context)
        }
        onResult()
    }
    return remember(context, launcher) {
        {
            armed()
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
    mode: Mode,
    onOpenApp: (AppInfo) -> Unit,
    onLongPressApp: (AppInfo) -> Unit,
    onSettings: () -> Unit,
    onOpenProtection: () -> Unit,
    onClose: () -> Unit = {},
    visible: Boolean = true,
    /** Installed, and closed by "Apps where adult content is shared": a search that finds one says so. */
    closedApps: List<AppInfo> = emptyList(),
) {
    val context = LocalContext.current
    // Saveable: a rotation kept the list but emptied the search field.
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(query, apps) { AppListModel.search(apps, query) }
    val closedFound = remember(query, closedApps) { if (query.isBlank()) emptyList() else AppListModel.search(closedApps, query) }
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

    // One column on the page margins (user test 2, P7): the search bar and a bare Settings icon share the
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
                // Only while there is something to clear: an icon inside the bar belongs to the search.
                trailingIcon = if (query.isEmpty()) {
                    null
                } else {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.clear_search), tint = RuwanoLightGray)
                        }
                    }
                },
                // Each line takes its direction from its own first letters: Arabic with English words, or the other
                // way round, stays on its own side (owner's user test, 2026-12-15).
                textStyle = MaterialTheme.typography.bodyLarge.copy(textDirection = androidx.compose.ui.text.style.TextDirection.Content),
                singleLine = true,
                // The keyboard's action key opens the first app found, so a search ends in one tap.
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { if (query.isNotBlank()) shown.firstOrNull()?.let(onOpenApp) }),
                // 12dp on a 56dp field (the theme's small shape): a soft square, not a pill (owner's choice).
                shape = MaterialTheme.shapes.small,
                colors = com.ruwano.launcher.ui.ruwanoFieldColors(),
                modifier = Modifier.weight(1f),
            )
            // A square of the bar's own fill, height and corner (owner's UX review, 2026-12-15): the bare gear floated
            // beside a 56dp bar and its edge did not line up with anything. Still outside the bar, where an icon would
            // read as part of the search, and narrow, so search still leads.
            IconButton(
                onClick = onSettings,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(56.dp)
                    .background(com.ruwano.launcher.ui.RuwanoSurface, MaterialTheme.shapes.small),
            ) {
                Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.home_settings), tint = RuwanoLightGray)
            }
        }

        // Read once here, not in every row of the list.
        val openLabel = stringResource(R.string.a11y_open_app)
        val optionsLabel = stringResource(R.string.a11y_app_options)
        // App list. The bottom padding lets the last row scroll fully clear of the screen edge.
        LazyColumn(
            modifier = Modifier.weight(1f).nestedScroll(gestures),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
        ) {
            if (showRecent) {
                item(key = "recent-title", contentType = "title") {
                    Text(
                        stringResource(R.string.recent_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = RuwanoAccent,
                        // A heading, like every section label: TalkBack can jump from Recent to the full list.
                        modifier = Modifier.padding(top = 4.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                items(recent, key = { "recent-" + it.packageName }, contentType = { "app" }) { app ->
                    AppRow(app, onOpenApp, onLongPressApp, openLabel, optionsLabel)
                }
                item(key = "recent-gap", contentType = "divider") {
                    com.ruwano.launcher.ui.RuwanoDivider(Modifier.padding(vertical = 12.dp))
                }
            }
            items(shown, key = { it.packageName }, contentType = { "app" }) { app ->
                AppRow(app, onOpenApp, onLongPressApp, openLabel, optionsLabel)
            }
            items(closedFound, key = { "closed-" + it.packageName }, contentType = { "closed" }) { app ->
                com.ruwano.launcher.ui.launcher.ClosedAppNote(
                    app.label,
                    stringResource(if (mode == Mode.Guardian) R.string.blocked_closed_body_guardian else R.string.blocked_closed_body_self),
                    onOpenProtection,
                )
            }
            if (shown.isEmpty() && closedFound.isEmpty()) {
                item(key = "empty", contentType = "empty") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        when {
                            loading -> {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = RuwanoAccent, strokeWidth = 2.dp)
                                Spacer(Modifier.height(12.dp))
                                Text(stringResource(R.string.loading_apps), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
                            }
                            loadError != null -> {
                                Text(
                                    stringResource(R.string.apps_load_failed),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = RuwanoCoral,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.spokenWhenShown(),
                                )
                                Spacer(Modifier.height(16.dp))
                                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.retry), { AppCatalog.refresh(context) })
                            }
                            // The guardian's hint is for a list with nothing approved. A search that finds
                            // nothing (phone test, 0.6.9) says only that, on the child's phone too.
                            mode == Mode.Guardian && query.isBlank() -> {
                                Text(stringResource(R.string.no_apps_found), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.approved_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = com.ruwano.launcher.ui.RuwanoMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                                Spacer(Modifier.height(20.dp))
                                com.ruwano.launcher.ui.PrimaryButton(stringResource(R.string.protection_approved), onOpenProtection)
                            }
                            else -> {
                                Text(stringResource(R.string.no_apps_found), style = MaterialTheme.typography.bodyLarge, color = RuwanoLightGray)
                                // A search that found nothing offers the way back to the whole list (Pencil and Paper,
                                // empty states), not only the small cross at the end of the search field.
                                if (query.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    com.ruwano.launcher.ui.TextAction(stringResource(R.string.clear_search)) { query = "" }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppInfo, onOpen: (AppInfo) -> Unit, onLongPress: (AppInfo) -> Unit, openLabel: String, optionsLabel: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClickLabel = openLabel,
                // A button for TalkBack, like every other row that does something (audit A2).
                role = androidx.compose.ui.semantics.Role.Button,
                onLongClickLabel = optionsLabel,
                onClick = { onOpen(app) },
                onLongClick = { onLongPress(app) },
            )
            // No side inset: names (or icons) start on the search field's edge, one column down the page.
            .padding(vertical = 10.dp),
    ) {
        AppIcon(app.packageName, app.label)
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

/**
 * The emergency dialer, from the break and bedtime pages: Android's own emergency screen where the phone has one, else
 * the phone app's keypad. The phone app is let through for the trusted call's short while first ([BedtimeNow.grantCall]),
 * since on some phones the emergency screen is part of it.
 */
private fun openEmergencyDialer(context: Context) {
    com.ruwano.launcher.data.BedtimeNow.grantCall()
    val keypad = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val emergency = systemEmergencyDialer(context)
    if (emergency == null) {
        runCatching { context.startActivity(keypad) }
        return
    }
    runCatching { context.startActivity(emergency) }.onFailure { runCatching { context.startActivity(keypad) } }
}

/**
 * Android's own emergency screen, pinned to the app that came with the phone. Its action is not a standard one, so any
 * installed app could declare it and open in its place; only apps that came with the phone are asked. Null when the
 * phone has none: the keypad is opened instead.
 */
private fun systemEmergencyDialer(context: Context): Intent? {
    val probe = Intent(EMERGENCY_DIAL_ACTION)
    val match = runCatching {
        // Only what a plain startActivity could open: a system app's exported screen with the default category.
        val flags = android.content.pm.PackageManager.MATCH_SYSTEM_ONLY or android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
        context.packageManager.queryIntentActivities(probe, flags)
    }.getOrNull()?.firstOrNull { it.activityInfo.exported }?.activityInfo ?: return null
    return probe.setClassName(match.packageName, match.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** The emergency screen's action on most phones; declared in the manifest's queries so the system app can be seen. */
private const val EMERGENCY_DIAL_ACTION = "com.android.phone.EmergencyDialer.DIAL"

/** A looser daily limit set from Home in Guardian mode never starts sooner than this, even just before midnight. */
private const val LIMIT_MIN_WAIT_MS = 90L * 60 * 1000
