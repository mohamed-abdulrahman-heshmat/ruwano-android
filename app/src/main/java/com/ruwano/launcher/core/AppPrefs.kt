package com.ruwano.launcher.core

/**
 * Everything the person chose about apps and support features. Times are epoch milliseconds on the guarded clock
 * (WaitClock: wall-clock time that a date set back or forward does not move), because a pause can last 30 days and the
 * monotonic clock restarts at every reboot. The guarded clock does not count the time the phone was off, so a pause
 * runs that much longer in real time. Bedtime and daily limits read the calendar clock instead.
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
    /** The length of the break in [stepAwayUntil], for the line that says it is over and how long the person held on. */
    val stepAwayMinutes: Int? = null,
    val counterStart: Long? = null,
    /**
     * DNS filtering is opt-in (finding P5): off until the guardian or the person switches it on. Installs that
     * already saved a value keep it; only a missing value now means off.
     */
    val dnsEnabled: Boolean = false,
    /** Daily time limit in minutes per app. When used up, the app closes until midnight. */
    val dailyLimitMin: Map<String, Int> = emptyMap(),
    /** Longest run of the day counter so far, in whole days. Kept when the counter starts again. */
    val bestDays: Long = 0,
    /**
     * After a relapse: the count to win back, in whole days. The counter starts from zero, and each of the next
     * [RECOVER_DAYS] days counts as a tenth of this, so the old count is back after [RECOVER_DAYS] days; from then on
     * a day counts as one. 0 when nothing is being won back.
     */
    val recoverTo: Long = 0,
    /** Whole days of all the runs before this one, as one sum: neither when a run ended nor how many there were is kept. */
    val earlierDays: Long = 0,
    /** When the first of those runs began, so that a start day moved back is not counted twice ([allDays]). Null: not known. */
    val firstStart: Long? = null,
    /** Opt-in: one calm line as a notification each day. */
    val dailyReminder: Boolean = false,
    /** Opt-in: app icons beside app names wherever they appear (see `AppIcon`). Off by default (DESIGN.md). */
    val showIcons: Boolean = false,
    /** Opt-in: the "All apps" handle at the bottom of Home. Off by default: the swipe opens the list. */
    val showAllAppsButton: Boolean = false,
    /** Home shows a "Just for today" line that starts the breathing in one tap. Off until the person asks for it. */
    val showSupportOnHome: Boolean = false,
    /**
     * Ruwano's own reminders: the few minutes left of a daily limit, the trial's reminder, the cover's reminder over a
     * chosen app. On by default.
     */
    val ownReminders: Boolean = true,
    /**
     * Ruwano's alerts that protection stopped or needs the person. On by default; the person may turn them off, and with a
     * Guardian that needs the PIN (owner, 2026-12-25). The activity log is written either way.
     */
    val protectionAlerts: Boolean = true,
    /** Opt-in: notifications of apps that are not available right now are removed (see `NotificationQuiet`). */
    val quietNotifications: Boolean = false,
    /** Apps whose notifications the person turned off, whether or not the app is available (see `NotificationQuiet.turnedOff`). */
    val silencedApps: Set<String> = emptySet(),
    /**
     * On by default, for everyone: the apps in [SharingApps] and their sites stay closed. The person turns it off on
     * "Your list" (in child mode that page needs the PIN, so a child cannot).
     */
    val closeSharing: Boolean = true,
    /** Opt-in: the sexual AI chat and image sites in [AiSites] stay closed. */
    val closeAi: Boolean = false,
    /**
     * Phone, Camera and Settings were always shown to a child; now they are on the approved list like any app. This is set once,
     * after they were added to it, so an update does not take them away from a phone that has been using them.
     */
    val essentialsKept: Boolean = false,
    /** The night hours ([Bedtime]). Off until someone turns it on in Protection. */
    val bedtime: Bedtime = Bedtime(),
    /**
     * Apps that open after a short breath when tapped in Ruwano ([BreatheFirst]): the person's own choice, a support
     * like breathing, not a rule that closes anything.
     */
    val breatheFirst: Set<String> = emptySet(),
    /** The apps the website filter works in, beside every browser ([FilterApps]). Null: not chosen, the suggested ones. */
    val filterApps: Set<String>? = null,
    /** Opt-in: links do not open inside these apps ([InAppLinks]). */
    val linksClosedIn: Set<String> = emptySet(),
) {
    companion object {
        const val MAX_FAVORITES = 8
        const val MAX_PAUSE_MS = 30L * 24 * 3600 * 1000
        val STEP_AWAY_MINUTES = listOf(15, 30, 60)

        /** Days a relapse takes to win back the count it had (see [AppPrefs.recoverTo]). */
        const val RECOVER_DAYS = 10L
        val LIMIT_MINUTES = listOf(15, 30, 60, 120, 180)

        /** A warning is shown this many minutes before a daily limit ends. */
        const val LIMIT_WARN_MINUTES = 5
    }

    fun toggleFavorite(pkg: String): AppPrefs =
        if (pkg in favorites) {
            copy(favorites = favorites - pkg)
        } else if (favorites.size >= MAX_FAVORITES) {
            this
        } else {
            copy(favorites = favorites + pkg)
        }

    /**
     * Undo of a removed favorite: [pkg] back at [at], the place it had on Home. Nothing changes when it is a favorite
     * again already or Home is full meanwhile.
     */
    fun restoreFavorite(pkg: String, at: Int): AppPrefs =
        if (pkg in favorites || favorites.size >= MAX_FAVORITES) {
            this
        } else {
            copy(favorites = favorites.toMutableList().apply { add(at.coerceIn(0, size), pkg) })
        }

    /**
     * Moves a favorite one place up on Home: above the favorite shown before it ([shown], Home's order). A saved
     * favorite that Home does not show (paused out of the list, not approved) is passed over, so the move is seen.
     */
    fun moveFavoriteUp(pkg: String, shown: List<String> = favorites): AppPrefs {
        val at = favorites.indexOf(pkg)
        val above = shown.indexOf(pkg).takeIf { it > 0 }?.let { favorites.indexOf(shown[it - 1]) } ?: return this
        if (at < 0 || above < 0 || above > at) return this
        val list = favorites.toMutableList()
        list.removeAt(at)
        list.add(above, pkg)
        return copy(favorites = list)
    }

    /**
     * Protection was ended: what it did to apps and the filter is undone, so nothing stays hidden, paused or limited
     * by a lock that no longer exists. What the person made for themselves (favorites, counter, reminder, icons) stays.
     */
    fun clearRestrictions(): AppPrefs = copy(
        hidden = emptySet(),
        allowed = emptySet(),
        pausedUntil = emptyMap(),
        stepAwayUntil = null,
        stepAwayMinutes = null,
        dnsEnabled = false,
        filterApps = null,
        linksClosedIn = emptySet(),
        dailyLimitMin = emptyMap(),
        bedtime = bedtime.copy(on = false),
    )

    /**
     * While protection is turned off: nothing is closed. [closeSharing] is a standing choice that comes back with protection,
     * but Telegram, X and the others stayed missing from Ruwano on a phone whose page said "nothing is closed".
     */
    fun whileOff(): AppPrefs = copy(closeSharing = false)

    fun hide(pkg: String) = copy(hidden = hidden + pkg, favorites = favorites - pkg)
    fun unhide(pkg: String) = copy(hidden = hidden - pkg)

    fun setAllowed(pkg: String, allow: Boolean) = copy(allowed = if (allow) allowed + pkg else allowed - pkg)

    fun markSeen(pkgs: Collection<String>) = if (seen.containsAll(pkgs)) this else copy(seen = seen + pkgs)

    /**
     * A pause is capped at 30 days and never in the past. It can only be made longer: pausing a paused app again for
     * a shorter time keeps the later end, so "a pause cannot be ended early" holds. Only [endPause] ends one.
     */
    fun pause(pkg: String, durationMs: Long, nowMs: Long): AppPrefs {
        val d = durationMs.coerceIn(1, MAX_PAUSE_MS)
        val until = maxOf(pausedUntil(pkg, nowMs) ?: 0L, nowMs + d)
        return copy(pausedUntil = pausedUntil + (pkg to until))
    }

    fun endPause(pkg: String) = copy(pausedUntil = pausedUntil - pkg)

    fun pausedUntil(pkg: String, nowMs: Long): Long? = pausedUntil[pkg]?.takeIf { it > nowMs }

    fun startStepAway(minutes: Int, nowMs: Long): AppPrefs =
        if (minutes !in STEP_AWAY_MINUTES) {
            this
        } else if (stepAwayActive(nowMs)) {
            // A shorter break started during a longer one must not end it early (council review, 2026-12-15).
            val until = maxOf(stepAwayUntil ?: 0L, nowMs + minutes * 60_000L)
            copy(stepAwayUntil = until, stepAwayMinutes = maxOf(stepAwayMinutes ?: 0, minutes))
        } else {
            copy(stepAwayUntil = nowMs + minutes * 60_000L, stepAwayMinutes = minutes)
        }

    fun stepAwayActive(nowMs: Long): Boolean = (stepAwayUntil ?: 0L) > nowMs

    /** Ends a break before its time: the guardian (behind the PIN) or the trial. */
    fun endStepAway(): AppPrefs = copy(stepAwayUntil = null, stepAwayMinutes = null)

    /**
     * A break that ran to its end and was not yet seen: its length in minutes, for "Your break is over" (owner,
     * 2026-12-11). Null while it runs, after it was ended early, and once the person closed the line ([endStepAway]).
     */
    fun stepAwayDone(nowMs: Long): Int? = stepAwayMinutes?.takeIf { stepAwayUntil != null && !stepAwayActive(nowMs) }

    /** Bedtime is running at [calendarMs] (the phone's date without jumps made in settings) in [zone]. */
    fun bedtimeActive(calendarMs: Long, zone: java.time.ZoneId): Boolean = BedtimeRules.active(bedtime, calendarMs, zone)

    /** Sets the bedtime plan. A plan that is not [BedtimeRules.valid] while on is refused. */
    fun setBedtime(next: Bedtime): AppPrefs = if (next.on && !BedtimeRules.valid(next)) this else copy(bedtime = next)

    fun startCounter(nowMs: Long) = copy(counterStart = nowMs, recoverTo = 0)

    /**
     * Counts from a chosen day in the past, for someone who stopped before using the counter. A day in the future
     * is refused (null). Whatever was being won back is dropped: the new start is the whole truth.
     * Best is left as it is: this corrects the start day, it does not end a run, so a wrong year picked by mistake
     * and then corrected never stays in Best.
     */
    fun counterFrom(startMs: Long, nowMs: Long): AppPrefs? =
        if (startMs > nowMs) null else copy(counterStart = startMs, recoverTo = 0)

    /** A slip: stopped at once and learned from it. The counter goes on unchanged. */
    fun slip(): AppPrefs = this

    /**
     * A relapse: the counter starts from zero, but the days are not lost. The highest count reached is won back
     * over the next [RECOVER_DAYS] days (see [recoverTo]); a second relapse before that aims at the same height.
     */
    fun relapse(nowMs: Long): AppPrefs {
        val target = maxOf(recoverTo, counterDays(nowMs) ?: 0)
        return keepDays(nowMs).copy(counterStart = nowMs, bestDays = bestDays(nowMs), recoverTo = target)
    }

    /** A reversal: the counter starts again from zero, with nothing to win back. */
    fun reversal(nowMs: Long): AppPrefs = restartCounter(nowMs).copy(recoverTo = 0)

    /** Start again from now. The best run is kept; nothing records that a restart happened. */
    fun restartCounter(nowMs: Long): AppPrefs = keepDays(nowMs).copy(counterStart = nowMs, bestDays = bestDays(nowMs))

    /** The run that ends now joins the days counted before it. */
    private fun keepDays(nowMs: Long): AppPrefs {
        val start = counterStart ?: return this
        return copy(
            earlierDays = allDays(nowMs) ?: earlierDays,
            firstStart = if (earlierDays == 0L) start else firstStart?.let { minOf(it, start) },
        )
    }

    /**
     * Every whole day counted so far, this run and the ones before it: a setback starts the count again, it does not undo the
     * days. Real days, not the faster ones of a count that is being won back. Null when the counter is not running.
     */
    fun allDays(nowMs: Long): Long? {
        val start = counterStart ?: return null
        val sum = earlierDays + daysBetween(start, nowMs)
        // The start day can be moved back over earlier runs: never more days than have passed since the first of them.
        return firstStart?.let { minOf(sum, daysBetween(minOf(it, start), nowMs)) } ?: sum
    }

    private fun daysBetween(fromMs: Long, toMs: Long): Long = (toMs - fromMs).coerceAtLeast(0) / 86_400_000L

    /** The best run, counting the current one. */
    fun bestDays(nowMs: Long): Long = maxOf(bestDays, counterDays(nowMs) ?: 0)

    fun setDailyReminder(on: Boolean) = copy(dailyReminder = on)

    fun setShowIcons(on: Boolean) = copy(showIcons = on)
    fun setShowAllAppsButton(on: Boolean) = copy(showAllAppsButton = on)

    fun setShowSupportOnHome(on: Boolean) = copy(showSupportOnHome = on)
    fun setOwnReminders(on: Boolean) = copy(ownReminders = on)
    fun setProtectionAlerts(on: Boolean) = copy(protectionAlerts = on)

    fun setQuietNotifications(on: Boolean) = copy(quietNotifications = on)

    fun setSilenced(pkg: String, off: Boolean) = copy(silencedApps = if (off) silencedApps + pkg else silencedApps - pkg)

    /**
     * Notification access is about to be allowed for [silencedApps] alone. Quiet notifications, left on without the access, showed
     * as off: it must not come back without being asked.
     */
    fun beforeNoticeAccess(hasAccess: Boolean) = if (hasAccess) this else copy(quietNotifications = false)

    fun setCloseSharing(on: Boolean) = copy(closeSharing = on)

    fun setCloseAi(on: Boolean) = copy(closeAi = on)

    fun keepEssentials(essentials: Set<String>) = copy(allowed = allowed + essentials, essentialsKept = true)

    /** Whole days since the counter started; null when it is not running. */
    fun counterDays(nowMs: Long): Long? = counterStart?.let {
        val days = ((nowMs - it).coerceAtLeast(0)) / 86_400_000L
        // Never below the days really counted: with fewer than RECOVER_DAYS to win back, a tenth a day would be
        // slower than one a day, and the person would stay behind for good (worse than starting over).
        when {
            recoverTo <= RECOVER_DAYS -> days
            days < RECOVER_DAYS -> days * recoverTo / RECOVER_DAYS
            else -> recoverTo + days - RECOVER_DAYS
        }
    }

    /** True while a relapse is being won back (the counter runs faster than one a day). */
    fun recovering(nowMs: Long): Boolean {
        val start = counterStart ?: return false
        return recoverTo > RECOVER_DAYS && nowMs >= start && (nowMs - start) / 86_400_000L < RECOVER_DAYS
    }

    /** Sets or clears ([minutes] null) the daily limit of [pkg]. Only the offered lengths are accepted. */
    fun setDailyLimit(pkg: String, minutes: Int?): AppPrefs = when (minutes) {
        null -> copy(dailyLimitMin = dailyLimitMin - pkg)
        in LIMIT_MINUTES -> copy(dailyLimitMin = dailyLimitMin + (pkg to minutes))
        else -> this
    }

    fun setDnsEnabled(enabled: Boolean): AppPrefs = copy(dnsEnabled = enabled)

    /** Puts [pkg] under the filter or takes it out. The first change starts from [suggested], the list shown until then. */
    fun setFilterApp(pkg: String, on: Boolean, suggested: Set<String>): AppPrefs {
        val now = filterApps ?: suggested
        return copy(filterApps = if (on) now + pkg else now - pkg)
    }

    fun setLinksClosed(pkg: String, closed: Boolean): AppPrefs =
        copy(linksClosedIn = if (closed) linksClosedIn + pkg else linksClosedIn - pkg)

    /** Asks for a breath before [pkg] opens from Ruwano, or stops asking. */
    fun setBreatheFirst(pkg: String, on: Boolean): AppPrefs = copy(breatheFirst = if (on) breatheFirst + pkg else breatheFirst - pkg)

    /**
     * Drop what only made sense for an installed app (favorites, seen, approval), and expired pauses. Hide, pause,
     * daily limits, the filter's apps and closed links stay for an app that is gone: removing and reinstalling an app, or turning it off and on in
     * Android settings, must not clear them without the wait. They are a few bytes each.
     * Approval is dropped: a reinstalled app is new to the guardian, the safe direction.
     */
    fun prune(installed: Set<String>, nowMs: Long): AppPrefs = copy(
        favorites = favorites.filter { it in installed },
        breatheFirst = breatheFirst.filter { it in installed }.toSet(),
        silencedApps = silencedApps.filter { it in installed }.toSet(),
        allowed = allowed.filter { it in installed }.toSet(),
        seen = seen.filter { it in installed }.toSet(),
        pausedUntil = pausedUntil.filter { it.value > nowMs },
    )
}

