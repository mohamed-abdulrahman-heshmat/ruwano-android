package com.ruwano.launcher.data

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * How often Ruwano closed something, shown on the day-counter page. Counts only: no site or app name is
 * kept. A page loads many names and apps retry lookups, so one name or app counts once per [WINDOW_MS].
 */
object ClosedStats {
    private const val FILE = "ruwano_stats"
    private const val WINDOW_MS = 30L * 60 * 1000
    private val recent = ConcurrentHashMap<String, Long>()

    data class Counts(val sites: Long, val apps: Long, val sinceMs: Long)

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun siteClosed(context: Context, name: String) = bump(context, "sites", "s:" + com.ruwano.launcher.core.SiteList.checkName(name))

    fun appClosed(context: Context, pkg: String?) = bump(context, "apps", "a:" + (pkg ?: "?"))

    private fun bump(context: Context, counter: String, dedupe: String) {
        val now = System.currentTimeMillis()
        val last = recent[dedupe]
        if (last != null && now - last < WINDOW_MS) return
        recent[dedupe] = now
        if (recent.size > 2000) recent.entries.removeIf { now - it.value >= WINDOW_MS }
        synchronized(this) {
            val p = sp(context)
            p.edit().putLong(counter, p.getLong(counter, 0) + 1).apply {
                if (!p.contains("since")) putLong("since", now)
            }.apply()
        }
    }

    fun read(context: Context): Counts {
        val p = sp(context)
        return Counts(p.getLong("sites", 0), p.getLong("apps", 0), p.getLong("since", 0))
    }

    fun reset(context: Context) {
        sp(context).edit().clear().putLong("since", System.currentTimeMillis()).apply()
        recent.clear()
    }
}
