package com.ruwano.launcher.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.BlockKind
import com.ruwano.launcher.BlockedActivity
import com.ruwano.launcher.MainActivity
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppVisibility
import com.ruwano.launcher.core.Decision
import com.ruwano.launcher.core.ForegroundPolicy
import com.ruwano.launcher.core.ForegroundVerdict
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.core.InAppLinks
import com.ruwano.launcher.core.LinkClosing
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.PendingScreen
import com.ruwano.launcher.core.PendingTargets
import com.ruwano.launcher.core.SettingsGuard
import com.ruwano.launcher.core.TimeLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the Settings guard reports about itself. Android can list the service as switched on while it is
 * not running (after a crash or a forced stop, until it is switched off and on again). The screens must
 * not show "On" for a guard that blocks nothing (user test 2, P13), so they read [connected] too.
 */
object GuardState {
    private val _connected = MutableStateFlow(false)

    /** True while Android has the guard service bound in this process. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    /** Short windows opened by the guardian from the PIN-protected Protection screen. */
    val pass = GuardPass { SystemClock.elapsedRealtime() }

    /** Where the PIN holder was heading when the "not available" page stopped them (see PendingScreen). */
    val pending = PendingTargets { SystemClock.elapsedRealtime() }

    /** The app in front when its links are closed, else null. Read by the website filter ([com.ruwano.launcher.core.LinkSites]). */
    @Volatile internal var linksClosedInFront: String? = null

    /** The app last opened from Ruwano's Home, until the guard sees the next screen ([com.ruwano.launcher.core.LinkTabs]). */
    @Volatile internal var launched: String? = null

    /** The guard instance that marked itself connected last. */
    private var owner: Any? = null

    /** [who] is connected. An event counts too: Android delivers events only to a connected service. */
    @Synchronized
    internal fun markConnected(who: Any) {
        owner = who
        _connected.value = true
    }

    /**
     * [who] is going away. A late onUnbind or onDestroy of an older copy must not clear the mark a newer copy set:
     * after an update, Protection said "Not working" while the guard was receiving events (phone test of 0.6.14).
     */
    @Synchronized
    internal fun markDisconnected(who: Any) {
        if (owner != null && owner !== who) return
        owner = null
        _connected.value = false
        linksClosedInFront = null
    }
}

/**
 * Another home app is covered only after it has replaced Ruwano as the home app. While Ruwano is the home
 * app, the phone's own launcher comes to the front only to draw system screens such as Recents, and those
 * must keep working on every phone. The check asks Android, so it runs only for a home-app package.
 */
private fun homesToCover(context: Context, pkg: String?, otherHomes: Set<String>): Set<String> =
    if (pkg != null && pkg in otherHomes && !AppRepository.isDefaultHome(context)) otherHomes else emptySet()

/** Opt-in strong layer (brief 9): what is switched on, and whether Android has granted what it needs. */
object StrongLayer {
    private const val FILE = "ruwano_strong"
    private const val KEY_WATCHER = "watcher"
    private const val KEY_WATCHER_OFF_AT = "watcher_off_at"
    private const val KEY_LOST_NOTICED = "watcher_lost_noticed"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun watcherWanted(c: Context) = prefs(c).getBoolean(KEY_WATCHER, false)

    fun hasUsageAccess(c: Context): Boolean {
        val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        } else {
            @Suppress("DEPRECATION") // the only form before API 29
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasOverlay(c: Context) = Settings.canDrawOverlays(c)

    /** Switched on in Android's Accessibility settings. This alone does not mean it is running. */
    fun guardEnabled(c: Context): Boolean {
        val flat = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(c, SettingsGuardService::class.java)
        // The full or the short form ("pkg/.Class"): some phones and adb write the short one (council review).
        return flat.split(':').any { ComponentName.unflattenFromString(it.trim()) == me }
    }

    /**
     * Switched on and really running. Right after the app starts Android needs a moment to connect the service:
     * for the first few seconds a guard that is switched on but not connected yet is unknown (null), never "on".
     */
    fun guardWorking(c: Context): Boolean? {
        if (!guardEnabled(c)) return false
        if (GuardState.connected.value) return true
        return if (guardGraceLeftMs() > 0) null else false
    }

    /** How long the guard may still take to connect after the app started; 0 once that time is over. */
    fun guardGraceLeftMs(): Long =
        (CONNECT_GRACE_MS - (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime())).coerceAtLeast(0L)

    private const val CONNECT_GRACE_MS = 5_000L

    fun watcherRunning(c: Context): Boolean = watcherWanted(c) && hasUsageAccess(c) && hasOverlay(c)

    fun startWatcher(c: Context) {
        prefs(c).edit().putBoolean(KEY_WATCHER, true).remove(KEY_WATCHER_OFF_AT).apply()
        ensure(c)
    }

    /** Self-lock: when the wait before the watcher goes off ends (guarded time), or null when none runs. */
    fun watcherOffAt(c: Context): Long? = prefs(c).getLong(KEY_WATCHER_OFF_AT, 0L).takeIf { it > 0L }

    /** Starts the wait. A second request does not restart or shorten it. */
    fun requestWatcherOff(c: Context) {
        if (!watcherWanted(c)) return
        stopWatcher(c)
    }

    fun cancelWatcherOff(c: Context) {
        prefs(c).edit().remove(KEY_WATCHER_OFF_AT).apply()
    }

    /** Ends a wait that is over. Returns true when the watcher was turned off. */
    fun settleWatcherOff(c: Context): Boolean {
        val at = watcherOffAt(c) ?: return false
        // A Self-lock wait left over in Guardian mode is called off, never carried out ([LooseningWaits]).
        if (LooseningWaits.dropLeftovers(c)) return false
        when (LooseningConfirm.state(c, at)) {
            LooseningConfirm.State.Waiting, LooseningConfirm.State.NeedsConfirm -> return false
            // Not confirmed in time: the watcher stays on.
            LooseningConfirm.State.Missed -> { cancelWatcherOff(c); return false }
            LooseningConfirm.State.Confirmed -> Unit
        }
        stopWatcher(c)
        return true
    }

    fun stopWatcher(c: Context) {
        prefs(c).edit().putBoolean(KEY_WATCHER, false).remove(KEY_WATCHER_OFF_AT).apply()
        val app = c.applicationContext
        val intent = Intent(app, ForegroundWatcherService::class.java)
        // A start still on its way must reach startForeground before the service ends, or Android ends the whole
        // app (audit R3): the stop then goes the same way as the start and the service ends itself.
        if (ForegroundWatcherService.starting && startServiceSafely(app, intent.setAction(STOP_ACTION), "App watcher stop")) return
        app.stopService(intent)
    }

    /** Start the watcher when it is wanted and Android has granted both special accesses. */
    /**
     * Wanted, not being turned off, but a permission it needs was taken away in Android settings: it cannot run, and
     * it never says so on its own. The person is told once per loss, by a notice and on the Protection page.
     */
    fun watcherLost(c: Context): Boolean =
        watcherWanted(c) && watcherOffAt(c) == null && !(hasUsageAccess(c) && hasOverlay(c))

    /** Posts the lost-watcher notice once per loss, and clears it once the watcher can run again. */
    fun noticeIfLost(c: Context) {
        val p = prefs(c)
        if (watcherLost(c)) {
            if (p.getBoolean(KEY_LOST_NOTICED, false)) return
            p.edit().putBoolean(KEY_LOST_NOTICED, true).apply()
            ActivityStore.record(c, com.ruwano.launcher.core.ActivityKind.WatcherLost)
            showWatcherLostNotice(c)
        } else if (p.getBoolean(KEY_LOST_NOTICED, false)) {
            p.edit().remove(KEY_LOST_NOTICED).apply()
            clearWatcherLostNotice(c)
        }
    }

    fun ensure(c: Context) {
        noticeIfLost(c)
        // Already running: starting it again only repeated its start on the main thread at every Home press.
        if (ForegroundWatcherService.alive) return
        if (!watcherRunning(c)) return
        ForegroundWatcherService.starting = true
        if (!startServiceSafely(c, Intent(c.applicationContext, ForegroundWatcherService::class.java), "App watcher")) {
            ForegroundWatcherService.starting = false
        }
    }
}

/**
 * Polls which app is in front (Usage Access) and covers an app that should not be open with a calm screen
 * (overlay). It also catches launches from notifications, Recents and shortcuts, which the launcher cannot see.
 * It reads package names only: no content, no screenshots, nothing stored.
 */
class ForegroundWatcherService : Service() {
    // Latin digits in every language (see LatinDigits). Only the resources: the base context stays Android's.
    private val latinDigits = com.ruwano.launcher.data.LatinDigitsContext.Cache()
    override fun getResources(): android.content.res.Resources = latinDigits.of(baseContext, super.getResources())

