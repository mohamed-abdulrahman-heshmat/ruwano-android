package com.ruwano.launcher.data.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Tells the screen cover how far a page scrolled. A list tells Android how far it moved (a number of pixels), and
 * Android passes that on to accessibility services; this reads that one number, and the name of the app it came from.
 * It does not read the screen: it never asks for the content of any window, no text, no description, no picture. It is
 * declared with the window capability only because Android sends list scrolls to services that have it. Only the apps
 * chosen for the cover are heard, and only while the cover runs.
 *
 * The cover finds the faces and judges them on the screen's pixels as before; this gives it what pixels could not once
 * covers hid most of the page: how far the page moved, to the pixel, from the system itself ([ScrollFeed]).
 */
class CoverScrollService : AccessibilityService() {
    private val scope = kotlinx.coroutines.MainScope()

    private fun info(coverOn: Boolean) = AccessibilityServiceInfo().apply {
        // Scrolls only. Content-changed events (an experiment) sent every change in every app to the main thread.
        // None at all while the cover is off (audit F11): Android then sends this service nothing.
        eventTypes = if (coverOn) AccessibilityEvent.TYPE_VIEW_SCROLLED else 0
        feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
        // Lists that a screen reader does not need (a grid of thumbnails) report only with this.
        flags = AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        notificationTimeout = 0
    }

    override fun onServiceConnected() {
        serviceInfo = info(ScreenCoverService.running.value)
        scope.launch { ScreenCoverService.running.collect { on -> serviceInfo = info(on) } }
        ScrollFeed.connected(true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null && Log.isLoggable(TAG, Log.DEBUG) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Log.d(TAG, "event ${event.eventType} dy=${event.scrollDeltaY} y=${event.scrollY} t=${event.eventTime}")
        }
        // The size of a scroll is in the event from Android 9 on; before, the cover measures the pixels.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        if (event == null || event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED || !ScreenCoverService.running.value) return
        val pkg = event.packageName?.toString() ?: return
        // Only the apps chosen for the cover are heard (none chosen: the cover works in every app).
        val apps = CoverSettingsStore.loaded(applicationContext).value.apps
        if (apps.isNotEmpty() && pkg !in apps) return
        // The event's own time is on the uptime clock; the cover's frames are on the elapsed-realtime clock.
        val sinceEventMs = SystemClock.uptimeMillis() - event.eventTime
        val at = SystemClock.elapsedRealtimeNanos() - sinceEventMs.coerceAtLeast(0) * NANOS_PER_MS
        // Any scroll counts as a sign that the page moved, sideways too: see ScreenCoverService.movedUnderCovers.
        ScrollFeed.heard(at)
        val dy = event.scrollDeltaY
        // 0 is no move; -1 with no position either is how Android says the report has no number (a list that just began).
        if (dy == 0 || (dy == NOT_SET && event.scrollY == NOT_SET)) return
        ScrollFeed.report(at, pkg, dy)
        // Never app or screen names in the log (privacy promise), even in a debug log.
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "dy=$dy late=${sinceEventMs}ms")
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        ScrollFeed.connected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        scope.cancel()
        ScrollFeed.connected(false)
        super.onDestroy()
    }

    companion object {
        /** Whether the person turned this service on in Android's Accessibility screen. */
        fun enabled(context: Context): Boolean {
            val me = ComponentName(context, CoverScrollService::class.java).flattenToString()
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            return list?.split(':')?.any { it.equals(me, ignoreCase = true) } == true
        }

        private const val TAG = "RuwanoScroll"
        private const val NOT_SET = -1
        private const val NANOS_PER_MS = 1_000_000L
    }
}
