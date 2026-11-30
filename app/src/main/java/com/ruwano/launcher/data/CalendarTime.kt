package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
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

    fun now(context: Context): Long {
        val app = context.applicationContext
        val boot = bootId ?: AndroidClock(app).bootId().also { bootId = it }
        val elapsed = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        val last = load(app)
        val jumped = CalendarClock.jump(last, wall, elapsed, boot) != 0L
        val next = CalendarClock.next(last, wall, elapsed, boot) { networkTime(app) }
        // After a jump the mark is saved even when the offset stayed: else the same jump is measured again later.
        if (last == null || jumped || last.boot != boot || elapsed - last.elapsedMs >= SAVE_EVERY_MS || elapsed < last.elapsedMs) {
            save(app, next)
        }
        return CalendarClock.now(next)
    }

    /** Android sets the time from the network ("Automatic date and time"): the person cannot move the date then. */
    private fun networkTime(app: Context): Boolean =
        Settings.Global.getInt(app.contentResolver, Settings.Global.AUTO_TIME, 0) == 1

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
 * shows it, so a restart right after the change does not hide it (a restart starts the running clock again). The
 * guarded clock is read too, so it takes a date set back at once. Allowed in the manifest since Android 8.
 */
class TimeSetReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: android.content.Intent) {
        if (intent.action != android.content.Intent.ACTION_TIME_CHANGED) return
        runCatching { CalendarTime.now(context) }.onFailure { android.util.Log.w(TAG, "Could not measure a date change", it) }
        runCatching { WaitClock.now(context) }
    }
}
