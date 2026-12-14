package com.ruwano.launcher.data

import android.content.Context
import android.util.Log
import com.ruwano.launcher.core.ActivityEvent
import com.ruwano.launcher.core.ActivityKind
import com.ruwano.launcher.core.ActivityLog
import com.ruwano.launcher.core.Mode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The activity log on the phone ([ActivityLog]). Written in Guardian mode only, and emptied when Guardian mode ends:
 * it is the guardian's, read on Protection behind the PIN. Best effort: a failure to write it never stops what is
 * being logged. Writes run on one background thread, in the order they were asked for, because the filter and the
 * receivers that log call from the main thread.
 */
object ActivityStore {
    private const val FILE = "ruwano_activity"
    private const val KEY_LOG = "log"

    /** When the website filter stopped while it should be on; removed when it runs again or is turned off. */
    private const val KEY_FILTER_OFF = "filter_off_since"

    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "ruwano-activity").apply { isDaemon = true }
    }

    /** Events ever written, and how many of them the guardian had when they last opened the log. */
    private const val KEY_WRITTEN = "written"
    private const val KEY_LOOKED = "looked"

    private val _events = MutableStateFlow<List<ActivityEvent>?>(null)
    private val _unseen = MutableStateFlow(0)

    /** How many of the newest events came in since the guardian last opened the log ([ActivityLog.sinceLastLook]). */
    val unseen: StateFlow<Int> = _unseen.asStateFlow()

    /** Oldest first; null until [load] has read it. */
    val events: StateFlow<List<ActivityEvent>?> = _events.asStateFlow()

    /** The filter's off stretch is open: [filterDown] is called every few seconds while it lasts. */
    @Volatile private var filterOffOpen: Boolean? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun guardian(c: Context): Boolean = runCatching { LockEngineProvider.get(c).mode == Mode.Guardian }.getOrDefault(false)

    private fun submit(context: Context, block: (Context) -> Unit) {
        val app = context.applicationContext
        runCatching {
            worker.execute {
                try {
                    block(app)
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Could not write the activity log", e)
                }
            }
        }
    }

    /** The time of an event: the calendar clock, so a date moved in Android's settings does not move the log. */
    private fun now(c: Context): Long = runCatching { CalendarTime.now(c) }.getOrDefault(System.currentTimeMillis())

    /** Must run on [worker]. */
    private fun append(c: Context, event: ActivityEvent) {
        val sp = prefs(c)
        val before = ActivityLog.decode(sp.getString(KEY_LOG, null))
        // A log from before the count began: its lines are not new (see load).
        if (!sp.contains(KEY_WRITTEN)) sp.edit().putLong(KEY_LOOKED, before.size.toLong()).apply()
        val next = ActivityLog.append(before, event)
        val written = written(sp, before.size) + 1
        sp.edit().putString(KEY_LOG, ActivityLog.encode(next)).putLong(KEY_WRITTEN, written).apply()
        _unseen.value = unseen(sp, written)
        _events.value = next
    }

    /** A log from before the count was kept counts its own lines. */
    private fun written(sp: android.content.SharedPreferences, logSize: Int): Long = sp.getLong(KEY_WRITTEN, logSize.toLong())

    /** Lines written since the guardian last opened the log. */
    private fun unseen(sp: android.content.SharedPreferences, written: Long): Int =
        (written - sp.getLong(KEY_LOOKED, 0L)).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

    /** Logs [kind] now, in Guardian mode. [atMs] when the caller already read the calendar clock. */
    fun record(context: Context, kind: ActivityKind, atMs: Long? = null) = submit(context) { c ->
        if (guardian(c)) append(c, ActivityEvent(atMs ?: now(c), kind))
    }

    /** The website filter is off and should be on. Logged once per off stretch, however often it is called. */
    fun filterDown(context: Context) {
        if (filterOffOpen == true) return
        submit(context) { c ->
            val sp = prefs(c)
            if (sp.contains(KEY_FILTER_OFF)) {
                filterOffOpen = true
                return@submit
            }
            if (!guardian(c)) return@submit
            val at = now(c)
            sp.edit().putLong(KEY_FILTER_OFF, at).apply()
            filterOffOpen = true
            append(c, ActivityEvent(at, ActivityKind.FilterOff))
        }
    }

    /** The website filter runs again: the off stretch, if one was open, ends with a line that says how long it was. */
    fun filterUp(context: Context) {
        if (filterOffOpen == false) return
        submit(context) { c ->
            val sp = prefs(c)
            val since = sp.getLong(KEY_FILTER_OFF, 0L)
            filterOffOpen = false
            if (since <= 0L) return@submit
            sp.edit().remove(KEY_FILTER_OFF).apply()
            if (guardian(c)) append(c, ActivityEvent(now(c), ActivityKind.FilterBack, since))
        }
    }

    /** Turned off in Ruwano (behind the PIN in Guardian mode): not an off stretch to report as one. */
    fun filterTurnedOff(context: Context) = submit(context) { c ->
        prefs(c).edit().remove(KEY_FILTER_OFF).apply()
        filterOffOpen = false
        if (guardian(c)) append(c, ActivityEvent(now(c), ActivityKind.FilterTurnedOff))
    }

    /** Reads the log for the page. */
    fun load(context: Context) = submit(context) { c ->
        val sp = prefs(c)
        val list = ActivityLog.decode(sp.getString(KEY_LOG, null))
        // First load after the count began: the lines already there were on the page before, so they are not new.
        if (!sp.contains(KEY_WRITTEN)) {
            sp.edit().putLong(KEY_WRITTEN, list.size.toLong()).putLong(KEY_LOOKED, list.size.toLong()).apply()
        }
        // The count first: the page reads both when the list arrives.
        _unseen.value = unseen(sp, written(sp, list.size))
        _events.value = list
    }

    /** The guardian has read the log: what is in it now is no longer new. */
    fun markLooked(context: Context) = submit(context) { c ->
        val sp = prefs(c)
        val written = written(sp, ActivityLog.decode(sp.getString(KEY_LOG, null)).size)
        sp.edit().putLong(KEY_WRITTEN, written).putLong(KEY_LOOKED, written).apply()
        _unseen.value = 0
    }

    /** Guardian mode ended: the log was the guardian's, and the person now holding the phone does not get it. */
    fun clear(context: Context) = submit(context) { c ->
        prefs(c).edit().clear().apply()
        filterOffOpen = false
        _events.value = emptyList()
        _unseen.value = 0
    }
}
