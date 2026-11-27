package com.ruwano.launcher.data

import android.content.Context
import android.os.SystemClock
import com.ruwano.launcher.core.CalendarClock
import com.ruwano.launcher.core.CalendarMark

/**
 * The date the daily limits use: the phone's date without the jumps made in Android's settings (see [CalendarClock]).
 * The mark is saved when it changes the date's offset, and at most once a minute otherwise.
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
        val last = load(app)
        val next = CalendarClock.next(last, System.currentTimeMillis(), elapsed, boot)
        if (last == null || last.offsetMs != next.offsetMs || last.boot != boot || elapsed - last.elapsedMs >= SAVE_EVERY_MS ||
            elapsed < last.elapsedMs
        ) {
            save(app, next)
        }
        return CalendarClock.now(next)
    }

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
