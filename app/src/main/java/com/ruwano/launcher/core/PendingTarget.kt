package com.ruwano.launcher.core

/**
 * Where a person was heading when Ruwano's "not available" page stopped them (Guardian mode). The page's
 * "enter PIN" button remembers it, and after a correct PIN the launcher takes them there instead of leaving them
 * on the Protection page to look for it.
 */
enum class PendingScreen {
    /** Nothing specific: open Protection, as before. */
    None,

    /** Android's Accessibility screen. */
    Accessibility,

    /** Android's usage-access screen. */
    UsageAccess,

    /** Android's "Display over other apps" screen. */
    Overlay,

    /** The approved-apps list (the app that was closed is one to approve). */
    ApprovedApps,
    ;

    /** The window that lets the Settings guard pass this Android screen, or null when the screen needs none. */
    val passKind: GuardPass.Kind?
        get() = when (this) {
            Accessibility -> GuardPass.Kind.Accessibility
            UsageAccess -> GuardPass.Kind.UsageAccess
            Overlay -> GuardPass.Kind.Overlay
            None, ApprovedApps -> null
        }

    val passMs: Long
        get() = when (this) {
            Accessibility -> GuardPass.ACCESSIBILITY_MS
            UsageAccess -> GuardPass.USAGE_MS
            Overlay -> GuardPass.OVERLAY_MS
            None, ApprovedApps -> 0L
        }
}

/**
 * The one pending destination, kept in memory only (never in an Intent that another app could send) and valid for
 * [TTL_MS] on a monotonic clock. [take] hands it out once.
 */
class PendingTargets(private val nowMs: () -> Long) {
    private var screen: PendingScreen = PendingScreen.None
    private var app: String? = null
    private var at = 0L

    /** The name of the app the last [take] was about, for the approved-apps list; null when it was about none. */
    @Volatile var takenApp: String? = null
        private set

    /** @param appLabel the name of the app that was closed, so the list opens on it. */
    @Synchronized
    fun set(target: PendingScreen, appLabel: String? = null) {
        screen = target
        app = appLabel
        at = nowMs()
    }

    /** The destination set less than [TTL_MS] ago, once; [PendingScreen.None] otherwise. */
    @Synchronized
    fun take(): PendingScreen {
        val fresh = screen != PendingScreen.None && nowMs() - at in 0..TTL_MS
        val result = if (fresh) screen else PendingScreen.None
        takenApp = app.takeIf { result == PendingScreen.ApprovedApps }
        screen = PendingScreen.None
        app = null
        return result
    }

    @Synchronized
    fun clear() {
        screen = PendingScreen.None
    }

    companion object {
        const val TTL_MS = 5 * 60_000L
    }
}
