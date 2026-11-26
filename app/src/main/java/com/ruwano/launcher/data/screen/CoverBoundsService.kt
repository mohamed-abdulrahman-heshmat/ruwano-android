package com.ruwano.launcher.data.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Tells the screen cover where the pictures of an app are on the screen, and so how far a page scrolled. It reads, of
 * each view in the window of an app the cover works in, the kind of view ("ImageView") and its place on the screen.
 * Never text, never a description, never what a picture shows: those are not asked for, so they are not read. Only the
 * apps chosen for the cover are watched ([watch]), and only while the cover runs. The cover finds the faces and judges
 * them on the screen's pixels as before; this gives it what pixels could not once covers hid most of the page: how far
 * the page moved, to the pixel, from the system itself.
 */
class CoverBoundsService : AccessibilityService() {
    private val thread = HandlerThread("ruwano-bounds").apply { start() }
    private val handler = Handler(thread.looper)
    private var queued = false

    override fun onServiceConnected() {
        serviceInfo = AccessibilityServiceInfo().apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_SCROLLED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            // Views a screen reader skips (pictures without a description) are the ones that are wanted.
            flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            notificationTimeout = 0
        }
        ImageBounds.connected(true)
        watch()
    }

    /** The apps whose windows are read: the ones chosen for the cover. */
    private fun watch() {
        val apps = CoverSettingsStore.loaded(applicationContext).value.apps
        serviceInfo = serviceInfo?.also { it.packageNames = if (apps.isEmpty()) null else apps.toTypedArray() }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!ScreenCoverService.running.value) {
            if (DEBUG_ALWAYS) Log.i(TAG, "event ${event.eventType} ${event.packageName}: cover not running")
            return
        }
        if (queued) return
        queued = true
        handler.postDelayed(::read, DEBOUNCE_MS)
    }

    @Suppress("DEPRECATION")
    private fun read() {
        queued = false
        val root = rootInActiveWindow
        if (root == null) {
            if (DEBUG_ALWAYS) Log.i(TAG, "no active window root")
            return
        }
        val t0 = SystemClock.elapsedRealtime()
        val rects = ArrayList<Rect>()
        val pkg = root.packageName?.toString().orEmpty()
        var nodes = 0
        val seen = HashMap<String, Int>()
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            nodes++
            if (DEBUG_ALWAYS) {
                val b = Rect()
                n.getBoundsInScreen(b)
                if (b.width() >= 150 && b.height() >= 150 && b.width() < 700) {
                    val k = "${n.className}|${b.width()}x${b.height()}|sc=${n.isScrollable}"
                    seen[k] = (seen[k] ?: 0) + 1
                }
            }
            if (isPicture(n)) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() >= MIN_SIDE && r.height() >= MIN_SIDE && n.isVisibleToUser) rects += r
            }
            if (depth >= MAX_DEPTH) return
            for (i in 0 until n.childCount) {
                if (nodes >= MAX_NODES) return
                val c = n.getChild(i) ?: continue
                walk(c, depth + 1)
                c.recycle()
            }
        }
        try {
            walk(root, 0)
        } catch (expected: RuntimeException) {
            return
        } finally {
            root.recycle()
        }
        val ms = SystemClock.elapsedRealtime() - t0
        if (DEBUG_ALWAYS) Log.i(TAG, "big: " + seen.entries.sortedByDescending { it.value }.take(8).joinToString { it.key + "=" + it.value })
        ImageBounds.publish(ImageBounds.Snapshot(SystemClock.elapsedRealtimeNanos(), pkg, rects))
        if (Log.isLoggable(TAG, Log.DEBUG) || DEBUG_ALWAYS) Log.i(TAG, "pkg=$pkg nodes=$nodes pictures=${rects.size} ms=$ms")
    }

    /** A view that holds a picture: by its class name, nothing else is looked at. */
    private fun isPicture(n: AccessibilityNodeInfo): Boolean {
        val c = n.className?.toString() ?: return false
        return c.endsWith("ImageView") || c == "android.widget.Image" || c.endsWith(".Image")
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        ImageBounds.connected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ImageBounds.connected(false)
        thread.quitSafely()
        super.onDestroy()
    }

    companion object {
        /** Whether the person turned this service on in Android's Accessibility screen. */
        fun enabled(context: android.content.Context): Boolean {
            val me = android.content.ComponentName(context, CoverBoundsService::class.java).flattenToString()
            val list = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return list?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        }

        private const val TAG = "RuwanoBounds"
        const val DEBUG_ALWAYS = true
        const val DEBOUNCE_MS = 25L
        const val MIN_SIDE = 48
        const val MAX_NODES = 700
        const val MAX_DEPTH = 40
    }
}