    /** Overlay views are touched on the main thread only. */
    private val main = Handler(Looper.getMainLooper())

    /** Polling (usage events, app list) runs on its own thread so it never delays the launcher's frames. */
    private val worker = HandlerThread("ruwano-watcher").apply { start() }
    private val background = Handler(worker.looper)
    private var overlay: LinearLayout? = null

    /** Set in onDestroy; a poll still running on the worker must not attach an overlay afterwards. */
    @Volatile private var destroyed = false
    private var appsSource: List<AppInfo>? = null
    private var apps: Map<String, AppInfo> = emptyMap()
    private var otherHomes: Set<String> = emptySet()

    /** The watcher's own app list, used only while [AppCatalog] has none. Worker thread only. */
    private var coldList: List<AppInfo> = emptyList()
    private var coldAt = 0L

    /** The app in front, remembered between polls (Android reports only changes). */
    @Volatile private var front: String? = null

    /** The first poll after a start looked back [LONG_LOOK_MS]; later ones only [SHORT_LOOK_MS]. Worker thread only. */
    private var lookedBack = false
    private var overlayKind: ForegroundVerdict? = null
    private var lastPageKey: String? = null
    private var lastPageAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            try {
                poll()
            } catch (e: RuntimeException) {
                // One bad poll must not stop the watcher; the next poll runs in a second.
                Log.w(TAG, "App watcher poll failed", e)
            }
            // Screen off: no app is in front, so a slower check is enough. It never stops, so a missed
            // screen-on broadcast cannot leave the watcher asleep.
            if (!destroyed) background.postDelayed(this, if (power?.isInteractive == false) POLL_OFF_MS else POLL_MS)
        }
    }

    private val screenOn = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (destroyed) return
            background.removeCallbacks(tick)
            background.post(tick)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = android.content.IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_USER_PRESENT) }
        val notExported = androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        runCatching { androidx.core.content.ContextCompat.registerReceiver(this, screenOn, filter, notExported) }
            .onFailure { Log.w(TAG, "Screen-on receiver failed", it) }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        starting = false
        val ok = startForegroundNotice(this)
        if (!ok || intent?.action == STOP_ACTION) {
            stopSelf()
            return START_NOT_STICKY
        }
        alive = true
        current = this
        background.removeCallbacks(tick)
        background.post(tick)
        return START_STICKY
    }

    private val power by lazy { getSystemService(android.os.PowerManager::class.java) }

    /** When the special accesses were last asked of Android, and the answer. See [PERMS_CHECK_MS]. */
    private var permsCheckedAt = 0L
    private var permsOk = false

    /** Switched off in Ruwano: seen at once (read from memory). An access taken away in Android: within seconds. */
    private fun allowed(): Boolean {
        val tick = SystemClock.elapsedRealtime()
        if (permsCheckedAt == 0L || tick - permsCheckedAt >= PERMS_CHECK_MS) {
            permsCheckedAt = tick
            permsOk = StrongLayer.hasUsageAccess(this) && StrongLayer.hasOverlay(this)
        }
        return StrongLayer.watcherWanted(this) && permsOk
    }

    private fun poll() {
        // Screen off: no app can be in front. The next poll after the screen comes on (within a second) checks.
        if (power?.isInteractive == false) return
        StrongLayer.settleWatcherOff(this)
        if (!allowed()) {
            main.post { hideOverlay() }
            // Stopped by a permission taken away, not by the person: said, never silent.
            StrongLayer.noticeIfLost(this)
            stopSelf()
            return
        }
        val engine = LockEngineProvider.get(applicationContext)
        val mode = engine.mode ?: Mode.Test
        val now = WaitClock.now(applicationContext)
        // The shared catalog is kept current by package broadcasts; rebuild the lookup only when it changes.
        var list = AppCatalog.apps.value
        // Cold start: load here (this is the worker thread) rather than let apps through while it loads.
        if (list.isEmpty()) list = coldApps()
        if (list !== appsSource) {
            appsSource = list
            apps = list.associateBy { it.packageName }
            otherHomes = AppRepository.otherHomePackages(this)
        }
        // A filter that was disconnected from Android's VPN screens comes back on its own (user test 2, P11), in every
        // mode: in Self-lock, turning the filter off waits (and asks again) inside Ruwano, and Disconnect skipped that
        // wait; the periodic check already restarted it within 15 minutes. This is Ruwano's own app watcher, not the
        // Settings guard: the guard (accessibility) still acts in Guardian mode only.
        VpnController.ensureThrottled(this)
        val gate = com.ruwano.launcher.core.Gate.healthy(
            AppPrefsStore.prefs.value.dnsEnabled,
            VpnStatus.running.value,
            VpnStatus.lookupsReachFilter.value == false,
        )
        // After a restart nothing is remembered: look further back once, so an app left open before the restart (a
        // video playing) is still judged when bedtime or a limit begins (council review).
        val fg = foregroundScreen()
        if (fg != null) front = fg.first
        // A chosen app opened while the screen cover is off gets a reminder (only then are the events read twice).
        if (com.ruwano.launcher.data.screen.CoverReminder.wanted(this)) com.ruwano.launcher.data.screen.FrontApp.poll(this)
        // Nothing came to the front lately: the app still in front is judged again. Otherwise an app left open on one
        // page stayed usable once bedtime, a break or a closed gate began (council review, 2026-12-09).
        val judged = fg?.first ?: front
        var verdict = judge(judged, fg?.second, apps, homesToCover(this, judged, otherHomes), mode, gate, now)
        if (verdict == ForegroundVerdict.Ignore) {
            // Daily limits are checked against the app that is in front, even when nothing changed recently.
            val pkg = front
            val limit = limitOf(pkg, apps, AppPrefsStore.prefs.value, now)
            if (pkg != null && limit != null) {
                when (val st = TimeLimits.state(limit, UsageToday.usedMs(this, pkg))) {
                    TimeLimits.State.Used -> verdict = ForegroundVerdict.TimeUp
                    is TimeLimits.State.Warn -> UsageToday.warnOnce(this, pkg, apps[pkg]?.label ?: pkg, st.leftMs)
                    else -> Unit
                }
            }
        }
        val page = pageFor(verdict, fg?.first ?: front, mode, gate, now)
        main.post {
            if (destroyed) return@post
            if (verdict == ForegroundVerdict.Ignore) {
                if (fg != null || overlayKind == ForegroundVerdict.TimeUp) hideOverlay()
            } else {
                showOverlay(verdict, page.app, mode == Mode.Guardian, page.untilMs, page.gateClosed)
            }
        }
    }

    /**
     * The watcher's own app list while [AppCatalog] has none, read at most once a minute. Read on every poll, it
     * read every app's name and the home apps each second while the shared list stayed empty. The minute still
     * brings in an app installed meanwhile.
     */
    private fun coldApps(): List<AppInfo> {
        val now = SystemClock.elapsedRealtime()
        if (coldList.isEmpty() || now - coldAt >= COLD_RELOAD_MS) {
            coldList = AppRepository.loadApps(this)
            coldAt = now
        }
        return coldList
    }

    /** The package and screen class that came to the front last, or null when nothing changed recently. */
    private fun foregroundScreen(): Pair<String, String?>? {
        val lookMs = if (lookedBack) SHORT_LOOK_MS else LONG_LOOK_MS
        lookedBack = true
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = usm.queryEvents(end - lookMs, end)
        val e = UsageEvents.Event()
        var last: Pair<String, String?>? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> last = e.packageName to e.className
                // On the long look, a screen that was left since is not the one in front.
                UsageEvents.Event.ACTIVITY_PAUSED -> if (lookMs > SHORT_LOOK_MS && last?.first == e.packageName && last.second == e.className) last = null
            }
        }
        return last
    }

    /**
     * One surface for a closed app (BL-01): this window is a plain black curtain with no text or button. It only
     * hides the closed app until Ruwano's own "not available" page ([BlockedActivity]) comes up, and that page
     * takes it down in onResume. Two pages with different words for one event read as something broken.
     */
    private fun showOverlay(verdict: ForegroundVerdict, app: AppInfo?, guardian: Boolean, untilMs: Long?, gateClosed: Boolean) {
        if (overlay == null) {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val curtain = LinearLayout(this).apply { setBackgroundColor(Color.BLACK) }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.OPAQUE,
            )
            try {
                wm.addView(curtain, lp)
                overlay = curtain
                com.ruwano.launcher.data.screen.OwnScreens.watcherOverlay = true
            } catch (e: RuntimeException) {
                // Usually the overlay permission was withdrawn; the next poll then reports the watcher as off.
                Log.w(TAG, "Could not show the cover screen", e)
            }
        }
        // Kept up to date while the curtain stays up: a curtain that went up for a closed app and is still up when a
        // daily limit runs out was remembered as the closed app's, so it stayed after the limit no longer applied.
        if (overlay != null) overlayKind = verdict
        // Debounce (BL-02): the same app reported again within a few seconds does not open the page again.
        val key = (app?.packageName ?: verdict.name)
        val tick = SystemClock.elapsedRealtime()
        if (key == lastPageKey && tick - lastPageAt < PAGE_DEBOUNCE_MS) return
        lastPageKey = key
        lastPageAt = tick
        val kind = when (verdict) {
            ForegroundVerdict.Paused -> BlockKind.Paused
            ForegroundVerdict.OtherHome -> BlockKind.OtherHome
            ForegroundVerdict.TimeUp -> BlockKind.TimeUp
            else -> blockKindFor(app, gateClosed)
        }
        try {
            // Ruwano holds "display over other apps", which lets it open its page from the background.
            startActivity(BlockedActivity.intent(this, kind, guardian, app, untilMs))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not open the not-available page; going Home", e)
            hideOverlay()
            runCatching { startActivity(MainActivity.homeIntent(this)) }
        }
    }

    private fun hideOverlay() {
        val v = overlay ?: return
        try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Cover screen was already removed", e)
        }
        overlay = null
        com.ruwano.launcher.data.screen.OwnScreens.watcherOverlay = false
        overlayKind = null
    }

    private class Page(val app: AppInfo?, val untilMs: Long?, val gateClosed: Boolean)

    private fun pageFor(verdict: ForegroundVerdict, pkg: String?, mode: Mode, gate: Boolean, now: Long): Page {
        val app = pkg?.let { apps[it] }
        val prefs = AppPrefsStore.prefs.value
        val until = if (verdict == ForegroundVerdict.Paused && pkg != null) pausedUntilOf(pkg, prefs, now) else null
        val gateClosed = verdict == ForegroundVerdict.NotAvailable && app != null &&
            AppVisibility.decide(app, prefs, mode, gate, now) == Decision.GateClosed
        return Page(app, until, gateClosed)
    }

    override fun onDestroy() {
        destroyed = true
        alive = false
        current = null
        runCatching { unregisterReceiver(screenOn) }
        background.removeCallbacks(tick)
        worker.quitSafely()
        hideOverlay()
        super.onDestroy()
    }

    companion object {
        private const val POLL_MS = 1000L
        private const val POLL_OFF_MS = 5000L
        private const val SHORT_LOOK_MS = 15_000L
        private const val LONG_LOOK_MS = 3L * 3600 * 1000

        /**
         * Usage access and "display over other apps" are asked of Android this often, not on every poll: two
         * calls into Android a second, all day, for an answer that changes only in Android's settings.
         */
        private const val PERMS_CHECK_MS = 5_000L

        /** The same closed app reported again within this time does not open the page again (BL-02). */
        private const val PAGE_DEBOUNCE_MS = 3_000L

        /** How often the watcher's own app list is read again while the shared one is still empty. */
        private const val COLD_RELOAD_MS = 60_000L

        /** True while the service runs; it is one of the services that keep the shared notice up. */
        @Volatile var alive = false
            private set

        /** A start was asked and has not reached [onStartCommand] yet. */
        @Volatile var starting = false

        @Volatile private var current: ForegroundWatcherService? = null

        /** Ruwano's "not available" page is up: the black curtain under it comes down (BL-01). */
        fun pageShown() {
            val s = current ?: return
            s.main.post { s.hideOverlay() }
        }
    }
}

