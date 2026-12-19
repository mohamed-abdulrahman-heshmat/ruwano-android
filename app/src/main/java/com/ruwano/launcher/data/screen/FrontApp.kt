package com.ruwano.launcher.data.screen

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.inputmethod.InputMethodManager
import com.ruwano.launcher.AppRepository
import com.ruwano.launcher.core.AppInfo
import com.ruwano.launcher.core.CoverPlaces
import com.ruwano.launcher.data.AppCatalog
import com.ruwano.launcher.data.StrongLayer

/**
 * Which app is in front, for covering in chosen apps only ([CoverPlaces]), from Android's usage events: each time
 * a screen of an app comes to the front Android notes it (needs Usage access). Read by the screen cover while it
 * runs, and by the app watcher for the reminder. Package and screen class names only, never content; kept in
 * memory, never saved or logged.
 *
 * The settings guard's window changes are not used here: an app brought back from Recents or by a notification
 * sent none of its own on the emulator (Android 14), only the keyboard's, so the guard alone would have left a
 * chosen app uncovered. It is used for the reminder only, where a miss costs a notice ([CoverReminder.opened]).
 */
object FrontApp {
    /** The app in front, or null when nothing was read yet in this process. */
    @Volatile var pkg: String? = null
        private set

    private val lock = Any()

    /** When [pkg] came to the front, on the wall clock. */
    private var at = 0L

    /**
     * When a screen of any app last came to the front, on the wall clock (0 before the first read). Another screen
     * of the same app counts too: the cover over a screen it cannot see comes down then (core SecureCover).
     */
    @Volatile var screenAt = 0L
        private set

    /** Usage events are read up to here; the next read starts a little before. */
    private var readTo = 0L
    private var usageCheckedAt = 0L
    private var usage = false
    private var catalog: List<AppInfo>? = null
    private var apps: Set<String> = emptySet()
    private var homes: Set<String> = emptySet()
    private var keyboards: Set<String> = emptySet()
    private var keyboardsAt = 0L

    /** Diagnostics only: what the last event did (numbers and flags, never names). */
    private var lastWhy = ""

    /**
     * Reads Android's usage events since the last read (not on the main thread: it asks Android). Returns false
     * without Usage access: [pkg] then tells nothing.
     */
    fun poll(context: Context): Boolean {
        val now = System.currentTimeMillis()
        val from = synchronized(lock) {
            val tick = SystemClock.elapsedRealtime()
            if (tick - usageCheckedAt >= USAGE_CHECK_MS || usageCheckedAt == 0L) {
                usageCheckedAt = tick
                usage = StrongLayer.hasUsageAccess(context)
            }
            if (!usage) return false
            // Usage events carry the phone's date. When it was set back, every new event looks "older" than the last
            // one read and would be dropped, freezing the app in front: start over as on the first read.
            if (readTo != 0L && now < readTo - OVERLAP_MS) {
                readTo = 0L
                at = 0L
            }
            // The first read looks back far enough to find the app that has been in front for a while.
            if (readTo == 0L) now - FIRST_LOOK_MS else readTo - OVERLAP_MS
        }
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return false
        val t0 = SystemClock.elapsedRealtime()
        val events = try {
            usm.queryEvents(from, now)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Usage events could not be read", e)
            return false
        }
        val changed = synchronized(lock) {
            var last: String? = null
            val e = UsageEvents.Event()
            var all = 0
            var resumed = 0
            val before = pkg
            val atBefore = at
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                all++
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    resumed++
                    report(context, e.packageName, e.className, e.timeStamp)?.let { last = it }
                }
            }
            readTo = maxOf(readTo, now)
            // Diagnostics only: numbers, never names.
            if (resumed > 0 && Log.isLoggable(DIAG_TAG, Log.DEBUG)) {
                Log.i(
                    DIAG_TAG,
                    "front read ms=${SystemClock.elapsedRealtime() - t0} span=${now - from} events=$all resumed=$resumed " +
                        "changed=${pkg != before} lastAgeMs=${now - at} atStep=${at - atBefore} $lastWhy",
                )
            }
            last
        }
        if (changed != null) CoverReminder.opened(context, changed)
        return true
    }

    /**
     * Takes one event (under [lock]). Returns the new app in front when it changed just now, for the reminder;
     * events read back from the past (the first read) return null.
     */
    private fun report(context: Context, reported: String, className: String?, atMs: Long): String? {
        // The overlap of two reads gives some events twice; an older one changes nothing.
        if (atMs < at) {
            lastWhy = "older"
            return null
        }
        screenAt = maxOf(screenAt, atMs)
        val before = pkg
        val app = isApp(context, reported)
        val keyboard = isKeyboard(context, reported)
        val next = CoverPlaces.next(
            before, reported, className,
            isApp = app,
            isKeyboard = keyboard,
            chosen = CoverSettingsStore.loaded(context).value.apps,
        )
        lastWhy = "app=$app kb=$keyboard same=${next == before} catalog=${AppCatalog.apps.value.size}"
        at = atMs
        if (next == before) return null
        pkg = next
        if (Log.isLoggable(DIAG_TAG, Log.DEBUG)) Log.d(DIAG_TAG, "front changed ageMs=${System.currentTimeMillis() - atMs}")
        return next.takeIf { System.currentTimeMillis() - atMs < RECENT_MS }
    }

    /**
     * Whether [p] is an app one can open (or a home app), for the cover-on button ([CoverReminder.opened]). Not before
     * the app list has loaded: then every package would count, the shade too, and take the button down.
     */
    fun isAppNow(context: Context, p: String): Boolean =
        // Both under the lock: the keyboard list is also refreshed by [poll] on the cover's thread.
        AppCatalog.apps.value.isNotEmpty() && synchronized(lock) { isApp(context, p) && !isKeyboard(context, p) }

    private fun isApp(context: Context, p: String): Boolean {
        if (p == context.packageName) return true
        val list = AppCatalog.apps.value
        // The app list has not loaded in this process yet: no package can be told apart, so each counts.
        if (list.isEmpty()) return true
        if (list !== catalog) {
            catalog = list
            apps = list.mapTo(HashSet()) { it.packageName }
            homes = AppRepository.otherHomePackages(context)
        }
        return p in apps || p in homes
    }

    fun isKeyboardNow(context: Context, p: String): Boolean = synchronized(lock) { isKeyboard(context, p) }

    private fun isKeyboard(context: Context, p: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - keyboardsAt >= KEYBOARDS_MS || keyboardsAt == 0L) {
            keyboardsAt = now
            keyboards = runCatching {
                context.getSystemService(InputMethodManager::class.java)?.enabledInputMethodList.orEmpty().mapTo(HashSet()) { it.packageName }
            }.getOrDefault(keyboards)
        }
        return p in keyboards
    }

    private const val TAG = "Ruwano"
    private const val DIAG_TAG = "RuwanoCover"
    private const val FIRST_LOOK_MS = 24L * 3600 * 1000
    private const val OVERLAP_MS = 2_000L
    private const val USAGE_CHECK_MS = 5_000L
    private const val KEYBOARDS_MS = 60_000L
    private const val RECENT_MS = 10_000L
}
