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
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.R
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.ForegroundPolicy
import com.ruwano.launcher.core.ForegroundVerdict
import com.ruwano.launcher.core.Mode
import com.ruwano.launcher.core.RemovalStatus
import com.ruwano.launcher.core.SettingsGuard

/** Opt-in strong layer (brief 9): what is switched on, and whether Android has granted what it needs. */
object StrongLayer {
    private const val FILE = "ruwano_strong"
    private const val KEY_WATCHER = "watcher"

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

    fun guardEnabled(c: Context): Boolean {
        val flat = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(c, SettingsGuardService::class.java).flattenToString()
        return flat.split(':').any { it.equals(me, ignoreCase = true) }
    }

    fun watcherRunning(c: Context): Boolean = watcherWanted(c) && hasUsageAccess(c) && hasOverlay(c)

    fun usageAccessIntent(c: Context) =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", c.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun overlayIntent(c: Context) =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", c.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun accessibilityIntent() = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun startWatcher(c: Context) {
        prefs(c).edit().putBoolean(KEY_WATCHER, true).apply()
        ensure(c)
    }

    fun stopWatcher(c: Context) {
        prefs(c).edit().putBoolean(KEY_WATCHER, false).apply()
        c.applicationContext.stopService(Intent(c.applicationContext, ForegroundWatcherService::class.java))
    }

    /** Start the watcher when it is wanted and Android has granted both special accesses. */
    fun ensure(c: Context) {
        if (!watcherRunning(c)) return
        startServiceSafely(c, Intent(c.applicationContext, ForegroundWatcherService::class.java), "App watcher")
    }

    /** Whether the current mode and removal state ask the strong layer to act. */
    fun protectionOn(c: Context): Boolean = LockEngineProvider.get(c).mode != null

    fun removalRunning(c: Context): Boolean = LockEngineProvider.get(c).removalStatus() != RemovalStatus.NotStarted

    /**
     * Checks if a package is currently forbidden / locked / hidden or outside guardian-approved set.
     * Used by [SettingsGuardService] to instantly send the user Home if they open a locked app
     * (e.g. Google Play Store or social media) via an external link from WhatsApp, browser, recents, etc.
     */
    fun isPackageBlocked(c: Context, pkg: String): Boolean {
        if (pkg == c.packageName) return false
        val engine = LockEngineProvider.get(c)
        val mode = engine.mode ?: return false
        val prefs = AppPrefsStore.prefs.value
        val now = System.currentTimeMillis()
        if (pkg in prefs.hidden) return true
        if (prefs.pausedUntil(pkg, now) != null) return true
        if (mode == Mode.Guardian) {
            val essentials = com.ruwano.launcher.AppRepository.essentialPackages(c)
            if (pkg !in essentials && pkg !in prefs.allowed) {
                return true
            }
        }
        return false
    }
}

/**
 * Polls which app is in front (Usage Access) and covers an app that should not be open with a calm screen
 * (overlay). It also catches launches from notifications, Recents and shortcuts, which the launcher cannot see.
 * It reads package names only: no content, no screenshots, nothing stored.
 */
class ForegroundWatcherService : Service() {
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
        val ok = startForegroundNotice(
            this, NoticeIds.APP_WATCHER, "ruwano_watcher",
            getString(R.string.watcher_channel), getString(R.string.watcher_notification),
        )
        if (!ok) {
            stopSelf()
            return START_NOT_STICKY
        }
        background.removeCallbacks(tick)
        background.post(tick)
        return START_STICKY
    }

    private fun poll() {
        if (!StrongLayer.watcherRunning(this)) {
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
        }
        val gate = VpnStatus.running.value
        val fg = foregroundPackage()
        val verdict = ForegroundPolicy.check(fg, packageName, apps, AppPrefsStore.prefs.value, mode, gate, now)
        main.post {
            if (destroyed) return@post
            if (verdict == ForegroundVerdict.Ignore) {
                if (fg != null) hideOverlay()
            } else {
                showOverlay(verdict)
            }
        }
    }

    private fun foregroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val events = usm.queryEvents(end - 15_000, end)
        val e = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName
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
            setText(if (verdict == ForegroundVerdict.Paused) R.string.overlay_paused else R.string.overlay_unavailable)
        })
        box.addView(Button(this).apply {
            setText(R.string.overlay_home)
            setOnClickListener {
                hideOverlay()
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        })
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        )
        try {
            wm.addView(box, lp)
            overlay = box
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
    }

    override fun onDestroy() {
        destroyed = true
        background.removeCallbacks(tick)
        worker.quitSafely()
        hideOverlay()
        super.onDestroy()
    }

    private companion object {
        const val POLL_MS = 1000L
    }
}

/**
 * The settings guard (brief 9.2, D-14). When a permission screen that can switch protection off comes to the
 * front, it sends the person Home. It reads window class names only, never on-screen text.
 */
class SettingsGuardService : AccessibilityService() {
    override fun onServiceConnected() {
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 100
            flags = 0
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val blockSettings = SettingsGuard.shouldBlock(
            packageName = pkg,
            className = event.className?.toString(),
            protectionOn = StrongLayer.protectionOn(this),
            removalRunning = StrongLayer.removalRunning(this),
        )
        val blockApp = pkg != packageName && StrongLayer.isPackageBlocked(this, pkg)
        if (blockSettings || blockApp) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() = Unit
}
