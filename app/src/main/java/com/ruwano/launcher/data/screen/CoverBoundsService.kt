package com.ruwano.launcher.data.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.ruwano.launcher.core.PlaceRect

/**
 * Tells the screen cover where the pictures of an app are on the screen, and so how far a page scrolled. It reads, of
 * each view in the window of an app the cover works in, the kind of view ("ImageView") and its place on the screen.
 * Never text, never a description, never what a picture shows: those are not asked for, so they are not read. Only the
 * apps chosen for the cover are watched, and only while the cover runs. The cover finds the faces and judges them on
 * the screen's pixels as before; this gives it what pixels could not once covers hid most of the page: how far the
 * page moved, to the pixel, from the system itself ([ImageBounds]).
 */
class CoverBoundsService : AccessibilityService() {
    private val thread = HandlerThread("ruwano-bounds").apply { start() }
    private val handler = Handler(thread.looper)

    @Volatile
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
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null && Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(TAG, "event type=${event.eventType} pkg=${event.packageName} scrollY=${event.scrollY} dy=${event.scrollDeltaY} max=${event.maxScrollY} from=${event.fromIndex} to=${event.toIndex} cls=${event.className}")
        }
        if (event == null || queued || !ScreenCoverService.running.value) return
        // Only the apps chosen for the cover are read (none chosen: the cover works in every app).
        val apps = CoverSettingsStore.loaded(applicationContext).value.apps
        if (apps.isNotEmpty() && event.packageName?.toString() !in apps) return
        queued = true
        handler.postDelayed(::read, DEBOUNCE_MS)
    }

    @Suppress("DEPRECATION")
    private fun read() {
        queued = false
        val root = rootInActiveWindow ?: return
        val start = SystemClock.elapsedRealtimeNanos()
        val rects = ArrayList<PlaceRect>()
        val pkg = root.packageName?.toString().orEmpty()
        val bounds = Rect()
        root.getBoundsInScreen(bounds)
        val widest = (bounds.width() * WIDEST).toInt()
        var nodes = 0
        fun walk(n: AccessibilityNodeInfo, depth: Int) {
            nodes++
            if (rects.size < MAX_RECTS && isPicture(n)) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() in MIN_SIDE..widest && r.height() >= MIN_SIDE && n.isVisibleToUser) rects += PlaceRect(r.left, r.top, r.right, r.bottom)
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
        val end = SystemClock.elapsedRealtimeNanos()
        // The tree is read over a stretch of time; the middle of it is when the page was where it was found.
        ImageBounds.publish((start + end) / 2, pkg, rects)
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "pkg=$pkg nodes=$nodes pictures=${rects.size} ms=${(end - start) / 1_000_000}")
    }

    /**
     * A view that holds a picture, by its class name and shape only: an ImageView, a web page's image, or a view with
     * nothing inside it (a picture drawn by an app that draws its own, like a grid of thumbnails).
     */
    private fun isPicture(n: AccessibilityNodeInfo): Boolean {
        val c = n.className?.toString() ?: return false
        return c.endsWith("ImageView") || c == "android.widget.Image" || (n.childCount == 0 && c == "android.view.View")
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
        fun enabled(context: Context): Boolean {
            val me = ComponentName(context, CoverBoundsService::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return list?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        }

        private const val TAG = "RuwanoBounds"
        private const val DEBOUNCE_MS = 25L
        private const val MIN_SIDE = 120
        private const val WIDEST = 0.95f
        private const val MAX_RECTS = 120
        private const val MAX_NODES = 700
        private const val MAX_DEPTH = 40
    }
}
