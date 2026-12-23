package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import com.ruwano.launcher.core.ClockMark
import com.ruwano.launcher.core.GuardedClock

/**
 * The time the 24-hour waits (turning the website filter or the app watcher off, taking an entry off "Your
 * list") are set and checked against: see [GuardedClock]. Changing the phone's date does not end a wait.
 * The mark is saved at most once a minute, and by the periodic checkpoint.
 */
object WaitClock {
    private const val FILE = "ruwano_clock"
    private const val KEY = "mark"
    private const val SAVE_EVERY_MS = 60_000L

    @Volatile private var mark: ClockMark? = null

    @Volatile private var loaded = false

    // Synchronized from the read of the mark to its save: two threads (the guard, the filter, the screen) could save an
    // older mark over a newer one, including the lower one kept after the date was set back (council review).
    @Synchronized
    fun now(context: Context): Long {
        val app = context.applicationContext
        val boot = boot(app)
        val elapsed = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val last = load(app)
        val now = GuardedClock.now(last, wall, elapsed, boot)
        // The date was set back: the lower time is kept at once. Otherwise a wait set now, from the lower time, ended
        // the moment the date was set right again (the next save came from the old, higher mark).
        val lowered = GuardedClock.lowered(last, now, elapsed, boot)
        if (lowered || last == null || last.boot != boot || elapsed - last.elapsedMs >= SAVE_EVERY_MS || elapsed < last.elapsedMs) {
            save(app, GuardedClock.mark(last, wall, elapsed, boot))
        }
        return now
    }

    /** Saves the mark now. Called by the periodic checkpoint so little is lost when the phone restarts. */
    @Synchronized
    fun checkpoint(context: Context) {
        val app = context.applicationContext
        val boot = boot(app)
        save(app, GuardedClock.mark(load(app), System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot))
    }

    @Volatile private var bootId: String? = null

    /** Read once: it does not change while the app runs, and [now] is asked for every site lookup. */
    private fun boot(app: Context): String = bootId ?: AndroidClock(app).bootId().also { bootId = it }

    private fun load(app: Context): ClockMark? {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    mark = GuardedClock.decode(app.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
                    loaded = true
                }
            }
        }
        return mark
    }

    private fun save(app: Context, next: ClockMark) {
        synchronized(this) {
            mark = next
            app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, GuardedClock.encode(next)).apply()
        }
    }
}
