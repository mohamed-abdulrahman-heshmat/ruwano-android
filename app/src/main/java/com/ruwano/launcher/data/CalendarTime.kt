package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import com.ruwano.launcher.core.CalendarClock
import com.ruwano.launcher.core.CalendarMark

/**
 * The date the daily limits use: the phone's date without the jumps made in Android's settings (see [CalendarClock]).
 * The mark is saved after a jump, and at most once a minute otherwise. [TimeSetReceiver] reads it the moment the date
 * changes.
 */
object CalendarTime {
    private const val FILE = "ruwano_calendar_clock"
    private const val KEY = "mark"
    private const val SAVE_EVERY_MS = 60_000L

    @Volatile private var mark: CalendarMark? = null

    @Volatile private var loaded = false

    @Volatile private var bootId: String? = null

    fun now(context: Context): Long = CalendarClock.now(current(context))

    /**
     * The mark for this moment. One caller at a time, from reading the clocks to saving: a mark saved by another
     * thread between this one's clock reads and its load looked like a restart with the date gone back (a lost clock).
     */
    fun current(context: Context): CalendarMark {
        val app = context.applicationContext
        // The slow first reads (boot count, the saved mark) outside the lock, so the main thread does not wait on them.
        val boot = bootId ?: AndroidClock(app).bootId().also { bootId = it }
        load(app)
        return measure(app, boot)
    }

    @Synchronized
    private fun measure(app: Context, boot: String): CalendarMark {
        val last = load(app)
        val elapsed = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val jump = CalendarClock.jump(last, wall, elapsed, boot)
        val jumped = jump != 0L
        val next = CalendarClock.next(last, wall, elapsed, boot, networkTime(app))
        // The guardian's activity log: a real change of the date, not the network setting the clock right.
        if (com.ruwano.launcher.core.ActivityLog.dateJumpWorthNoting(jump)) {
            ActivityStore.record(app, com.ruwano.launcher.core.ActivityKind.DateChanged, atMs = CalendarClock.now(next))
        }
        // After a jump the mark is saved even when the offset stayed: else the same jump is measured again later.
        if (last == null || jumped || last.boot != boot || elapsed - last.elapsedMs >= SAVE_EVERY_MS || elapsed < last.elapsedMs) {
            save(app, next)
        }
        return next
    }

    private fun networkTime(app: Context): Boolean = runCatching {
        android.provider.Settings.Global.getInt(app.contentResolver, android.provider.Settings.Global.AUTO_TIME, 0) == 1
    }.getOrDefault(false)

    private fun load(app: Context): CalendarMark? {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    mark = CalendarClock.decode(app.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null))
                    loaded = true
                }
            }
        }
        return mark
    }

    private fun save(app: Context, next: CalendarMark) {
        synchronized(this) {
            mark = next
            app.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, CalendarClock.encode(next)).apply()
        }
    }
}

/**
 * Android's "time set" broadcast: the date was just changed. The jump is measured now, while the running clock still
 * shows it, so a restart right after the change does not hide it (a restart starts the running clock again).
 * Allowed in the manifest since Android 8. Off the main thread: on a cold start the first read is from disk.
 */
class TimeSetReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        if (intent.action != android.content.Intent.ACTION_TIME_CHANGED) return
        val app = context.applicationContext
        val pending = goAsync()
        Thread({
            try {
                CalendarTime.now(app)
            } catch (e: RuntimeException) {
                android.util.Log.w(TAG, "Could not measure a date change", e)
            } finally {
                pending.finish()
            }
        }, "ruwano-time-set").start()
    }
}
