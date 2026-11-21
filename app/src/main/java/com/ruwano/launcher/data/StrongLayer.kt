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
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.BlockKind
import com.ruwano.launcher.BlockedActivity
import com.ruwano.launcher.MainActivity
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.AppVisibility
import com.ruwano.launcher.core.Decision
import com.ruwano.launcher.core.ForegroundPolicy
import com.ruwano.launcher.core.ForegroundVerdict
import com.ruwano.launcher.core.GuardPass
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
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

    internal fun setConnected(value: Boolean) {
        _connected.value = value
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
    private const val WATCHER_OFF_DELAY_MS = 24L * 3600 * 1000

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
        val me = ComponentName(c, SettingsGuardService::class.java).flattenToString()
        return flat.split(':').any { it.equals(me, ignoreCase = true) }
    }

    /**
     * Switched on and really running. Right after the app starts Android needs a moment to connect the
     * service, so a guard that is switched on counts as working for the first few seconds.
     */
    fun guardWorking(c: Context): Boolean {
        if (!guardEnabled(c)) return false
        if (GuardState.connected.value) return true
        return SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime() < CONNECT_GRACE_MS
    }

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
        if (!watcherWanted(c) || watcherOffAt(c) != null) return
        prefs(c).edit().putLong(KEY_WATCHER_OFF_AT, WaitClock.now(c) + WATCHER_OFF_DELAY_MS).apply()
    }

    fun cancelWatcherOff(c: Context) {
        prefs(c).edit().remove(KEY_WATCHER_OFF_AT).apply()
    }

    /** Ends a wait that is over. Returns true when the watcher was turned off. */
    fun settleWatcherOff(c: Context): Boolean {
        val at = watcherOffAt(c) ?: return false
        // A Self-lock wait left over in Guardian mode is called off, never carried out ([LooseningWaits]).
        if (LooseningWaits.dropInGuardian(c)) return false
        if (WaitClock.now(c) < at) return false
        stopWatcher(c)
        return true
    }

    fun stopWatcher(c: Context) {
        prefs(c).edit().putBoolean(KEY_WATCHER, false).remove(KEY_WATCHER_OFF_AT).apply()
        c.applicationContext.stopService(Intent(c.applicationContext, ForegroundWatcherService::class.java))
    }

    /** Start the watcher when it is wanted and Android has granted both special accesses. */
    fun ensure(c: Context) {
        // Already running: starting it again only repeated its start on the main thread at every Home press.
        if (ForegroundWatcherService.alive) return
        if (!watcherRunning(c)) return
        startServiceSafely(c, Intent(c.applicationContext, ForegroundWatcherService::class.java), "App watcher")
    }

    fun removalRunning(c: Context): Boolean = LockEngineProvider.get(c).removalStatus() != RemovalStatus.NotStarted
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

    /** The app in front, remembered between polls (Android reports only changes). */
    @Volatile private var front: String? = null
    private var overlayKind: ForegroundVerdict? = null

    private val tick = object : Runnable {
        override fun run() {
            try {
                poll()
            } catch (e: RuntimeException) {
                // One bad poll must not stop the watcher; the next poll runs in a second.
                Log.w(TAG, "App watcher poll failed", e)
            }
            background.postDelayed(this, POLL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ok = startForegroundNotice(this)
        if (!ok) {
            stopSelf()
            return START_NOT_STICKY
        }
        alive = true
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
            stopSelf()
            return
        }
        val engine = LockEngineProvider.get(applicationContext)
        val mode = engine.mode ?: Mode.SelfLock
        val now = System.currentTimeMillis()
        // The shared catalog is kept current by package broadcasts; rebuild the lookup only when it changes.
        var list = AppCatalog.apps.value
        if (list.isEmpty()) {
            // Cold start: load here (this is the worker thread) rather than let apps through while it loads.
            list = AppRepository.loadApps(this)
        }
        if (list !== appsSource) {
            appsSource = list
            apps = list.associateBy { it.packageName }
            otherHomes = AppRepository.otherHomePackages(this)
        }
        // A filter that was disconnected from Android's VPN screens comes back on its own (user test 2, P11).
        VpnController.ensureThrottled(this)
        val gate = com.ruwano.launcher.core.Gate.healthy(AppPrefsStore.prefs.value.dnsEnabled, VpnStatus.running.value)
        val fg = foregroundScreen()
        if (fg != null) front = fg.first
        // A chosen app opened while the screen cover is off gets a reminder (only then are the events read twice).
        if (com.ruwano.launcher.data.screen.CoverReminder.wanted(this)) com.ruwano.launcher.data.screen.FrontApp.poll(this)
        var verdict = ForegroundPolicy.check(
            fg?.first, packageName, apps, AppPrefsStore.prefs.value, mode, gate, now,
            homesToCover(this, fg?.first, otherHomes), fg?.second,
        )
        if (verdict == ForegroundVerdict.Ignore) {
            // Daily limits are checked against the app that is in front, even when nothing changed recently.
            val pkg = front
            val limit = TimeLimits.applies(pkg, packageName, apps, AppPrefsStore.prefs.value, now)
            if (pkg != null && limit != null) {
                when (val st = TimeLimits.state(limit, UsageToday.usedMs(this, pkg))) {
                    TimeLimits.State.Used -> verdict = ForegroundVerdict.TimeUp
                    is TimeLimits.State.Warn -> UsageToday.warnOnce(this, pkg, apps[pkg]?.label ?: pkg, st.leftMs)
                    else -> Unit
                }
            }
        }
        main.post {
            if (destroyed) return@post
            if (verdict == ForegroundVerdict.Ignore) {
                if (fg != null || overlayKind == ForegroundVerdict.TimeUp) hideOverlay()
            } else {
                showOverlay(verdict)
            }
        }
    }

    /** The package and screen class that came to the front last, or null when nothing changed recently. */
    private fun foregroundScreen(): Pair<String, String?>? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = usm.queryEvents(end - 15_000, end)
        val e = UsageEvents.Event()
        var last: Pair<String, String?>? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName to e.className
        }
        return last
    }

    private fun showOverlay(verdict: ForegroundVerdict) {
        if (overlay != null) return
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(48, 48, 48, 48)
        }
        box.addView(TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            gravity = Gravity.CENTER
            setText(
                when (verdict) {
                    ForegroundVerdict.Paused -> R.string.overlay_paused
                    ForegroundVerdict.OtherHome -> R.string.blocked_home_title
                    ForegroundVerdict.TimeUp -> R.string.limit_title_plain
                    else -> R.string.overlay_unavailable
                },
            )
        })
        box.addView(Button(this).apply {
            setText(R.string.overlay_home)
            setOnClickListener {
                hideOverlay()
                // Ruwano itself, not "the home app": another launcher may have been made the default.
                startActivity(MainActivity.homeIntent(this@ForegroundWatcherService))
            }
        })
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Drawn by the GPU like an activity's window (a service's window is drawn by the main thread otherwise).
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.OPAQUE,
        )
        try {
            wm.addView(box, lp)
            ClosedStats.appClosed(this, front)
            overlay = box
            com.ruwano.launcher.data.screen.OwnScreens.watcherOverlay = true
            overlayKind = verdict
        } catch (e: RuntimeException) {
            // Usually the overlay permission was withdrawn; the next poll then reports the watcher as off.
            Log.w(TAG, "Could not show the cover screen", e)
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

    override fun onDestroy() {
        destroyed = true
        alive = false
        background.removeCallbacks(tick)
        worker.quitSafely()
        hideOverlay()
        super.onDestroy()
    }

    companion object {
        private const val POLL_MS = 1000L

        /**
         * Usage access and "display over other apps" are asked of Android this often, not on every poll: two
         * calls into Android a second, all day, for an answer that changes only in Android's settings.
         */
        private const val PERMS_CHECK_MS = 5_000L

        /** True while the service runs; it is one of the services that keep the shared notice up. */
        @Volatile var alive = false
            private set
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
    private var otherHomes: Set<String> = emptySet()

    override fun onServiceConnected() {
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 100
            flags = 0
        }
        GuardState.setConnected(true)
        // Android 12+: the screen cover draws its covers as this service's windows, which Android draws fully.
        com.ruwano.launcher.data.screen.CoverHost.guardUp(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        GuardState.setConnected(false)
        com.ruwano.launcher.data.screen.CoverHost.guardDown(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        GuardState.setConnected(false)
        com.ruwano.launcher.data.screen.CoverHost.guardDown(this)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        // An app chosen for the screen cover opened while the cover is off: a reminder (see CoverReminder).
        runCatching { com.ruwano.launcher.data.screen.CoverReminder.opened(this, pkg) }.onFailure { Log.w(TAG, "Cover reminder failed", it) }
        try {
            handle(pkg, event.className?.toString())
        } catch (e: RuntimeException) {
            // One bad event must not stop the guard: Android would then list it as on while it does nothing.
            Log.w(TAG, "Settings guard could not check a window", e)
        }
    }

    private fun handle(pkg: String, className: String?) {
        val mode = LockEngineProvider.get(this).mode ?: return
        val removalRunning = StrongLayer.removalRunning(this)
        val guardian = mode == Mode.Guardian
        // Guardian mode: a filter that was disconnected from Android's VPN screens comes back on its own
        // (user test 2, P11). In Self-lock mode the guard does not undo it; the person sees the OFF notice.
        if (guardian) VpnController.ensureThrottled(this)
        val pass = GuardState.pass

        if (SettingsGuard.shouldBlockInstall(pkg, className, guardian, removalRunning, pass.active(GuardPass.Kind.Install))) {
            return block(BlockKind.Install, guardian)
        }
        val blockSettings = SettingsGuard.shouldBlock(
            packageName = pkg,
            className = className,
            guardian = guardian,
            removalRunning = removalRunning,
            allowUsageAccess = pass.active(GuardPass.Kind.UsageAccess),
            // A binder call: only for the one screen that needs it.
            adminActive = SettingsGuard.isDeviceAdminAdd(className) && DeviceProtection.status(this) != UninstallGuard.Off,
        )
        // The home-app picker closes only while Ruwano is the home app; otherwise it is needed to fix that.
        val blockHomePicker = SettingsGuard.isHomeSettings(pkg, className) && SettingsGuard.shouldBlockHomePicker(
            pkg, className, guardian, removalRunning, AppRepository.isDefaultHome(this),
        )
        if (blockSettings || blockHomePicker) return block(BlockKind.Settings, guardian)
        if (!removalRunning && SettingsGuard.isInAppBrowserTab(className) && CustomBlocksStore.tabsClosed(this)) {
            return block(BlockKind.InAppBrowser, guardian)
        }

        val currentApps = AppCatalog.apps.value
        if (currentApps !== appsSource) {
            appsSource = currentApps
            apps = currentApps.associateBy { it.packageName }
            otherHomes = AppRepository.otherHomePackages(this)
        }
        val prefs = AppPrefsStore.prefs.value
        val now = System.currentTimeMillis()
        val gate = com.ruwano.launcher.core.Gate.healthy(prefs.dnsEnabled, VpnStatus.running.value)
        val app = apps[pkg]
        when (ForegroundPolicy.check(pkg, packageName, apps, prefs, mode, gate, now, homesToCover(this, pkg, otherHomes), className)) {
            ForegroundVerdict.Ignore -> {
                // This runs on the main thread: use the last counts and refresh them in the background.
                val limit = TimeLimits.applies(pkg, packageName, apps, prefs, now)
                if (limit != null && TimeLimits.state(limit, UsageToday.usedMsCached(this, pkg)) == TimeLimits.State.Used) {
                    block(BlockKind.TimeUp, guardian, app)
                }
            }
            ForegroundVerdict.TimeUp -> block(BlockKind.TimeUp, guardian, app)
            ForegroundVerdict.OtherHome -> block(BlockKind.OtherHome, guardian)
            ForegroundVerdict.Paused -> block(BlockKind.Paused, guardian, app, prefs.pausedUntil(pkg, now))
            ForegroundVerdict.NotAvailable -> {
                val gateClosed = app != null && AppVisibility.decide(app, prefs, mode, gate, now) == Decision.GateClosed
                block(if (gateClosed) BlockKind.Gate else BlockKind.App, guardian, app)
            }
        }
    }

    /**
     * Cover the screen with Ruwano's own page. Sending the person Home instead left no message at all, and
     * it raced with any cover that was already showing. Home is only the fallback when the page cannot open.
     */
    private fun block(kind: BlockKind, guardian: Boolean, app: AppInfo? = null, untilMs: Long? = null) {
        if (kind != BlockKind.Settings && kind != BlockKind.Install) ClosedStats.appClosed(this, app?.packageName ?: kind.name)
        try {
            startActivity(BlockedActivity.intent(this, kind, guardian, app, untilMs))
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not show the not-available page; going Home", e)
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() = Unit
}
