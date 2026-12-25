package com.ruwano.launcher.core

/**
 * The activity log (owner's decision, 2026-12-04, from the Windows version): what happened to protection on this phone,
 * kept on the phone for the guardian to read on Protection, behind the PIN. Guardian mode only, and only changes to
 * protection: the website filter going off, uninstall protection turned off, a wrong PIN. It never holds which apps
 * or sites anyone opened, and nothing in it leaves the phone.
 */
enum class ActivityKind(val code: String, val needsLook: Boolean) {
    /** The website filter stopped while it should be on (Android's VPN screens, another VPN, a refused start). */
    FilterOff("filter-off", true),

    /** It runs again; the event's [ActivityEvent.fromMs] is when it stopped. */
    FilterBack("filter-back", false),

    /** Turned off on Protection, which in Guardian mode needs the PIN. */
    FilterTurnedOff("filter-turned-off", false),

    /** Uninstall protection (device admin) turned off in Android settings. */
    GuardOff("guard-off", true),
    GuardOn("guard-on", false),

    /** The app watcher stopped: a permission it needs was taken away in Android settings. */
    WatcherLost("watcher-lost", true),

    /** Ruwano's notifications, or its protection alerts, were turned off in Android settings, which needs no PIN. */
    AlertsOff("alerts-off", true),

    /** The screen cover ended without Ruwano's own switch. */
    CoverEnded("cover-ended", true),
    PinWrong("pin-wrong", true),

    /** "Forgot the PIN?" started the wait to turn protection off, which needs no PIN. */
    ForgotPin("forgot-pin", true),
    RemovalStarted("removal-start", false),
    RemovalCancelled("removal-cancel", false),

    /** The phone's date or time was changed by more than [ActivityLog.DATE_JUMP_MS]. */
    DateChanged("date-changed", true),

    /** The saved app choices could not be read and began again (the filter kept its own on/off record). */
    ListsReset("lists-reset", true),
    ;

    companion object {
        fun of(code: String): ActivityKind? = entries.firstOrNull { it.code == code }
    }
}

/** One line of the log. Times are the calendar clock ([CalendarClock]): moving the phone's date does not move them. */
data class ActivityEvent(val atMs: Long, val kind: ActivityKind, val fromMs: Long? = null)

object ActivityLog {
    /** The newest events kept; older ones drop off as new ones come. */
    const val KEEP = 300

    /** A date change smaller than this is the network setting the clock right, not worth the guardian's look. */
    const val DATE_JUMP_MS = 30 * 60_000L

    fun dateJumpWorthNoting(jumpMs: Long): Boolean = jumpMs >= DATE_JUMP_MS || jumpMs <= -DATE_JUMP_MS

    /** Adds [event] at the end and keeps the newest [keep]. */
    fun append(events: List<ActivityEvent>, event: ActivityEvent, keep: Int = KEEP): List<ActivityEvent> =
        (events + event).takeLast(keep.coerceAtLeast(1))

    /** Newest first, in the order the events were written: after a clock change, time alone would mix them up. */
    fun newestFirst(events: List<ActivityEvent>): List<ActivityEvent> = events.asReversed()

    /**
     * What came in since the guardian last opened the log (benchmark, 2026-12-14: a short "since last time" summary):
     * the newest [newCount] events, how many, and how many of them need a look. Never more than the log holds.
     */
    fun sinceLastLook(events: List<ActivityEvent>, newCount: Int): SinceLastLook {
        val fresh = events.takeLast(newCount.coerceIn(0, events.size))
        return SinceLastLook(fresh.size, fresh.count { it.kind.needsLook })
    }

    /** One event per line: time, code, and the start of a stretch when there is one. */
    fun encode(events: List<ActivityEvent>): String =
        events.joinToString("\n") { e -> listOfNotNull(e.atMs.toString(), e.kind.code, e.fromMs?.toString()).joinToString("\t") }

    /** Oldest first. A line that is not an event (damaged, or a kind this version does not know) is skipped. */
    fun decode(text: String?): List<ActivityEvent> {
        if (text.isNullOrBlank()) return emptyList()
        return text.lineSequence().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size !in 2..3) return@mapNotNull null
            val at = parts[0].toLongOrNull() ?: return@mapNotNull null
            val kind = ActivityKind.of(parts[1]) ?: return@mapNotNull null
            val from = if (parts.size == 3) parts[2].toLongOrNull() ?: return@mapNotNull null else null
            ActivityEvent(at, kind, from)
        }.toList()
    }
}

/** [total] events since the last look, [needsLook] of them worth the guardian's look. */
data class SinceLastLook(val total: Int, val needsLook: Int)
