package com.ruwano.launcher.core

/**
 * Everything the person chose about apps and support features. Times are wall-clock epoch milliseconds,
 * because a pause can last 30 days and the monotonic clock restarts at every reboot. (Changing the phone's
 * date can therefore end a pause early; ending a pause early is not a protected change in Self-lock mode,
 * and in Guardian mode only the guardian can set pauses.)
 */
data class AppPrefs(
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    /** Guardian allowlist: the only non-essential apps a child sees. */
    val allowed: Set<String> = emptySet(),
    /** Packages already shown once. A package not in here is "recently installed". */
    val seen: Set<String> = emptySet(),
    val pausedUntil: Map<String, Long> = emptyMap(),
    val stepAwayUntil: Long? = null,
    val counterStart: Long? = null,
    /**
     * DNS filtering is opt-in (finding P5): off until the guardian or the person switches it on. Installs that
     * already saved a value keep it; only a missing value now means off.
     */
    val dnsEnabled: Boolean = false,
) {
    companion object {
        const val MAX_FAVORITES = 8
        const val MAX_PAUSE_MS = 30L * 24 * 3600 * 1000
        val STEP_AWAY_MINUTES = listOf(15, 30, 60)
    }

    fun toggleFavorite(pkg: String): AppPrefs =
        if (pkg in favorites) copy(favorites = favorites - pkg)
        else if (favorites.size >= MAX_FAVORITES) this
        else copy(favorites = favorites + pkg)

    fun hide(pkg: String) = copy(hidden = hidden + pkg, favorites = favorites - pkg)
    fun unhide(pkg: String) = copy(hidden = hidden - pkg)

    fun setAllowed(pkg: String, allow: Boolean) = copy(allowed = if (allow) allowed + pkg else allowed - pkg)

    fun markSeen(pkgs: Collection<String>) = if (seen.containsAll(pkgs)) this else copy(seen = seen + pkgs)

    /** A pause is capped at 30 days and never in the past. */
    fun pause(pkg: String, durationMs: Long, nowMs: Long): AppPrefs {
        val d = durationMs.coerceIn(1, MAX_PAUSE_MS)
        return copy(pausedUntil = pausedUntil + (pkg to nowMs + d))
    }

    fun endPause(pkg: String) = copy(pausedUntil = pausedUntil - pkg)

    fun pausedUntil(pkg: String, nowMs: Long): Long? = pausedUntil[pkg]?.takeIf { it > nowMs }

    fun startStepAway(minutes: Int, nowMs: Long): AppPrefs =
        if (minutes in STEP_AWAY_MINUTES) copy(stepAwayUntil = nowMs + minutes * 60_000L) else this

    fun stepAwayActive(nowMs: Long): Boolean = (stepAwayUntil ?: 0L) > nowMs

    fun startCounter(nowMs: Long) = copy(counterStart = nowMs)
    fun resetCounter() = copy(counterStart = null)

    /** Whole days since the counter started; null when it is not running. */
    fun counterDays(nowMs: Long): Long? = counterStart?.let { ((nowMs - it).coerceAtLeast(0)) / 86_400_000L }

    fun setDnsEnabled(enabled: Boolean): AppPrefs = copy(dnsEnabled = enabled)

    /** Drop entries for packages that no longer exist, and expired pauses. */
    fun prune(installed: Set<String>, nowMs: Long): AppPrefs = copy(
        favorites = favorites.filter { it in installed },
        hidden = hidden.filter { it in installed }.toSet(),
        allowed = allowed.filter { it in installed }.toSet(),
        seen = seen.filter { it in installed }.toSet(),
        pausedUntil = pausedUntil.filter { it.key in installed && it.value > nowMs },
    )
}

/** Plain-text storage format, one `key=value` per line, so it is testable without Android. */
object AppPrefsCodec {
    fun encode(p: AppPrefs): String = buildString {
        appendLine("fav=" + p.favorites.joinToString(","))
        appendLine("hidden=" + p.hidden.sorted().joinToString(","))
        appendLine("allowed=" + p.allowed.sorted().joinToString(","))
        appendLine("seen=" + p.seen.sorted().joinToString(","))
        appendLine("pause=" + p.pausedUntil.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" })
        appendLine("away=" + (p.stepAwayUntil ?: ""))
        appendLine("counter=" + (p.counterStart ?: ""))
        appendLine("dns=" + p.dnsEnabled)
    }

    /**
     * [legacyDnsOn] answers for a value saved before the `dns` key existed: such an install keeps the filter
     * it was already running, instead of losing it to the new opt-in default.
     */
    fun decode(text: String?, legacyDnsOn: Boolean = false): AppPrefs {
        if (text.isNullOrBlank()) return AppPrefs()
        val map = text.lines().mapNotNull { line ->
            val i = line.indexOf('=')
            if (i < 0) null else line.substring(0, i) to line.substring(i + 1)
        }.toMap()
        fun list(k: String) = map[k].orEmpty().split(',').filter { it.isNotBlank() }
        return AppPrefs(
            favorites = list("fav").distinct(),
            hidden = list("hidden").toSet(),
            allowed = list("allowed").toSet(),
            seen = list("seen").toSet(),
            pausedUntil = list("pause").mapNotNull {
                val i = it.lastIndexOf(':')
                val t = if (i > 0) it.substring(i + 1).toLongOrNull() else null
                if (t == null) null else it.substring(0, i) to t
            }.toMap(),
            stepAwayUntil = map["away"]?.toLongOrNull(),
            counterStart = map["counter"]?.toLongOrNull(),
            dnsEnabled = map["dns"]?.toBooleanStrictOrNull() ?: legacyDnsOn,
        )
    }
}

/** What the home list and app list show, and what a tap does. Pure, so it is unit-tested. */
object AppVisibility {
    /** Rules per app for [AccessPolicy]. Essentials ignore everything else. */
    fun rule(app: AppInfo, prefs: AppPrefs): AppRule = AppRule(
        packageName = app.packageName,
        essential = app.essential,
        allowed = app.packageName in prefs.allowed,
        hidden = app.packageName in prefs.hidden,
        pausedUntilMs = prefs.pausedUntil[app.packageName],
    )

    /** Apps the list shows: everything the policy does not hide. Paused apps stay listed (a calm screen explains). */
    fun listed(apps: List<AppInfo>, prefs: AppPrefs, mode: Mode, gateHealthy: Boolean, nowMs: Long): List<AppInfo> =
        apps.filter { AccessPolicy.decide(mode, rule(it, prefs), gateHealthy, nowMs) != Decision.Hidden }

    fun decide(app: AppInfo, prefs: AppPrefs, mode: Mode, gateHealthy: Boolean, nowMs: Long): Decision =
        AccessPolicy.decide(mode, rule(app, prefs), gateHealthy, nowMs)

    /** Installed apps the person has not seen yet. Empty on first run: the caller seeds [AppPrefs.seen] first. */
    fun recentlyInstalled(apps: List<AppInfo>, prefs: AppPrefs): List<AppInfo> =
        if (prefs.seen.isEmpty()) emptyList() else apps.filter { it.packageName !in prefs.seen && !it.essential }

    /** Favorites in the chosen order, only those still listed. */
    fun favorites(listed: List<AppInfo>, prefs: AppPrefs): List<AppInfo> {
        val byPkg = listed.associateBy { it.packageName }
        return prefs.favorites.mapNotNull { byPkg[it] }
    }
}
