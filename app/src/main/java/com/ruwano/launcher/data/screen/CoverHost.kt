package com.ruwano.launcher.data.screen

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Build
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger

/**
 * Where the screen cover puts its windows. Android 12 and later do not draw a window that an app puts over
 * other apps fully while touches go through it: Android 13 and later draw it at 80% (`alpha=0.8` on every
 * cover on the Android 14 emulator, and a face showed faintly under a black cover), Android 12 stops the
 * touches instead. A window of an accessibility service is drawn fully and lets touches through. While the
 * Settings guard or the cover helper ([CoverScrollService]) runs on those versions, the covers are its windows;
 * otherwise they are Ruwano's own, as before. Before the helper drew them too, everyone without the Settings guard
 * had covers a face showed through.
 */
object CoverHost {
    @Volatile private var guard: WeakReference<AccessibilityService>? = null

    @Volatile private var helper: WeakReference<AccessibilityService>? = null
    private val turns = AtomicInteger()

    /** Grows each time the place of the covers changes, so the cover draws them again at the new one. */
    val changes: Int get() = turns.get()

    fun guardUp(service: AccessibilityService) = moving { guard = WeakReference(service) }

    /** Android takes the guard's windows away with it: the covers go to the helper's, or back to Ruwano's own. */
    fun guardDown(service: AccessibilityService) = moving { if (guard?.get() === service) guard = null }

    fun helperUp(service: AccessibilityService) = moving { helper = WeakReference(service) }

    fun helperDown(service: AccessibilityService) = moving { if (helper?.get() === service) helper = null }

    /**
     * The service whose one window all covers are drawn in ([CoverWindows]), on any Android version, or null when none runs.
     * Only a service's window can be as large as the screen: Android takes it for one that hides nothing from the person,
     * while an app's own window that large would keep other apps' questions ("Allow?") from being answered.
     */
    fun sheet(): Context? = place()

    /** Whether this Android version draws covers fully only as a service's windows. */
    val needsService: Boolean get() = Build.VERSION.SDK_INT >= ACCESSIBILITY_COVERS_FROM

    private fun place(): AccessibilityService? = guard?.get() ?: helper?.get()

    /** The covers are drawn again only when their place changed: a second service coming up moves nothing. */
    @Synchronized
    private fun moving(change: () -> Unit) {
        val before = place()
        change()
        if (place() !== before) turns.incrementAndGet()
    }

    /** Android 12: the first version that does not draw the covers fully as Ruwano's own windows. */
    private const val ACCESSIBILITY_COVERS_FROM = 31
}
