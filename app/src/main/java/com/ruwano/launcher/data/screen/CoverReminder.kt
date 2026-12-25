package com.ruwano.launcher.data.screen

import android.content.Context
import android.os.SystemClock
import com.ruwano.launcher.core.CoverPlaces
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.clearCoverRemindNotice
import com.ruwano.launcher.data.showCoverOffNotice
import com.ruwano.launcher.data.showCoverRemindNotice

/**
 * The screen cover cannot come back by itself: Android asks the person before every start of screen sharing.
 * So when the cover ended without the person switching it off (Android ended the app's process to free
 * memory, the phone restarted, or Android stopped the sharing), a notice says that it is off.
 *
 * With covering in chosen apps only, opening one of them while the cover is off brings a notice too, at most
 * once in [CoverPlaces.REMIND_GAP_MS] per app ([CoverPlaces.remindFor]). Only a source that sees apps open
 * while the cover is off can tell: the settings guard, or the app watcher. A button over the chosen app turns the cover
 * on with one tap ([CoverBubble]); it and the notice go when another app comes up.
 */
object CoverReminder {
    private const val FILE = "ruwano_cover"
    private const val KEY = "was_running"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** When each app's reminder was last shown, on [SystemClock.elapsedRealtime]. In memory only. */
    private val reminded = HashMap<String, Long>()

    fun started(context: Context) {
        prefs(context).edit().putBoolean(KEY, true).apply()
        clearCoverRemindNotice(context.applicationContext)
        CoverBubble.hide()
    }

    /** The button or the notice may be up since [opened] last showed one; false once both were cleared. */
    @Volatile private var shown = false

    /**
     * The cover-on button was put up by someone else (the cover, turned off over a chosen app): the next app that comes
     * up must take it down. Without this it stayed over every app (code review, 2026-12-16).
     */
    fun bubbleShown() {
        shown = true
    }

    /** Whether a reminder can be due now: the app watcher reads app changes for it only then. */
    fun wanted(context: Context): Boolean {
        if (ScreenCoverService.running.value) return false
        val s = CoverSettingsStore.loaded(context).value
        return s.apps.any { CoverPlaces.remindFor(s, it) }
    }

    /**
     * [pkg] came to the front just now: from usage events ([FrontApp]), or a window of it from the settings guard
     * (cheap to ask often: anything but a chosen app ends at the first check).
     */
    fun opened(context: Context, pkg: String) {
        if (ScreenCoverService.running.value) return
        // A keyboard window is not an app coming up, even when its app is chosen (some browsers bring a keyboard):
        // otherwise typing in any app showed the button and "You opened" the browser.
        if (FrontApp.isKeyboardNow(context, pkg)) return
        when (CoverPlaces.bubbleFor(CoverSettingsStore.loaded(context).value, pkg, FrontApp.isAppNow(context, pkg))) {
            null -> return
            // Another app came up: the button goes, and so does the notice, which named the app left behind
            // (owner's phone test, 2026-12-13: it still named CloudVeil Messenger while WhatsApp was open).
            false -> {
                // Nothing shown from here since the last clear: no main-thread post, no binder call. Every window
                // change in every app reaches this line while the settings guard runs (council review).
                if (!shown) return
                shown = false
                CoverBubble.hide()
                clearCoverRemindNotice(context.applicationContext)
                return
            }
            // Each time a chosen app comes up; the notice below stays at most one per app in a while.
            true -> {
                shown = true
                CoverBubble.show(context)
            }
        }
        // Notifications switched off (or not allowed yet on Android 13 and later): nothing would show, so this
        // opening does not count against the next reminder.
        // Ruwano's reminders switched off in Settings: the button over the app stays, the notice does not come.
        if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() || !remindersOn(context)) return
        // The name first: right after a restart the app list may not be loaded yet, and a reminder that could not be
        // shown used up the slot, so none came for the whole wait (review, 2026-12-08).
        val label = AppCatalog.apps.value.firstOrNull { it.packageName == pkg }?.label
            ?: runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrNull()
            ?: return
        val now = SystemClock.elapsedRealtime()
        synchronized(reminded) {
            if (!CoverPlaces.remindDue(reminded[pkg], now)) return
            reminded[pkg] = now
        }
        showCoverRemindNotice(context.applicationContext, label)
    }

    private fun remindersOn(context: Context): Boolean {
        com.ruwano.launcher.data.AppPrefsStore.init(context)
        // Its own channel switched off in Android counts too.
        return com.ruwano.launcher.data.AppPrefsStore.prefs.value.ownReminders &&
            com.ruwano.launcher.data.OwnNotices.channelAllowed(context, com.ruwano.launcher.data.COVER_REMIND_CHANNEL)
    }

    /** The cover ended in the normal way. [byAndroid]: not from Ruwano's own switch. */
    fun stopped(context: Context, byAndroid: Boolean) {
        prefs(context).edit().putBoolean(KEY, false).apply()
        if (byAndroid) {
            com.ruwano.launcher.data.ActivityStore.record(context, com.ruwano.launcher.core.ActivityKind.CoverEnded)
            showCoverOffNotice(context.applicationContext)
        }
    }

    /** At the start of the app's process: a cover that was on when the process ended is gone now. */
    fun check(context: Context) {
        val sp = prefs(context)
        if (!sp.getBoolean(KEY, false) || ScreenCoverService.running.value) return
        sp.edit().putBoolean(KEY, false).apply()
        com.ruwano.launcher.data.ActivityStore.record(context, com.ruwano.launcher.core.ActivityKind.CoverEnded)
        showCoverOffNotice(context.applicationContext)
    }
}
