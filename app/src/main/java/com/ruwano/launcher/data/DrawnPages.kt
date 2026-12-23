package com.ruwano.launcher.data

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.ruwano.launcher.core.InAppLinks
import com.ruwano.launcher.core.PageBacks

/**
 * Closes web pages that a chosen app draws inside its own screen ([InAppLinks.isWebPart]); the phone test of 2026-12-22
 * found one (DPC, a Flutter app), where no screen of its own opens and [InAppLinks.closes] sees nothing. Such a page may
 * take the focus only when it is touched; until then [com.ruwano.launcher.core.LinkSites] is what closes it.
 *
 * Only while a chosen app is in front, the settings guard also asks Android which kind of part takes the focus. While a
 * page is being closed it asks for changes too, to see whether the page is still there. Only the app's name and the
 * kind are read, never the text such an event can carry. Main thread only.
 *
 * @param inFront the app whose screen is in front; Back is never pressed on another one.
 * @param closing a page of this app is being closed.
 * @param stuck the page of this app did not go away.
 */
internal class DrawnPages(
    private val service: AccessibilityService,
    private val inFront: () -> String?,
    private val closing: (String) -> Unit,
    private val stuck: (String) -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())

    /** Nothing more was heard of the page: it is gone, or it says nothing until it is touched again. */
    private val quiet = Runnable {
        listening = false
        listen()
    }

    /** Touched again before this, it counts as the same page, so one that holds on to Back is covered in the end. */
    private val forget = Runnable { endClosing() }
    private var listening = false
    private var watched: String? = null
    private var backs: PageBacks? = null

    /** [pkg]: the chosen app in front, or null when none is. */
    fun watch(pkg: String?) {
        if (pkg == watched) return
        watched = pkg
        endClosing()
    }

    fun event(event: AccessibilityEvent) {
        val app = watched ?: return
        if (event.packageName?.toString() != app || !InAppLinks.isWebPart(event.className?.toString())) return
        if (inFront() != app) return
        when (backs?.seen(SystemClock.uptimeMillis())) {
            PageBacks.Next.Wait -> Unit
            PageBacks.Next.BackAgain -> back(app)
            PageBacks.Next.GiveUp -> giveUp(app)
            null -> if (event.eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED) {
                backs = PageBacks(BACKS, SETTLE_MS)
                closing(app)
                back(app)
            }
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        watched = null
        backs = null
    }

    private fun back(app: String) {
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
            giveUp(app)
            return
        }
        backs?.pressed(SystemClock.uptimeMillis())
        listening = true
        listen()
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(quiet, LISTEN_MS)
        handler.postDelayed(forget, FORGET_MS)
    }

    private fun giveUp(app: String) {
        endClosing()
        stuck(app)
    }

    private fun endClosing() {
        handler.removeCallbacksAndMessages(null)
        backs = null
        listening = false
        listen()
    }

    /** Asks Android for no more than is needed now: every other app keeps sending window changes only. */
    private fun listen() {
        val info = service.serviceInfo ?: return
        val types = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
            (if (watched != null) AccessibilityEvent.TYPE_VIEW_FOCUSED else 0) or
            (if (listening) AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED else 0)
        if (info.eventTypes == types) return
        info.eventTypes = types
        try {
            service.serviceInfo = info
        } catch (e: RuntimeException) {
            Log.w("RuwanoGuard", "Could not change what the settings guard hears", e)
        }
    }

    private companion object {
        const val BACKS = 3
        const val SETTLE_MS = 600L

        /** A page that loads itself again showed its first change 1.6 s after Back on the test phone. */
        const val LISTEN_MS = 4_000L
        const val FORGET_MS = 30_000L
    }
}
