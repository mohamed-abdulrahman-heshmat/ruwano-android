package com.ruwano.launcher.core

/**
 * The cover works in the apps the person chose ([CoverSettings.apps]). Pure, so it is unit-tested.
 *
 * Android tells which app came to the front: its usage events (a screen of an app came to the front) and the
 * settings guard's window changes. Some of what comes to the front sits over an app without replacing it: the
 * keyboard, the notification shade, a system dialog or share sheet, Recents. Those keep the app before them,
 * so a chosen app stays covered while the keyboard is up or the shade is pulled over it, and Recents (which
 * shows pictures of the apps) is covered while a chosen app was in front.
 */
object CoverPlaces {
    /** Whether the cover is limited to the chosen apps. With none chosen (none left), it works in every app. */
    fun limited(settings: CoverSettings): Boolean = settings.apps.isNotEmpty()

    /**
     * Whether covers go up while [front] is in front. When it is not known which app is in front (no Usage access
     * and no settings guard, or nothing reported yet), the cover works everywhere, as it did before the choice.
     */
    fun covers(settings: CoverSettings, front: String?): Boolean = !limited(settings) || front == null || front in settings.apps

    /**
     * The app in front after Android reports [pkg] with screen class [className].
     * @param isApp [pkg] is an app one can open (or a home app); other packages are system surfaces over an app.
     * @param isKeyboard [pkg] is a keyboard.
     */
    fun next(current: String?, pkg: String, className: String?, isApp: Boolean, isKeyboard: Boolean, chosen: Set<String>): String? = when {
        // A chosen app that also brings a keyboard (some browsers do) is still an app: it is covered when in front.
        (isKeyboard && pkg !in chosen) || !isApp -> current
        // The phone's own Recents screen (in its launcher, or in the system UI on older phones).
        className != null && className.substringAfterLast('.').contains("Recents", ignoreCase = true) -> current
        // A link a chosen app opens inside itself (Custom Tab) shows that app's content: it stays covered.
        current != null && current in chosen && SettingsGuard.isInAppBrowserTab(className) -> current
        else -> pkg
    }

    /**
     * [settings] without the chosen apps that are no longer on the phone. Before, only the cover's options page
     * dropped them: with every chosen app removed and that page not opened, the cover covered nothing at all.
     */
    fun installedOnly(settings: CoverSettings, installed: (String) -> Boolean): CoverSettings {
        val kept = settings.apps.filterTo(HashSet(), installed)
        return if (kept.size == settings.apps.size) settings else settings.copy(apps = kept)
    }

    /** Whether opening [pkg] while the cover is off gets a reminder (see [CoverSettings.remind]). */
    fun remindFor(settings: CoverSettings, pkg: String?): Boolean =
        pkg != null && settings.remind && pkg in settings.apps

    /**
     * The cover-on button while the cover is off ([pkg] came to the front): true shows it over a chosen app, false takes
     * it down when another app (or a home app) came up, null leaves it as it is (the keyboard, the notification shade
     * or a system dialog over the chosen app).
     */
    fun bubbleFor(settings: CoverSettings, pkg: String, isApp: Boolean): Boolean? = when {
        remindFor(settings, pkg) -> true
        isApp -> false
        else -> null
    }

    /** At most one reminder per app in this time, however often it is opened. */
    const val REMIND_GAP_MS = 15L * 60 * 1000

    fun remindDue(lastMs: Long?, nowMs: Long): Boolean = lastMs == null || nowMs - lastMs >= REMIND_GAP_MS || nowMs < lastMs
}
