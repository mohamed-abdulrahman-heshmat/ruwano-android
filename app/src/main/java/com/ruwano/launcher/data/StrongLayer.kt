package com.ruwano.launcher.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import androidx.core.app.ServiceCompat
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
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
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
        try {
            val i = Intent(c.applicationContext, ForegroundWatcherService::class.java)
            c.applicationContext.startForegroundService(i)
        } catch (e: IllegalStateException) {
            // Android refused a background start; the next time the app opens it tries again.
            Log.w(TAG, "App watcher start refused", e)
        } catch (e: SecurityException) {
            Log.w(TAG, "App watcher start refused", e)
        }
    }

    /** Whether the current mode and removal state ask the strong layer to act. */
    fun protectionOn(c: Context): Boolean = LockEngineProvider.get(c).mode != null

    fun removalRunning(c: Context): Boolean = LockEngineProvider.get(c).removalStatus() != RemovalStatus.NotStarted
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
        val channelId = "ruwano_watcher"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, getString(R.string.watcher_channel), NotificationManager.IMPORTANCE_MIN),
        )
        val notification: Notification = Notification.Builder(this, channelId)
            .setContentTitle(getString(R.string.watcher_notification))
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()
        try {
            ServiceCompat.startForeground(this, 41, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: RuntimeException) {
            Log.e(TAG, "App watcher could not start in the foreground", e)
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
        val list = AppCatalog.apps.value
        if (list.isEmpty()) AppCatalog.refresh(this)
        if (list !== appsSource) {
            appsSource = list
            apps = list.associateBy { it.packageName }
        }
        val gate = VpnStatus.running.value
        val fg = foregroundPackage()
        val verdict = ForegroundPolicy.check(fg, packageName, apps, AppPrefsStore.prefs.value, mode, gate, now)
        main.post {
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
        val block = SettingsGuard.shouldBlock(
            packageName = event.packageName?.toString(),
            className = event.className?.toString(),
            protectionOn = StrongLayer.protectionOn(this),
            removalRunning = StrongLayer.removalRunning(this),
        )
        if (block) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun onInterrupt() = Unit
}
