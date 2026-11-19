package com.ruwano.launcher.core

/** Daily time limits: pure rules, so they are unit-tested. Usage is "time in front today", from Android. */
object TimeLimits {
    sealed interface State {
        data object NoLimit : State
        data class Ok(val leftMs: Long) : State
        data class Warn(val leftMs: Long) : State
        data object Used : State
    }

    fun state(limitMin: Int?, usedMs: Long): State {
        if (limitMin == null) return State.NoLimit
        val left = limitMin * 60_000L - usedMs.coerceAtLeast(0)
        return when {
            left <= 0 -> State.Used
            left <= AppPrefs.LIMIT_WARN_MINUTES * 60_000L -> State.Warn(left)
            else -> State.Ok(left)
        }
    }

    /** Essentials (Phone, Messages...) never get a limit, and neither does Ruwano. */
    fun applies(pkg: String?, ownPackage: String, apps: Map<String, AppInfo>, prefs: AppPrefs, nowMs: Long): Int? {
        if (pkg == null || pkg == ownPackage) return null
        if (apps[pkg]?.essential == true) return null
        return prefs.limitFor(pkg, nowMs)
    }

    /** One screen of an app coming to the front ([resumed]) or leaving it, as Android reports it. */
    data class Event(val pkg: String, val screen: String?, val resumed: Boolean, val atMs: Long)

    /**
     * Time each app spent in front between [startMs] and [nowMs], from the day's screen events in time
     * order. An app that was already open at [startMs] counts from [startMs]; one still open counts to
     * [nowMs]. Moving between two screens of one app does not stop its time.
     */
    fun usedMs(events: List<Event>, startMs: Long, nowMs: Long): Map<String, Long> {
        val total = HashMap<String, Long>()
        val open = HashMap<String, HashSet<String>>()
        val since = HashMap<String, Long>()
        val seen = HashSet<String>()
        for (e in events) {
            if (e.atMs < startMs || e.atMs > nowMs) continue
            val screens = open.getOrPut(e.pkg) { HashSet() }
            val key = e.screen ?: ""
            if (e.resumed) {
                if (screens.isEmpty()) since[e.pkg] = e.atMs
                screens += key
            } else {
                // A screen that leaves without having come to the front today was open since before midnight.
                if (e.pkg !in seen && screens.isEmpty()) since[e.pkg] = startMs
                screens -= key
                if (screens.isEmpty()) since.remove(e.pkg)?.let { total[e.pkg] = (total[e.pkg] ?: 0) + (e.atMs - it) }
            }
            seen += e.pkg
        }
        for ((pkg, s) in since) total[pkg] = (total[pkg] ?: 0) + (nowMs - s).coerceAtLeast(0)
        return total
    }
}