/**
 * Plain-text storage format, one `key=value` per line, so it is testable without Android. A key it does not know is
 * skipped: the waits before loosening that older versions saved are ignored, and what they would have ended stays on.
 */
object AppPrefsCodec {
    fun encode(p: AppPrefs): String = buildString {
        appendLine("fav=" + p.favorites.joinToString(","))
        appendLine("hidden=" + p.hidden.sorted().joinToString(","))
        appendLine("allowed=" + p.allowed.sorted().joinToString(","))
        appendLine("seen=" + p.seen.sorted().joinToString(","))
        appendLine("pause=" + p.pausedUntil.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" })
        appendLine("away=" + (p.stepAwayUntil ?: ""))
        appendLine("awayMin=" + (p.stepAwayMinutes ?: ""))
        appendLine("counter=" + (p.counterStart ?: ""))
        appendLine("dns=" + p.dnsEnabled)
        appendLine("best=" + p.bestDays)
        appendLine("recover=" + p.recoverTo)
        appendLine("earlier=" + p.earlierDays)
        appendLine("first=" + (p.firstStart ?: ""))
        appendLine("remind=" + p.dailyReminder)
        appendLine("icons=" + p.showIcons)
        appendLine("allapps=" + p.showAllAppsButton)
        appendLine("homesupport=" + p.showSupportOnHome)
        appendLine("reminders=" + p.ownReminders)
        appendLine("alerts=" + p.protectionAlerts)
        appendLine("quiet=" + p.quietNotifications)
        appendLine("silent=" + p.silencedApps.sorted().joinToString(","))
        appendLine("share=" + p.closeSharing)
        appendLine("ai=" + p.closeAi)
        appendLine("ess=" + p.essentialsKept)
        appendLine("bed=" + bedtimeText(p.bedtime))
        appendLine("breathe=" + p.breatheFirst.sorted().joinToString(","))
        // No line at all while nothing was chosen: an empty line means that the person took every app out.
        p.filterApps?.let { appendLine("fapps=" + it.sorted().joinToString(",")) }
        appendLine("nolinks=" + p.linksClosedIn.sorted().joinToString(","))
        appendLine("limit=" + p.dailyLimitMin.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" })
    }

    private fun bedtimeText(b: Bedtime) = "${b.on}:${b.startMin}:${b.endMin}"

    /** "on:start:end", or null when it is missing or malformed. */
    private fun bedtimeOf(text: String?): Bedtime? {
        val parts = text?.split(':') ?: return null
        if (parts.size != 3) return null
        val on = parts[0].toBooleanStrictOrNull() ?: return null
        val start = parts[1].toIntOrNull()?.takeIf { it in 0 until Bedtime.DAY_MIN } ?: return null
        val end = parts[2].toIntOrNull()?.takeIf { it in 0 until Bedtime.DAY_MIN } ?: return null
        val b = Bedtime(on, start, end)
        return if (on && !BedtimeRules.valid(b)) null else b
    }

    private fun fields(text: String): Map<String, String> = text.lines().mapNotNull { line ->
        val i = line.indexOf('=')
        if (i < 0) null else line.substring(0, i) to line.substring(i + 1)
    }.toMap()

    /**
     * True when [decode] takes the legacy answer for the on/off [key] (`dns` or `ai`): [text] is a save with no
     * readable value for it. Every save since that key existed writes it, so the old records behind the answer
     * need reading only for a save from before.
     */
    fun takesLegacy(text: String?, key: String): Boolean = !text.isNullOrBlank() && fields(text)[key]?.toBooleanStrictOrNull() == null

    /** A saved number of days: 0 when it is missing or damaged, never below. */
    private fun count(saved: String?): Long = saved?.toLongOrNull()?.coerceAtLeast(0) ?: 0

    /**
     * [legacyDnsOn] answers for a value saved before the `dns` key existed: such an install keeps the filter
     * it was already running, instead of losing it to the new opt-in default. [legacyAiOn] does the same for the
     * sexual AI sites, which used to be a switch on the custom list.
     */
    fun decode(text: String?, legacyDnsOn: Boolean = false, legacyAiOn: Boolean = false): AppPrefs {
        if (text.isNullOrBlank()) return AppPrefs()
        val map = fields(text)
        fun list(k: String) = map[k].orEmpty().split(',').filter { it.isNotBlank() }
        fun flag(k: String, default: Boolean) = map[k]?.toBooleanStrictOrNull() ?: default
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
            stepAwayMinutes = map["awayMin"]?.toIntOrNull(),
            counterStart = map["counter"]?.toLongOrNull(),
            dnsEnabled = flag("dns", legacyDnsOn),
            bestDays = count(map["best"]),
            recoverTo = count(map["recover"]),
            // Not in what 0.6.14 and older saved: the best run that ended is known, so at least its days were there.
            earlierDays = count(map["earlier"] ?: map["best"]),
            firstStart = map["first"]?.toLongOrNull(),
            dailyReminder = flag("remind", false),
            showIcons = flag("icons", false),
            showAllAppsButton = flag("allapps", false),
            showSupportOnHome = flag("homesupport", false),
            ownReminders = flag("reminders", true),
            protectionAlerts = flag("alerts", true),
            quietNotifications = flag("quiet", false),
            silencedApps = list("silent").toSet(),
            closeSharing = flag("share", true),
            closeAi = flag("ai", legacyAiOn),
            essentialsKept = flag("ess", false),
            bedtime = bedtimeOf(map["bed"]) ?: Bedtime(),
            breatheFirst = list("breathe").toSet(),
            filterApps = if ("fapps" in map) list("fapps").toSet() else null,
            linksClosedIn = list("nolinks").toSet(),
            dailyLimitMin = list("limit").mapNotNull {
                val i = it.lastIndexOf(':')
                val m = if (i > 0) it.substring(i + 1).toIntOrNull() else null
                if (m == null || m !in AppPrefs.LIMIT_MINUTES) null else it.substring(0, i) to m
            }.toMap(),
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
        closed = prefs.closeSharing && app.packageName in SharingApps.packages,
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
