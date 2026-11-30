package com.ruwano.launcher.core

/** Daily time limits: pure rules, so they are unit-tested. Usage is "time in front today", from Android. */
object TimeLimits {
    /** The longest single stay that counts: no app is in front for a whole day, so a longer one is a date that moved. */
    const val MAX_SESSION_MS = 6L * 60 * 60 * 1000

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

    /** Every app can get a limit, Phone, Camera and Settings too; Ruwano itself never does. */
    fun applies(pkg: String?, ownPackage: String, prefs: AppPrefs, nowMs: Long): Int? {
        if (pkg == null || pkg == ownPackage) return null
        return prefs.limitFor(pkg, nowMs)
    }

    /** One screen of an app coming to the front ([resumed]) or leaving it, as Android reports it. */
    data class Event(val pkg: String, val screen: String?, val resumed: Boolean, val atMs: Long)

    /** [Event.pkg] of an event that says the phone started or shut down: every screen was closed then. */
    const val RESTART = ""

    /**
     * The app in front at [startMs]: the last one that came to the front before it and did not leave, with no
     * restart of the phone since (a crash or a flat battery leaves a screen that never reported leaving).
     */
    private fun frontAt(events: List<Event>, startMs: Long): String? {
        val open = HashMap<String, HashSet<String>>()
        var last: String? = null
        for (e in events) {
            if (e.atMs >= startMs) break
            if (e.pkg == RESTART) {
                open.clear()
                last = null
                continue
            }
            val screens = open.getOrPut(e.pkg) { HashSet() }
            if (e.resumed) {
                screens += e.screen ?: ""
                last = e.pkg
            } else {
                screens -= e.screen ?: ""
            }
        }
        return last?.takeIf { open[it]?.isNotEmpty() == true }
    }

    /**
     * Time each app spent in front between [startMs] and [nowMs], from the day's screen events in time
     * order. An app that was already open at [startMs] counts from [startMs]; one still open counts to
     * [nowMs]. Moving between two screens of one app does not stop its time. A stay longer than [maxSessionMs] counts
     * as that long: a screen left open while the phone's date was moved would otherwise count the whole jump.
     *
     * @param openUntilMs where a stay still open now ends: the phone's date now. After the date was moved back, the
     * events of today run past it ([nowMs] is then the calendar's later date), but a stay open now ends now.
     */
    fun usedMs(
        events: List<Event>,
        startMs: Long,
        nowMs: Long,
        maxSessionMs: Long = Long.MAX_VALUE,
        openUntilMs: Long = nowMs,
    ): Map<String, Long> {
        val total = HashMap<String, Long>()
        val open = HashMap<String, HashSet<String>>()
        val since = HashMap<String, Long>()
        val seen = HashSet<String>()
        // An app opened before midnight and still in front counts from midnight (it counted nothing before), until
        // it leaves or another app comes to the front. A restart in between means it was never really in front.
        var carried = frontAt(events, startMs)?.also { since[it] = startMs }
        for (e in events) {
            if (e.atMs < startMs || e.atMs > nowMs) continue
            val c = carried
            if (c != null && since[c] == startMs && (e.pkg == RESTART || (e.resumed && e.pkg != c))) {
                since.remove(c)
                if (e.pkg != RESTART) total[c] = (total[c] ?: 0) + minOf(e.atMs - startMs, maxSessionMs).coerceAtLeast(0)
                carried = null
            }
            if (e.pkg == RESTART) continue
            val screens = open.getOrPut(e.pkg) { HashSet() }
            val key = e.screen ?: ""
            if (e.resumed) {
                // The carried app moving to another of its screens keeps its time from midnight.
                if (screens.isEmpty() && !(e.pkg == carried && since[e.pkg] == startMs)) since[e.pkg] = e.atMs
                screens += key
            } else {
                // A screen that leaves without having come to the front today was open since before midnight.
                if (e.pkg !in seen && screens.isEmpty()) since[e.pkg] = startMs
                screens -= key
                if (screens.isEmpty()) since.remove(e.pkg)?.let { total[e.pkg] = (total[e.pkg] ?: 0) + minOf(e.atMs - it, maxSessionMs).coerceAtLeast(0) }
            }
            seen += e.pkg
        }
        for ((pkg, s) in since) total[pkg] = (total[pkg] ?: 0) + minOf((openUntilMs - s).coerceAtLeast(0), maxSessionMs)
        return total
    }
}