/**
 * The settings guard (brief 9.2, D-14). When an app that is not available comes to the front, or, in
 * Guardian mode only, an Android screen that can switch protection off or an install screen, it covers it
 * with Ruwano's own "not available" page, which stays until the person leaves it (user test 2, P14). It
 * reads package and window class names only, never on-screen text. In Self-lock mode it never covers an
 * Android Settings screen and never undoes what the person did there.
 */
class SettingsGuardService : AccessibilityService() {
    // Latin digits in every language (see LatinDigits). Only the resources: the base context stays Android's.
    private val latinDigits = com.ruwano.launcher.data.LatinDigitsContext.Cache()
    override fun getResources(): android.content.res.Resources = latinDigits.of(baseContext, super.getResources())

    // Cache only the app catalog: non-launchable system surfaces (including keyboards) are never gated.
    private var appsSource: List<AppInfo>? = null
    private var apps: Map<String, AppInfo> = emptyMap()

    /** Written by the guard's own thread (see refreshApps), read on the main one. */
    @Volatile private var otherHomes: Set<String> = emptySet()

    override fun onServiceConnected() {
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            // Every window change: with 100 ms Android sent only the last one, and a guarded page followed at once by
            // a dialog or the keyboard was never seen. One event type only, so this costs little.
            notificationTimeout = 0
            flags = 0
        }
        GuardState.markConnected(this)
        // Android 12+: the screen cover draws its covers as this service's windows, which Android draws fully.
        com.ruwano.launcher.data.screen.CoverHost.guardUp(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        GuardState.markDisconnected(this)
        com.ruwano.launcher.data.screen.CoverHost.guardDown(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        GuardState.markDisconnected(this)
        com.ruwano.launcher.data.screen.CoverHost.guardDown(this)
        reminders.shutdownNow()
        forgetJudged()
        recheckHandler.removeCallbacks(linkBack)
        drawnPages.stop()
        super.onDestroy()
    }

    /**
     * The app window judged last, judged again every [RECHECK_MS] while the screen is on. Full-screen playback sends no
     * new window event, so an app opened a minute before bedtime, a break or the end of its daily time stayed usable;
     * the app watcher re-judges, but it is optional and missing on Go phones (council review). Ruwano's own
     * windows clear it; the app watcher and the lock screen pause it. Main thread only.
     */
    private var lastJudged: Pair<String, String?>? = null
    private val recheckHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val recheck = object : Runnable {
        override fun run() {
            val (pkg, cls) = lastJudged ?: return
            // The app watcher, when it runs, already judges the app in front every second: nothing to add. On the lock
            // screen the app judged last is not in front, and closing it there opened the page behind the keyguard
            // (code review, 2026-12-16).
            // A guarded Settings page let through for a step is looked at in any case: the watcher does not know these pages,
            // and with no new window it stayed usable after its pass had ended (the screen off, or the time over).
            val step = passedPage
            val due = (if (step != null) !SystemScreenPass.justReturned() else !ForegroundWatcherService.alive) &&
                getSystemService(android.os.PowerManager::class.java)?.isInteractive == true &&
                getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked != true
            if (due) {
                try {
                    if (step != null) handle(step.pkg, step.cls, step.title) else handle(pkg, cls, null)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Settings guard could not check the open app again", e)
                }
            }
            if (lastJudged != null) recheckHandler.postDelayed(this, RECHECK_MS)
        }
    }

    private fun rememberJudged(pkg: String, cls: String?) {
        val was = lastJudged
        lastJudged = pkg to cls
        if (was == null) recheckHandler.postDelayed(recheck, RECHECK_MS)
    }

    private fun leavesStep(pkg: String, cls: String?): Boolean = com.ruwano.launcher.core.SystemPass.leavesStep(
        pkg, listed = pkg in apps, essential = apps[pkg]?.essential == true, otherHome = pkg in otherHomes, recents = InAppLinks.isRecents(cls),
    )

    private class PassedPage(val pkg: String, val cls: String?, val title: String?)

    /** The guarded Settings page in front that only a pass keeps open. Main thread only. */
    private var passedPage: PassedPage? = null

    /** [guarded]: this page would be closed without a pass. A dialog over the page, or the keyboard, is not another page. */
    private fun notePassed(pkg: String, cls: String?, title: String?, guarded: Boolean) {
        val over = isActivityOf(pkg, cls) == false || (pkg == passedPage?.pkg && isActivityOf(pkg, cls) == null)
        if (guarded) passedPage = PassedPage(pkg, cls, title) else if (!over) passedPage = null
    }

    private fun forgetJudged() {
        lastJudged = null
        passedPage = null
        recheckHandler.removeCallbacks(recheck)
    }

    /** The last screen (activity) that came to the front: not the keyboard, a dialog or a cover. Main thread only. */
    private var screenInFront: Pair<String, String?>? = null

    /** The app a browser tab in front belongs to. Main thread only. */
    private val linkTabs = com.ruwano.launcher.core.LinkTabs()

    /** The in-app browser that is being closed, and the app it is in. Main thread only. */
    private val closingLink = LinkClosing(LINK_BACKS)
    private var closingFor: String? = null
    private var closingInGuardian = false

    private val linkBack = Runnable { pressLinkBack() }

    /**
     * Closes the browser inside a chosen app by going back, as the person would, so the app itself stays open. A page
     * over it instead would leave the browser waiting in the app: it came back each time the app was opened.
     */
    private fun closeInAppLink(pkg: String, className: String?, guardian: Boolean) {
        val screen = pkg to className
        if (closingLink.on || screenInFront != screen || !isClosedLink(screen)) return
        closingLink.start(screen)
        closingFor = if (SettingsGuard.isInAppBrowserTab(className)) linkTabs.owner else pkg
        closingInGuardian = guardian
        pressLinkBack()
    }

    /** Whether [screen] is a browser inside an app whose links are closed. */
    private fun isClosedLink(screen: Pair<String, String?>): Boolean {
        val (pkg, className) = screen
        val chosen = AppPrefsStore.prefs.value.linksClosedIn
        if (chosen.isEmpty() || !InAppLinks.isWebScreen(className) && !SettingsGuard.isInAppBrowserTab(className)) return false
        val starts = runCatching { packageManager.getLaunchIntentForPackage(pkg)?.component?.className }.getOrNull() == className
        return InAppLinks.closes(chosen, pkg, className, linkTabs.owner, starts)
    }

    private fun pressLinkBack() {
        if (!closingLink.on) return
        val app = closingFor?.let { apps[it] }
        // The first Back can only put the keyboard away, or go to the page before in the same browser.
        when (closingLink.next(screenInFront, ::isClosedLink)) {
            LinkClosing.Next.Closed -> tellLinkClosed(app)
            LinkClosing.Next.GiveUp -> block(BlockKind.InAppLink, closingInGuardian, app)
            LinkClosing.Next.Back ->
                if (performGlobalAction(GLOBAL_ACTION_BACK)) {
                    recheckHandler.postDelayed(linkBack, LINK_BACK_MS)
                } else {
                    closingLink.stop()
                    block(BlockKind.InAppLink, closingInGuardian, app)
                }
        }
    }

    private fun tellLinkClosed(app: AppInfo?) {
        app ?: return
        val text = getString(com.ruwano.launcher.R.string.links_closed_toast, app.label)
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()
    }

    /** Web pages a chosen app draws inside its own screen, which has an ordinary name. */
    private val drawnPages = DrawnPages(
        service = this,
        inFront = { screenInFront?.first },
        closing = { tellLinkClosed(apps[it]) },
        stuck = { block(BlockKind.InAppLink, LockEngineProvider.get(this).mode == Mode.Guardian, apps[it]) },
    )

    private fun watchDrawnPages() {
        val app = screenInFront?.first?.takeIf { it in AppPrefsStore.prefs.value.linksClosedIn }
        GuardState.linksClosedInFront = app
        drawnPages.watch(app)
    }

    /** Cover reminders run here, off the main thread that handles window events. */
    private val reminders = java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "ruwano-guard-bg") }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        // Proof that Android has this service connected. Before this, the mark came only from onServiceConnected
        // and could be missing after an update while the guard worked (phone test of 0.6.14, Android 9).
        if (!GuardState.connected.value) GuardState.markConnected(this)
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            // The screen's own page ([closeInAppLink]) is closed by its name already.
            if (!closingLink.on) drawnPages.event(event)
            return
        }
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) {
            val cls = event.className?.toString()
            // A Ruwano screen is in front now, the "not available" page too: judging the app behind it again opened that
            // page again every few seconds while it was up (code review, 2026-12-16). Cover windows are not screens.
            if (isActivityOf(pkg, cls) == true) {
                forgetJudged()
                screenInFront = null
                linkTabs.home()
                GuardState.launched = null
                watchDrawnPages()
            }
            return
        }
        val screenClass = event.className?.toString()
        if (isActivityOf(pkg, screenClass) == true) {
            screenInFront = pkg to screenClass
            if (leavesStep(pkg, screenClass)) SystemScreenPass.leftForAnotherApp()
            watchDrawnPages()
            // A system screen over an app (a permission question, the list of apps to open a link with) is not an app; Recents
            // is drawn by the phone's own home app, which is not in the list either, and it does lead to another app.
            if (apps.isEmpty() || pkg in apps || InAppLinks.isRecents(screenClass)) {
                linkTabs.screen(pkg, screenClass, GuardState.launched)
                GuardState.launched = null
            }
        }
        // An app chosen for the screen cover opened while the cover is off: a reminder (see CoverReminder).
        val appContext = applicationContext
        reminders.execute {
            runCatching { com.ruwano.launcher.data.screen.CoverReminder.opened(appContext, pkg) }
                .onFailure { Log.w(TAG, "Cover reminder failed", it) }
        }
        try {
            handle(pkg, event.className?.toString(), event.text?.firstOrNull()?.toString())
        } catch (e: RuntimeException) {
            // One bad event must not stop the guard: Android would then list it as on while it does nothing.
            Log.w(TAG, "Settings guard could not check a window", e)
        }
    }

    /** Titles of the guarded Settings pages, per Settings package and language. Read once, then from memory. */
    private var titlesFor: Pair<String, java.util.Locale>? = null
    private var titles: Map<String, com.ruwano.launcher.core.GuardedPage> = emptyMap()

    private fun guardedTitles(settingsPkg: String): Map<String, com.ruwano.launcher.core.GuardedPage> {
        // Settings shows the phone's language, not Ruwano's own (Android 13+ lets Ruwano have another one): read in
        // Ruwano's, no title matched and the guarded pages opened from Settings search (council review, 2026-12-09).
        val system = android.content.res.Resources.getSystem().configuration
        val locale = system.locales[0]
        val key = settingsPkg to locale
        if (titlesFor == key) return titles
        val found = HashMap<String, com.ruwano.launcher.core.GuardedPage>()
        runCatching {
            val res = settingsResources(settingsPkg, system)
            for ((page, names) in SettingsGuard.titleResources) {
                for (name in names) {
                    @android.annotation.SuppressLint("DiscouragedApi")
                    val id = res.getIdentifier(name, "string", settingsPkg)
                    if (id != 0) runCatching { res.getString(id) }.getOrNull()?.trim()?.lowercase()?.let { found[it] = page }
                }
            }
        }.onFailure { Log.w(TAG, "Settings titles could not be read", it) }
        // A service's own on/off page is titled with the service's name: Ruwano's own services, never others.
        runCatching {
            val am = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            am?.installedAccessibilityServiceList
                ?.filter { it.resolveInfo.serviceInfo.packageName == packageName }
                ?.forEach { found[it.resolveInfo.loadLabel(packageManager).toString().trim().lowercase()] = com.ruwano.launcher.core.GuardedPage.Accessibility }
        }
        titles = found
        titlesFor = key
        return found
    }

    /** [settingsPkg]'s strings in the phone's language; Android's own lookup gives them in Ruwano's language. */
    private fun settingsResources(settingsPkg: String, system: android.content.res.Configuration): android.content.res.Resources {
        val conf = android.content.res.Configuration(resources.configuration).apply { setLocales(system.locales) }
        return runCatching { createPackageContext(settingsPkg, 0).createConfigurationContext(conf).resources }
            .getOrElse { packageManager.getResourcesForApplication(settingsPkg) }
    }

    /** Guardian mode only, Settings only: the page a window's title names. */
    private fun titlePageOf(pkg: String, title: String?, guardian: Boolean): com.ruwano.launcher.core.GuardedPage? =
        if (guardian && pkg.contains("settings", ignoreCase = true)) SettingsGuard.pageOf(title, guardedTitles(pkg)) else null

    private fun handle(pkg: String, className: String?, title: String?) {
        val mode = LockEngineProvider.get(this).mode ?: return
        val guardian = mode == Mode.Guardian
        // Guardian mode: a filter that was disconnected from Android's VPN screens comes back on its own
        // (user test 2, P11). In Self-lock mode the guard does not undo it; the person sees the OFF notice.
        if (guardian) VpnController.ensureThrottled(this)
        val pass = GuardState.pass

        if (SettingsGuard.shouldBlockInstall(pkg, className, guardian, pass.active(GuardPass.Kind.Install))) {
            return block(BlockKind.Install, guardian)
        }
        // A binder call: only for the one screen that needs it.
        val adminActive = SettingsGuard.isDeviceAdminAdd(className) && DeviceProtection.status(this) != UninstallGuard.Off
        val lookupsBypass = VpnStatus.lookupsReachFilter.value == false
        fun settingsBlocked(allowUsageAccess: Boolean, allowAccessibility: Boolean, allowOverlay: Boolean) = SettingsGuard.shouldBlock(
            packageName = pkg,
            className = className,
            guardian = guardian,
            allowUsageAccess = allowUsageAccess,
            allowAccessibility = allowAccessibility,
            allowOverlay = allowOverlay,
            adminActive = adminActive,
            lookupsBypass = lookupsBypass,
            titlePage = titlePageOf(pkg, title, guardian),
        )
        val usageAllowed = pass.active(GuardPass.Kind.UsageAccess)
        val accessibilityAllowed = pass.active(GuardPass.Kind.Accessibility)
        val overlayAllowed = pass.active(GuardPass.Kind.Overlay)
        val blockSettings = settingsBlocked(usageAllowed, accessibilityAllowed, overlayAllowed)
        // The home-app picker closes only while Ruwano is the home app; otherwise it is needed to fix that. Not during the
        // step itself either: choosing Ruwano there made it the home app, and the page closed on the person at once.
        val blockHomePicker = !SystemScreenPass.active() && SettingsGuard.isHomeSettings(pkg, className) && SettingsGuard.shouldBlockHomePicker(
            pkg, className, guardian, AppRepository.isDefaultHome(this),
        )
        if (blockSettings || blockHomePicker) {
            // The screen the PIN holder was heading to: the one whose window would let this one through.
            val heading = when {
                !blockSettings -> PendingScreen.None
                !settingsBlocked(true, accessibilityAllowed, overlayAllowed) -> PendingScreen.UsageAccess
                !settingsBlocked(usageAllowed, true, overlayAllowed) -> PendingScreen.Accessibility
                !settingsBlocked(usageAllowed, accessibilityAllowed, true) -> PendingScreen.Overlay
                else -> PendingScreen.None
            }
            return block(BlockKind.Settings, guardian, screen = heading)
        }
        notePassed(pkg, className, title, guarded = settingsBlocked(false, false, false))

        // An overlay of the system interface (face unlock on the lock screen) is not an app being opened ([ForegroundPolicy.judgesWindow]).
        if (!ForegroundPolicy.judgesWindow(isSystemUiCached(pkg), isActivityOf(pkg, className))) return
        rememberJudged(pkg, className)
        if (!refreshApps()) return
        val prefs = AppPrefsStore.prefs.value
        val now = WaitClock.now(this)
        val gate = com.ruwano.launcher.core.Gate.healthy(prefs.dnsEnabled, VpnStatus.running.value, VpnStatus.lookupsReachFilter.value == false)
        val app = apps[pkg]
        when (judge(pkg, className, apps, homesToCover(this, pkg, otherHomes), mode, gate, now, prefs)) {
            ForegroundVerdict.Ignore ->
                if (timeUsedUp(pkg, limitOf(pkg, apps, prefs, now, className), app?.label ?: pkg)) {
                    block(BlockKind.TimeUp, guardian, app)
                } else {
                    closeInAppLink(pkg, className, guardian)
                }
            ForegroundVerdict.TimeUp -> block(BlockKind.TimeUp, guardian, app)
            ForegroundVerdict.OtherHome -> block(BlockKind.OtherHome, guardian)
            ForegroundVerdict.Paused -> block(BlockKind.Paused, guardian, app, pausedUntilOf(pkg, prefs, now))
            ForegroundVerdict.NotAvailable -> {
                val gateClosed = app != null && AppVisibility.decide(app, prefs, mode, gate, now) == Decision.GateClosed
                val kind = blockKindFor(app, gateClosed)
                // An app that is simply not approved: the PIN holder's next step is the approved-apps list.
                block(kind, guardian, app, screen = if (kind == BlockKind.App) PendingScreen.ApprovedApps else PendingScreen.None)
            }
        }
    }

    /**
     * True when [pkg] has used its time today. This runs on the main thread: the last counts, refreshed in the background.
     * The few minutes left are said here too: only the app watcher did, so with the guard alone the app closed in the middle
     * of use with no word (council, 2026-12-23).
     */
    private fun timeUsedUp(pkg: String, limitMin: Int?, label: String): Boolean {
        val state = TimeLimits.state(limitMin ?: return false, UsageToday.usedMsCached(this, pkg))
        // Off the main thread: it reads disk.
        if (state is TimeLimits.State.Warn) {
            reminders.execute { runCatching { UsageToday.warnOnce(applicationContext, pkg, label, state.leftMs) } }
        }
        return state == TimeLimits.State.Used
    }

    /**
     * Brings [apps] up to date. The shared list is empty until its first load ends (or for good, if every load
     * failed). Without it no app could be told apart and every one opened, so the guard then loads its own copy
     * off the main thread and returns false: this window is let through, the next ones are checked.
     */
    private fun refreshApps(): Boolean {
        val currentApps = AppCatalog.apps.value.ifEmpty { coldApps }
        if (currentApps.isEmpty()) {
            loadColdApps()
            return false
        }
        if (currentApps !== appsSource) {
            // A new list follows an install, an update or a removal.
            if (appsSource != null) forgetPackages()
            appsSource = currentApps
            apps = currentApps.associateBy { it.packageName }
            // Three package queries: on the guard's own thread, not the main one that handles every window change.
            val context = this
            reminders.execute { runCatching { otherHomes = AppRepository.otherHomePackages(context) } }
        }
        return true
    }

    /** The guard's own app list, used only while [AppCatalog] has none. */
    @Volatile private var coldApps: List<AppInfo> = emptyList()
    private val coldLoading = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun loadColdApps() {
        if (!coldLoading.compareAndSet(false, true)) return
        val appContext = applicationContext
        AppCatalog.refresh(appContext)
        reminders.execute {
            try {
                coldApps = AppRepository.loadApps(appContext)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Settings guard could not load the app list", e)
            } finally {
                coldLoading.set(false)
            }
        }
    }

    /**
     * Cover the screen with Ruwano's own page. Sending the person Home instead left no message at all, and
     * it raced with any cover that was already showing. Home is only the fallback when the page cannot open.
     */
    private fun block(
        kind: BlockKind,
        guardian: Boolean,
        app: AppInfo? = null,
        untilMs: Long? = null,
        screen: PendingScreen = PendingScreen.None,
    ) {
        try {
            startActivity(BlockedActivity.intent(this, kind, guardian, app, untilMs, screen))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show the not-available page; going Home", e)
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() = Unit
}

/**
 * The page for an app that is not available. An app of [com.ruwano.launcher.core.SharingApps] stays closed because of the
 * "Also close" switch, not because it is unapproved or hidden, so the page says that, not "ask the person with the PIN".
 */
private fun blockKindFor(app: com.ruwano.launcher.core.AppInfo?, gateClosed: Boolean): BlockKind = when {
    gateClosed -> BlockKind.Gate
    app != null && AppVisibility.rule(app, AppPrefsStore.prefs.value).closed -> BlockKind.Closed
    else -> BlockKind.App
}

/**
 * Phone, Camera and Settings are covered like any app, except during a call and for the Android settings screens Ruwano
 * itself just opened (see [SystemPass]). Both are read at the moment the foreground app is judged.
 */
private fun Context.systemPassed(pkg: String?, apps: Map<String, AppInfo>, className: String? = null): Boolean {
    if (com.ruwano.launcher.core.SystemPass.isSettingsPackage(pkg)) SystemScreenPass.settingsInFront()
    // Android's "confirm your screen lock" screen, asked for by an app (Ruwano's own Journal lock on Android 9 and
    // 10): it only checks the lock and opens nothing of Settings.
    if (pkg != null && com.ruwano.launcher.core.SystemPass.isLockCheck(pkg, className) && isSystemPackageCached(pkg)) return true
    val mode = getSystemService(android.media.AudioManager::class.java)?.mode
    val call = mode == android.media.AudioManager.MODE_IN_CALL || mode == android.media.AudioManager.MODE_RINGTONE
    // A call is always answerable: the phone's own call screen, and the default phone app Android rings through, pass
    // during a call even when that app was downloaded and is not approved. Covering it left a ringing call that could
    // not be answered.
    if (call && pkg != null && isCallScreen(pkg)) return true
    val essential = pkg != null && apps[pkg]?.essential == true
    if (!essential) return false
    val opened = SystemScreenPass.active() || SystemScreenPass.justReturned()
    return com.ruwano.launcher.core.SystemPass.covers(pkg, essential, call, opened, call && isCallApp(pkg))
}

/** Android's call screen, or the phone app Android rings through (the default dialer, wherever it came from). */
private fun Context.isCallScreen(pkg: String): Boolean {
    // By name only for the phone's own parts: a downloaded app named "...telecom..." is not a call screen.
    val named = pkg.contains("incallui", ignoreCase = true) || pkg.contains("telecom", ignoreCase = true)
    if (named && isSystemPackage(pkg)) return true
    return pkg == runCatching { getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
}

/** The phone app (the default dialer) or Android's call screen, which some phones keep in a package of its own. */
private fun Context.isCallApp(pkg: String?): Boolean {
    if (pkg == null) return false
    val dialer = runCatching { getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage }.getOrNull()
    if (pkg == dialer) return true
    // By name only for the phone's own parts: a downloaded app named "...dialer..." skipped bedtime during a call pass.
    val named = pkg.contains("incallui", ignoreCase = true) || pkg.contains("telecom", ignoreCase = true) ||
        pkg.contains("dialer", ignoreCase = true)
    return named && isSystemPackageCached(pkg)
}

/** [pkg] passes bedtime and a break: the phone app just after the trusted person's Call, or the clock app's alarm. */
private fun Context.heldPass(pkg: String?): Boolean = (BedtimeNow.callPassed() && isCallApp(pkg)) || isAlarmApp(pkg)

/** What the foreground policy says about [pkg]: nothing during a call or for a step Ruwano opened, else the app's rules. */
private fun Context.judge(
    pkg: String?,
    className: String?,
    apps: Map<String, AppInfo>,
    otherHomes: Set<String>,
    mode: Mode,
    gate: Boolean,
    now: Long,
    prefs: com.ruwano.launcher.core.AppPrefs = AppPrefsStore.prefs.value,
): ForegroundVerdict =
    if (systemPassed(pkg, apps, className)) {
        ForegroundVerdict.Ignore
    } else {
        val bedtime = BedtimeNow.active(this)
        // Asked only while something holds the apps: isAlarmApp asks AlarmManager, on every window change otherwise.
        val pass = (bedtime || prefs.stepAwayActive(now)) && heldPass(pkg)
        ForegroundPolicy.check(
            pkg, packageName, apps, prefs, mode, gate, now, otherHomes, className,
            unlistedUserApp = pkg != null && pkg !in apps && isUnlistedUserApp(pkg),
            // The phone app opened from the trusted person's Call passes for a short while (see BedtimeNow.grantCall).
            // The phone's own clock app passes too, so a morning alarm set inside bedtime rings and can be stopped.
            // A break passes the same two (owner, 2026-12-11).
            bedtimeNow = bedtime,
            heldPass = pass,
        )
    }

/**
 * The app that rings alarms: the one that set the next alarm, or the phone's own clock app (part of the system and
 * answering "set an alarm"). Bedtime lets it through, so an alarm rings and can be stopped. A clock app has no browser.
 */
private fun Context.isAlarmApp(pkg: String?): Boolean {
    if (pkg == null) return false
    val next = runCatching {
        getSystemService(android.app.AlarmManager::class.java)?.nextAlarmClock?.showIntent?.creatorPackage
    }.getOrNull()
    if (pkg == next) return true
    return alarmSeen[pkg] ?: run {
        val handles = runCatching {
            packageManager.queryIntentActivities(
                android.content.Intent(android.provider.AlarmClock.ACTION_SET_ALARM),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY,
            ).any { it.activityInfo.packageName == pkg }
        }.getOrDefault(false)
        (handles && isSystemPackage(pkg)).also { alarmSeen[pkg] = it }
    }
}

private val alarmSeen = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** Installed by the person (not part of the phone's system) and not a keyboard. Remembered per package. */
private val unlistedSeen = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

internal fun Context.isUnlistedUserApp(pkg: String): Boolean = unlistedSeen[pkg] ?: run {
    // Not seen by Android's package visibility: not remembered, so a later look (after an update) can still find it.
    val info = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return false
    val system = info.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    val keyboard = runCatching {
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.enabledInputMethodList?.any { it.packageName == pkg }
    }.getOrNull() == true
    (!system && !keyboard).also { unlistedSeen[pkg] = it }
}

private val systemSeen = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** [isSystemPackage], remembered per package: it is read on every window change, on the main thread. */
private fun Context.isSystemPackageCached(pkg: String): Boolean = systemSeen[pkg] ?: isSystemPackage(pkg).also { systemSeen[pkg] = it }

private val systemUiSeen = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/**
 * Whether [pkg] runs as Android itself or as the system interface: it shares their user id, like the phone's face unlock
 * (`com.transsion.faceid` shares `android.uid.systemui` on Infinix). A preinstalled browser or video app does not.
 * Remembered per package. False when the package cannot be seen.
 */
private fun Context.isSystemUiCached(pkg: String): Boolean = systemUiSeen[pkg] ?: run {
    val uid = runCatching { packageManager.getApplicationInfo(pkg, 0).uid }.getOrNull()
    val systemUi = runCatching { packageManager.getApplicationInfo(SYSTEM_UI_PACKAGE, 0).uid }.getOrNull()
    (uid != null && (uid == android.os.Process.SYSTEM_UID || uid == systemUi)).also { systemUiSeen[pkg] = it }
}

private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

private val activitySeen = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** Dialog and popup class names add keys over the service's life; past this the memory starts again. */
private const val ACTIVITY_SEEN_MAX = 512

/** An app was installed, updated or removed: what was remembered about packages may be out of date. */
private fun forgetPackages() {
    unlistedSeen.clear()
    alarmSeen.clear()
    systemSeen.clear()
    systemUiSeen.clear()
    activitySeen.clear()
}

/**
 * Whether [className] is one of [pkg]'s screens (activities). Null when there is no class, or when the package
 * cannot be seen: then the window is judged as before. Remembered per package and class.
 */
private fun Context.isActivityOf(pkg: String, className: String?): Boolean? {
    if (className.isNullOrEmpty()) return null
    val key = "$pkg/$className"
    activitySeen[key]?.let { return it }
    val isScreen = runCatching { packageManager.getActivityInfo(android.content.ComponentName(pkg, className), 0) }.isSuccess
    if (!isScreen && runCatching { packageManager.getApplicationInfo(pkg, 0) }.isFailure) return null
    if (activitySeen.size >= ACTIVITY_SEEN_MAX) activitySeen.clear()
    activitySeen[key] = isScreen
    return isScreen
}

/** Part of the phone's system (or an update of it). False when the package cannot be seen. */
private fun Context.isSystemPackage(pkg: String): Boolean {
    val info = runCatching { packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return false
    return info.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
}

/** When the hold on [pkg] ends: its own pause, else a break, else bedtime (all on the guarded clock). */
private fun Context.pausedUntilOf(pkg: String?, prefs: com.ruwano.launcher.core.AppPrefs, now: Long): Long? =
    pkg?.let { prefs.pausedUntil(it, now) } ?: prefs.stepAwayUntil?.takeIf { it > now } ?: BedtimeNow.endsAtWait(this)

/** The daily limit that applies to [pkg] now: none during a call or for a step Ruwano opened. */
private fun Context.limitOf(
    pkg: String?,
    apps: Map<String, AppInfo>,
    prefs: com.ruwano.launcher.core.AppPrefs,
    now: Long,
    className: String? = null,
): Int? =
    if (systemPassed(pkg, apps, className)) null else TimeLimits.applies(pkg, packageName, prefs, now)

/** How often the settings guard judges the open app again while the screen is on. */
// 5 s, not 2: it runs on the main thread Ruwano's own screens use, all day in every app (code review, 2026-12-16).
private const val RECHECK_MS = 5_000L

/** How often Back is pressed at most to close a browser inside an app, and how long its screen has to go away each time. */
private const val LINK_BACKS = 3
private const val LINK_BACK_MS = 700L
