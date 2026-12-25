package com.ruwano.launcher.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import com.ruwano.launcher.R
import com.ruwano.launcher.core.CalendarClock
import com.ruwano.launcher.core.DayZone
import com.ruwano.launcher.core.DayZoneState
import com.ruwano.launcher.core.TimeLimits
import com.ruwano.launcher.ui.launcher.minutesText
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Time each app spent in front today, worked out from Android's screen events since midnight (Usage Access).
 * Android's ready-made daily totals are not cut at midnight, so they can carry yesterday's time into today.
 * Nothing is stored by Ruwano. Answers are kept for a few seconds, because the watcher asks every second.
 */
object UsageToday {
    private const val CACHE_MS = 15_000L
    internal const val CHANNEL = "ruwano_limits"
    private const val NOTICE_ID = 43

    private class Entry(val atMs: Long, val day: Long, val usedMs: Map<String, Long>)

    @Volatile private var cache: Entry? = null
    private val warned = ConcurrentHashMap<String, Long>()
    private const val WARNED_FILE = "usage_warned"
    private val refreshing = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "ruwano-usage").apply { isDaemon = true } }

    private const val ZONE_FILE = "ruwano_day_zone"
    private const val ZONE_KEY = "state"

    @Volatile private var zoneState: DayZoneState? = null

    @Volatile private var zoneContext: Context? = null

    /** The zone the day counts in (see [DayZone]): a changed time zone waits for the running day to end. */
    @Synchronized
    private fun zone(nowMs: Long): DayZoneState {
        val app = zoneContext
        val prefs = app?.getSharedPreferences(ZONE_FILE, Context.MODE_PRIVATE)
        val last = zoneState ?: prefs?.let { DayZone.decode(it.getString(ZONE_KEY, null)) }
        val next = DayZone.next(last, java.util.TimeZone.getDefault().id, nowMs)
        if (next != last) prefs?.edit()?.putString(ZONE_KEY, DayZone.encode(next))?.apply()
        zoneState = next
        return next
    }

    fun startOfToday(nowMs: Long): Long = DayZone.startOfToday(zone(nowMs), nowMs)

    /**
     * The end of today (a looser limit starts then). Takes a [context] so a first call in a new process reads the
     * saved time-zone hold instead of starting a fresh one over it.
     */
    fun nextMidnight(context: Context, nowMs: Long): Long {
        if (zoneContext == null) zoneContext = context.applicationContext
        return DayZone.nextMidnight(zone(nowMs), nowMs)
    }

    private fun dayOf(nowMs: Long) = startOfToday(nowMs)

    /**
     * The date the limits count in: the phone's, without a jump made in Android's settings (see [CalendarTime]).
     * Moving the date a day ahead does not start a new day, so it does not hand an app its time back.
     */
    private fun today(context: Context): Long {
        if (zoneContext == null) zoneContext = context.applicationContext
        return CalendarTime.now(context)
    }

    private fun fresh(context: Context, nowMs: Long): Entry? =
        cache?.takeIf { it.day == dayOf(today(context)) && abs(nowMs - it.atMs) < CACHE_MS }

    /** Milliseconds [pkg] was in front since midnight; 0 without Usage Access. Reads Android: not for the main thread. */
    fun usedMs(context: Context, pkg: String): Long {
        val now = System.currentTimeMillis()
        return (fresh(context, now) ?: load(context, now)).usedMs[pkg] ?: 0L
    }

    /** For the main thread: the last counts of today at once, refreshed in the background when they are old. */
    fun usedMsCached(context: Context, pkg: String): Long {
        val now = System.currentTimeMillis()
        fresh(context, now)?.let { return it.usedMs[pkg] ?: 0L }
        if (refreshing.compareAndSet(false, true)) {
            val app = context.applicationContext
            worker.execute {
                try {
                    load(app, System.currentTimeMillis())
                } catch (e: RuntimeException) {
                    // On this thread an exception would end the whole app; the next call asks again.
                    Log.w(TAG, "Could not refresh the usage counts", e)
                } finally {
                    refreshing.set(false)
                }
            }
        }
        return cache?.takeIf { it.day == dayOf(today(context)) }?.usedMs?.get(pkg) ?: 0L
    }

    private fun load(context: Context, now: Long): Entry {
        if (zoneContext == null) zoneContext = context.applicationContext
        val mark = CalendarTime.current(context)
        val day = CalendarClock.now(mark)
        // Today's events sit in one range of phone dates, or one per offset after the date was moved (see todayRanges).
        val ranges = CalendarClock.todayRanges(mark, startOfToday(day)).ifEmpty { listOf(startOfToday(day)..day) }
        val start = ranges.minOf { it.first }
        val end = ranges.maxOf { it.last }
        // A few hours before the day starts too, to find an app that was already in front at midnight.
        val map = try {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val events = usm.queryEvents(start - TimeLimits.MAX_SESSION_MS, end)
            val list = ArrayList<TimeLimits.Event>()
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.timeStamp >= start && ranges.none { e.timeStamp in it }) continue
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> list += TimeLimits.Event(e.packageName, e.className, true, e.timeStamp)
                    // ACTIVITY_STOPPED (API 29+) also closes a screen that never reported a pause.
                    UsageEvents.Event.ACTIVITY_PAUSED, STOPPED -> list += TimeLimits.Event(e.packageName, e.className, false, e.timeStamp)
                    SHUTDOWN -> list += TimeLimits.Event(TimeLimits.SHUTDOWN, null, false, e.timeStamp)
                    STARTUP -> list += TimeLimits.Event(TimeLimits.RESTART, null, false, e.timeStamp)
                }
            }
            TimeLimits.usedMs(list, start, end, TimeLimits.MAX_SESSION_MS, openUntilMs = mark.wallMs)
        } catch (ex: RuntimeException) {
            Log.w(TAG, "Usage counts unavailable", ex)
            emptyMap()
        }
        return Entry(now, dayOf(day), map).also { cache = it }
    }

    /** UsageEvents.Event.DEVICE_SHUTDOWN and DEVICE_STARTUP (reported from Android 9 on). */
    private const val SHUTDOWN = 26
    private const val STARTUP = 27

    /** UsageEvents.Event.ACTIVITY_STOPPED; the constant itself needs API 29. */
    private const val STOPPED = 23

    /** One notice per app per day, a few minutes before its limit ends. */
    fun warnOnce(context: Context, pkg: String, label: String, leftMs: Long) {
        // Switched off in Settings: no notice, and the day is not marked, so turning it on again still warns today.
        AppPrefsStore.init(context)
        if (!AppPrefsStore.prefs.value.ownReminders) return
        val day = dayOf(today(context))
        if (warned[pkg] == day) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.limit_channel), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = context.getString(R.string.limit_channel_desc) },
        )
        // Ruwano's notices, or this kind of notice, switched off in Android: nothing could show, so the day is not
        // marked. Turned on again while the limit is still close, the notice still comes today.
        if (!nm.areNotificationsEnabled() ||
            nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
        ) {
            return
        }
        if (warned.put(pkg, day) == day) return
        // Kept on disk too: the process is often stopped in the background, and the notice came again the same day.
        val sent = context.getSharedPreferences(WARNED_FILE, Context.MODE_PRIVATE)
        if (sent.getLong(pkg, -1L) == day) return
        sent.edit().putLong(pkg, day).apply()
        val minutes = ((leftMs + 59_999) / 60_000).toInt().coerceAtLeast(1)
        // A tap opens Ruwano's Home, as every other notice does. Without it a tap did nothing and the notice stayed.
        val open = android.app.PendingIntent.getActivity(
            context, NOTICE_ID, com.ruwano.launcher.MainActivity.homeIntent(context),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(context, CHANNEL)
            .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.limit_warn_title, label))
            .setContentText(context.getString(R.string.limit_warn_body, minutesText(context, minutes)))
            .setContentIntent(open)
            .setAutoCancel(true)
            // The app's name stays off the lock screen: there only "Ruwano" shows.
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(
                Notification.Builder(context, CHANNEL)
                    .setSmallIcon(com.ruwano.launcher.R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.app_name))
                    .build(),
            )
            .build()
        try {
            // One notice per app: with one shared id, a second app's warning replaced the first one's.
            nm.notify(pkg, NOTICE_ID, n)
        } catch (e: SecurityException) {
            Log.w(TAG, "Notifications not allowed", e)
        }
    }
}
